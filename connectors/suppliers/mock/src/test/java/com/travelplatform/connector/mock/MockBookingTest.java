package com.travelplatform.connector.mock;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MockBookingTest {

    private final MockSupplierConnector connector = new MockSupplierConnector(MockSupplierProfile.skyline().withLatency(java.time.Duration.ZERO, java.time.Duration.ZERO));
    private final FlightSearchRequest search = FlightSearchRequest.oneWay("DEL", "BOM", LocalDate.now().plusDays(20), PassengerMix.adults(1));
    private final SupplierCall call = new SupplierCall("aurora", Map.of(), Instant.now().plusSeconds(5), "t1");

    private BookingRequest request(String surname, String key) {
        FareOffer offer = connector.searchFlights(search, call).getFirst();
        return new BookingRequest(offer.offerId(), search, List.of(new Traveller(PaxType.ADULT, "Ms", "Asha", surname, null)),
                new Contact("asha@example.com", "+91 98200 00000"), key);
    }

    @Test
    void confirmsWithAPnrAndTheNetPrice() {
        SupplierBooking booking = connector.book(request("Rao", "k1"), call);
        assertThat(booking.isConfirmed()).isTrue();
        assertThat(booking.pnr()).matches("[A-Z2-9]{6}");
        assertThat(booking.netCharged().amount()).isPositive();
    }

    @Test
    void theDemoSurnameMakesTheAirlineReject() {
        SupplierBooking booking = connector.book(request(MockSupplierConnector.SOLD_OUT_SURNAME, "k2"), call);
        assertThat(booking.isConfirmed()).isFalse();
        assertThat(booking.reason()).contains("no seats");
    }

    @Test
    void remembersCancellations() {
        SupplierBooking booking = connector.book(request("Rao", "k3"), call);
        connector.cancel(booking.supplierRef(), call);
        assertThat(connector.isCancelled(booking.supplierRef())).isTrue();
    }
}
