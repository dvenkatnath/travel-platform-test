package com.travelplatform.engagement.loyalty;

import com.travelplatform.loyalty.LoyaltyAdapter;
import com.travelplatform.loyalty.LoyaltyProgramme;
import com.travelplatform.loyalty.PointsHold;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Points balance for the app, and hold, commit and release for the booking saga. */
@RestController
@RequestMapping("/api/v1")
class LoyaltyController {

    record ProgrammeView(String pointsName, String rupeesPerPoint, long minRedeem) {
        static ProgrammeView of(LoyaltyProgramme p) {
            return new ProgrammeView(p.pointsName(), p.rupeesPerPoint().toPlainString(), p.minRedeem());
        }
    }

    record BalanceView(long available, String value, ProgrammeView programme) {}

    record HoldRequest(@NotBlank String memberId, @Positive long points, @NotBlank String idempotencyKey) {}

    record HoldView(String holdId, long points, String value, String status) {}

    private final LoyaltyAdapters adapters;

    LoyaltyController(LoyaltyAdapters adapters) {
        this.adapters = adapters;
    }

    @GetMapping("/members/{memberId}/points")
    BalanceView balance(@RequestHeader("X-Tenant-Id") String tenant, @PathVariable String memberId) {
        LoyaltyAdapter lms = adapter(tenant);
        long available = lms.availablePoints(memberId);
        return new BalanceView(available, lms.programme().valueOf(available).toPlainString(), ProgrammeView.of(lms.programme()));
    }

    @PostMapping("/points/holds")
    HoldView hold(@RequestHeader("X-Tenant-Id") String tenant, @Valid @RequestBody HoldRequest request) {
        LoyaltyAdapter lms = adapter(tenant);
        PointsHold hold = lms.hold(request.memberId(), request.points(), request.idempotencyKey());
        return new HoldView(hold.holdId(), hold.points(), lms.programme().valueOf(hold.points()).toPlainString(), hold.status().name());
    }

    @PostMapping("/points/holds/{holdId}/commit")
    ResponseEntity<Void> commit(@RequestHeader("X-Tenant-Id") String tenant, @PathVariable String holdId) {
        adapter(tenant).commit(holdId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/points/holds/{holdId}/release")
    ResponseEntity<Void> release(@RequestHeader("X-Tenant-Id") String tenant, @PathVariable String holdId) {
        adapter(tenant).release(holdId);
        return ResponseEntity.noContent().build();
    }

    private LoyaltyAdapter adapter(String tenant) {
        return adapters.forTenant(tenant).orElseThrow(UnknownTenantException::new);
    }

    static final class UnknownTenantException extends RuntimeException {
        UnknownTenantException() {
            super("Tenant cannot be served");
        }
    }
}
