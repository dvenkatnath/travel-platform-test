package com.travelplatform.tenancy;

import static com.travelplatform.tenancy.DemoBanks.AURORA;
import static com.travelplatform.tenancy.DemoBanks.MERIDIAN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TenantContextTest {

    @Test
    void requireFailsWithoutATenant() {
        assertThat(TenantContext.current()).isEmpty();
        assertThatThrownBy(TenantContext::require).isInstanceOf(TenantNotResolvedException.class);
    }

    @Test
    void scopesNestAndRestore() {
        try (TenantContext.Scope outer = TenantContext.open(AURORA)) {
            try (TenantContext.Scope inner = TenantContext.open(MERIDIAN)) {
                assertThat(TenantContext.require()).isEqualTo(MERIDIAN);
            }
            assertThat(TenantContext.require()).isEqualTo(AURORA);
        }
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void scopeIsRestoredWhenWorkThrows() {
        assertThatThrownBy(() -> TenantContext.run(AURORA, () -> { throw new IllegalStateException("boom"); }))
                .hasMessage("boom");
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void propagatesToAnotherThreadOnlyWhenAskedTo() throws Exception {
        AtomicReference<Object> seenPlain = new AtomicReference<>();
        AtomicReference<Object> seenPropagated = new AtomicReference<>();
        try (TenantContext.Scope ignored = TenantContext.open(AURORA)) {
            CompletableFuture.runAsync(() -> seenPlain.set(TenantContext.current().orElse(null))).get();
            CompletableFuture.runAsync(TenantContext.propagate(() -> seenPropagated.set(TenantContext.require()))).get();
        }
        assertThat(seenPlain.get()).isNull();
        assertThat(seenPropagated.get()).isEqualTo(AURORA);
    }

    @Test
    void tenantIdsAreValidated() {
        assertThatThrownBy(() -> TenantId.of("Aurora Bank")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TenantId.of("../meridian")).isInstanceOf(IllegalArgumentException.class);
    }
}
