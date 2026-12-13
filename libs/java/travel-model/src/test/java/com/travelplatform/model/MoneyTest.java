package com.travelplatform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void normalisesToMinorUnits() {
        assertThat(Money.inr("4999.999").amount()).isEqualByComparingTo("5000.00");
        assertThat(Money.inr(100).amount().scale()).isEqualTo(2);
    }

    @Test
    void addsAndCompares() {
        Money total = Money.inr("4200.50").plus(Money.inr("799.50"));
        assertThat(total).isEqualTo(Money.inr(5000));
        assertThat(Money.inr(10)).isLessThan(Money.inr(11));
        assertThat(Money.inr(100).times(new BigDecimal("0.05"))).isEqualTo(Money.inr(5));
    }

    @Test
    void refusesMixedCurrencies() {
        Money usd = new Money(BigDecimal.ONE, Currency.getInstance("USD"));
        assertThatThrownBy(() -> Money.inr(1).plus(usd)).isInstanceOf(IllegalArgumentException.class);
    }
}
