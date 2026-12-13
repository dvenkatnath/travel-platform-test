package com.travelplatform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TravellerTest {

    @Test
    void acceptsNamesAsOnIdAndKeepsThemOutOfLogs() {
        Traveller t = new Traveller(PaxType.ADULT, "Mr", " Rahul ", "D'Souza-Iyer", null);
        assertThat(t.firstName()).isEqualTo("Rahul");
        assertThat(t.toString()).doesNotContain("Rahul");
    }

    @Test
    void rejectsMissingOrOddNames() {
        assertThatThrownBy(() -> new Traveller(PaxType.ADULT, "Mr", "", "Shah", null)).hasMessageContaining("firstName");
        assertThatThrownBy(() -> new Traveller(PaxType.ADULT, "Mr", "R0hit", "Shah", null)).hasMessageContaining("letters");
    }

    @Test
    void childrenNeedADateOfBirth() {
        assertThatThrownBy(() -> new Traveller(PaxType.CHILD, "", "Ira", "Shah", null)).hasMessageContaining("date of birth");
        assertThat(new Traveller(PaxType.CHILD, "", "Ira", "Shah", LocalDate.of(2018, 4, 2)).type()).isEqualTo(PaxType.CHILD);
    }

    @Test
    void validatesContact() {
        assertThatThrownBy(() -> new Contact("not-an-email", "+91 98200 00000")).hasMessageContaining("email");
        assertThat(new Contact("a@b.in", "+91 98200 00000").toString()).doesNotContain("a@b.in");
    }
}
