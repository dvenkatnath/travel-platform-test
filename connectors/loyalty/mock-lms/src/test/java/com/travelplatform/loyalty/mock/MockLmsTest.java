package com.travelplatform.loyalty.mock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.loyalty.LoyaltyException;
import com.travelplatform.loyalty.PointsHold;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MockLmsTest {

    private final MockLms lms = DemoLoyaltyProgrammes.forTenant("aurora");

    @Test
    void aHoldReservesPointsUntilCommittedOrReleased() {
        PointsHold hold = lms.hold("aur-1001", 10_000, "b1");
        assertThat(lms.availablePoints("aur-1001")).isEqualTo(32_500);
        lms.commit(hold.holdId());
        lms.commit(hold.holdId());
        assertThat(lms.availablePoints("aur-1001")).isEqualTo(32_500);

        PointsHold second = lms.hold("aur-1001", 2_500, "b2");
        lms.release(second.holdId());
        lms.release(second.holdId());
        assertThat(lms.availablePoints("aur-1001")).isEqualTo(32_500);
    }

    @Test
    void theSameKeyReturnsTheSameHold() {
        PointsHold a = lms.hold("aur-1002", 1_000, "k");
        PointsHold b = lms.hold("aur-1002", 1_000, "k");
        assertThat(b).isEqualTo(a);
        assertThat(lms.availablePoints("aur-1002")).isEqualTo(2_200);
    }

    @Test
    void refusesOverspendingUnknownMembersAndTinyRedemptions() {
        assertThatThrownBy(() -> lms.hold("aur-1002", 5_000, "x"))
                .isInstanceOfSatisfying(LoyaltyException.class, e -> assertThat(e.kind()).isEqualTo(LoyaltyException.Kind.INSUFFICIENT_POINTS));
        assertThatThrownBy(() -> lms.availablePoints("nobody"))
                .isInstanceOfSatisfying(LoyaltyException.class, e -> assertThat(e.kind()).isEqualTo(LoyaltyException.Kind.UNKNOWN_MEMBER));
        assertThatThrownBy(() -> lms.hold("aur-1001", 10, "y")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pointsNeverOverpay() {
        var programme = lms.programme();
        assertThat(programme.valueOf(1_001)).isEqualByComparingTo(new BigDecimal("500"));
        assertThat(programme.pointsFor(new BigDecimal("5378"))).isEqualTo(10_756);
    }
}
