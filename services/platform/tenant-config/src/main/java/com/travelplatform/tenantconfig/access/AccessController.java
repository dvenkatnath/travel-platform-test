package com.travelplatform.tenantconfig.access;

import com.travelplatform.tenantconfig.domain.TenantKey;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Console users, rights and sign-in policy per bank. Called only by the console BFF, which checks
 * that the caller may manage users and passes who is acting.
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
class AccessController {

    record UserView(String id, String name, String email, String title, List<ConsoleRole> roles, UserStatus status,
                    Instant createdAt, Instant lastSignInAt) {
        static UserView of(ConsoleUser u) {
            return new UserView(u.id(), u.name(), u.email(), u.title(), u.roles().stream().sorted().toList(), u.status(),
                    u.createdAt(), u.lastSignInAt());
        }
    }

    record InviteRequest(String name, String email, String title, @NotNull Set<ConsoleRole> roles) {}

    record UpdateRequest(@NotNull Set<ConsoleRole> roles, @NotNull UserStatus status, String title, String actorId) {}

    record PolicyBody(@NotNull Integer sessionHours, @NotNull Boolean mfaRequired, String emailDomain) {
        static PolicyBody of(SignInPolicy p) {
            return new PolicyBody(p.sessionHours(), p.mfaRequired(), p.emailDomain());
        }
    }

    private final AccessService access;

    AccessController(AccessService access) {
        this.access = access;
    }

    @GetMapping("/console-users")
    List<UserView> users(@PathVariable String tenantId) {
        return access.users(new TenantKey(tenantId)).stream().map(UserView::of).toList();
    }

    @GetMapping("/console-users/{userId}")
    UserView user(@PathVariable String tenantId, @PathVariable String userId) {
        return UserView.of(access.user(new TenantKey(tenantId), userId));
    }

    @PostMapping("/console-users")
    @ResponseStatus(HttpStatus.CREATED)
    UserView invite(@PathVariable String tenantId, @Valid @RequestBody InviteRequest r) {
        return UserView.of(access.invite(new TenantKey(tenantId), r.name(), r.email(), r.title(), r.roles()));
    }

    @PutMapping("/console-users/{userId}")
    UserView update(@PathVariable String tenantId, @PathVariable String userId, @Valid @RequestBody UpdateRequest r) {
        return UserView.of(access.update(new TenantKey(tenantId), userId, r.roles(), r.status(), r.title(), r.actorId()));
    }

    @PostMapping("/console-users/{userId}/sign-in")
    UserView signIn(@PathVariable String tenantId, @PathVariable String userId) {
        return UserView.of(access.signIn(new TenantKey(tenantId), userId));
    }

    @GetMapping("/console-sign-in-policy")
    PolicyBody policy(@PathVariable String tenantId) {
        return PolicyBody.of(access.policy(new TenantKey(tenantId)));
    }

    @PutMapping("/console-sign-in-policy")
    PolicyBody updatePolicy(@PathVariable String tenantId, @Valid @RequestBody PolicyBody body) {
        return PolicyBody.of(access.updatePolicy(new TenantKey(tenantId),
                new SignInPolicy(body.sessionHours(), body.mfaRequired(), body.emailDomain())));
    }
}
