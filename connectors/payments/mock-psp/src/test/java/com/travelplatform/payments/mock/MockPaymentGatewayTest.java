package com.travelplatform.payments.mock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.model.Money;
import com.travelplatform.payments.AuthorizeRequest;
import com.travelplatform.payments.Authorization;
import com.travelplatform.payments.PaymentMethod;
import org.junit.jupiter.api.Test;

class MockPaymentGatewayTest {

    private final MockPaymentGateway psp = new MockPaymentGateway();

    private Authorization authorize(PaymentMethod method, String key) {
        return psp.authorize(new AuthorizeRequest(Money.inr(5378), method, key, "BK-1"));
    }

    @Test
    void authorisesCapturesAndIsIdempotent() {
        Authorization auth = authorize(new PaymentMethod(PaymentMethod.Type.CARD, MockPaymentGateway.APPROVED_CARD), "k1");
        assertThat(auth.status()).isEqualTo(Authorization.Status.AUTHORIZED);
        assertThat(auth.methodLabel()).isEqualTo("Visa ending 4242");
        assertThat(authorize(new PaymentMethod(PaymentMethod.Type.CARD, MockPaymentGateway.APPROVED_CARD), "k1")).isEqualTo(auth);
        assertThat(psp.capture(auth.id()).status()).isEqualTo(Authorization.Status.CAPTURED);
        assertThat(psp.capture(auth.id()).status()).isEqualTo(Authorization.Status.CAPTURED);
        assertThatThrownBy(() -> psp.voidAuthorization(auth.id())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testMethodsDecline() {
        assertThat(authorize(new PaymentMethod(PaymentMethod.Type.CARD, MockPaymentGateway.DECLINED_CARD), "k2").status())
                .isEqualTo(Authorization.Status.DECLINED);
        Authorization upi = authorize(new PaymentMethod(PaymentMethod.Type.UPI, MockPaymentGateway.DECLINED_UPI), "k3");
        assertThat(upi.status()).isEqualTo(Authorization.Status.DECLINED);
        assertThat(psp.voidAuthorization(upi.id()).status()).isEqualTo(Authorization.Status.DECLINED);
    }

    @Test
    void voidingReleasesAnAuthorisation() {
        Authorization auth = authorize(new PaymentMethod(PaymentMethod.Type.UPI, "asha@okaurora"), "k4");
        assertThat(psp.voidAuthorization(auth.id()).status()).isEqualTo(Authorization.Status.VOIDED);
        assertThatThrownBy(() -> psp.capture(auth.id())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void neverAcceptsCardNumbers() {
        assertThatThrownBy(() -> new PaymentMethod(PaymentMethod.Type.CARD, "4111 1111 1111 1111"))
                .hasMessageContaining("never a card number");
    }
}
