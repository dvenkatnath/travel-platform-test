package com.travelplatform.tenantconfig.access;

import com.travelplatform.tenantconfig.domain.InvalidConfigException;
import com.travelplatform.tenantconfig.domain.TenantConfigService;
import com.travelplatform.tenantconfig.domain.TenantKey;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Console users and rights for each bank. Rules:
 * <ul>
 *   <li>Work emails are unique per bank and, if the bank set one, at the bank's email domain.</li>
 *   <li>A bank always keeps at least one active user who can manage users, so it can never lock
 *       itself out; and nobody can remove their own user-management right or disable themselves.</li>
 *   <li>Disabled users cannot sign in; invited users become active at their first sign-in.</li>
 * </ul>
 */
@Service
public class AccessService {

    private static final Pattern EMAIL = Pattern.compile("[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");

    private final AccessStore store;
    private final TenantConfigService tenants;
    private final Clock clock;

    public AccessService(AccessStore store, TenantConfigService tenants, ObjectProvider<Clock> clock) {
        this.store = store;
        this.tenants = tenants;
        this.clock = clock.getIfAvailable(Clock::systemUTC);
    }

    public List<ConsoleUser> users(TenantKey tenant) {
        tenants.tenant(tenant);
        return store.users(tenant);
    }

    public ConsoleUser user(TenantKey tenant, String id) {
        tenants.tenant(tenant);
        return store.user(tenant, id).orElseThrow(() -> new UserNotFoundException("No console user " + id + " at " + tenant));
    }

    /** Adds a user as INVITED; they become ACTIVE when they first sign in through the bank's IdP. */
    @Transactional
    public ConsoleUser invite(TenantKey tenant, String name, String email, String title, Set<ConsoleRole> roles) {
        tenants.tenant(tenant);
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.isEmpty() || cleanName.length() > 80) {
            throw new InvalidConfigException("Name must be 1 to 80 characters");
        }
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(cleanEmail).matches() || cleanEmail.length() > 120) {
            throw new InvalidConfigException("Enter a valid work email");
        }
        SignInPolicy policy = policy(tenant);
        if (!policy.allows(cleanEmail)) {
            throw new InvalidConfigException("Work email must be at @" + policy.emailDomain());
        }
        if (store.emailTaken(tenant, cleanEmail)) {
            throw new InvalidConfigException(cleanEmail + " already has console access");
        }
        ConsoleUser user = new ConsoleUser(freeId(tenant, cleanEmail), cleanName, cleanEmail, cleanTitle(title), roles,
                UserStatus.INVITED, clock.instant(), null);
        store.insert(tenant, user);
        return user;
    }

    /**
     * Changes a user's rights, title or status. {@code actorId} is the console user making the
     * change, or null for the platform team, who never count as "themselves".
     */
    @Transactional
    public ConsoleUser update(TenantKey tenant, String id, Set<ConsoleRole> roles, UserStatus status, String title, String actorId) {
        ConsoleUser current = user(tenant, id);
        if (status == UserStatus.INVITED && current.status() != UserStatus.INVITED) {
            throw new InvalidConfigException("A user who has signed in cannot be made invited again");
        }
        ConsoleUser next = current.with(roles, status, title == null ? current.title() : cleanTitle(title));
        if (id.equals(actorId) && current.canManageUsers() && !next.canManageUsers()) {
            throw new InvalidConfigException("You can't remove your own access to manage users. Ask another admin.");
        }
        if (current.canManageUsers() && !next.canManageUsers()) {
            long others = store.users(tenant).stream().filter(u -> !u.id().equals(id))
                    .filter(u -> u.status() == UserStatus.ACTIVE && u.canManageUsers()).count();
            if (others == 0) {
                throw new InvalidConfigException("The bank needs at least one active user who can manage users");
            }
        }
        store.update(tenant, next);
        return next;
    }

    /** Called by the console when a user signs in. Refuses disabled and unknown users. */
    @Transactional
    public ConsoleUser signIn(TenantKey tenant, String id) {
        ConsoleUser user = user(tenant, id);
        if (user.status() == UserStatus.DISABLED) {
            throw new AccessRefusedException(user.name() + "'s console access is disabled");
        }
        Instant now = clock.instant();
        store.signedIn(tenant, id, now);
        return new ConsoleUser(user.id(), user.name(), user.email(), user.title(), user.roles(), UserStatus.ACTIVE,
                user.createdAt(), now);
    }

    public SignInPolicy policy(TenantKey tenant) {
        tenants.tenant(tenant);
        return store.policy(tenant).orElse(SignInPolicy.DEFAULT);
    }

    @Transactional
    public SignInPolicy updatePolicy(TenantKey tenant, SignInPolicy policy) {
        tenants.tenant(tenant);
        store.savePolicy(tenant, policy);
        return policy;
    }

    private static String cleanTitle(String title) {
        String t = title == null ? null : title.trim();
        if (t != null && t.length() > 80) {
            throw new InvalidConfigException("Title must be at most 80 characters");
        }
        return t == null || t.isEmpty() ? null : t;
    }

    /** A readable id from the email's local part, made unique within the bank. */
    private String freeId(TenantKey tenant, String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isEmpty()) {
            base = "user";
        }
        base = base.substring(0, Math.min(base.length(), 34));
        String id = base;
        for (int n = 2; store.user(tenant, id).isPresent(); n++) {
            id = base + "-" + n;
        }
        return id;
    }
}
