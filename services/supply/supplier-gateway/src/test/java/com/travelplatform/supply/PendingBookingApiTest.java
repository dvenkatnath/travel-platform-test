package com.travelplatform.supply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.ConnectorDescriptor;
import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.Money;
import com.travelplatform.model.SupplierId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Bookings the airline has not answered yet, and the AerTicket connector's wiring. The AerTicket
 * connector itself is tested against its stand-in in its own module.
 */
@SpringBootTest(properties = {"tp.suppliers.mock.enabled=false", "tp.suppliers.aerticket.enabled=true",
        "tp.suppliers.aerticket.fare-types=PUBLISHED,STUDENT"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestConnectors.class, PendingBookingApiTest.SlowAirline.class})
class PendingBookingApiTest {

    /** Takes bookings, then confirms them on the second status check. */
    @TestConfiguration(proxyBeanMethods = false)
    static class SlowAirline {
        static final AtomicInteger CHECKS = new AtomicInteger();

        @Bean
        SupplierConnector slowAirline() {
            return new SupplierConnector() {
                @Override
                public ConnectorDescriptor descriptor() {
                    return new ConnectorDescriptor(new SupplierId("test-slow"), "Slow airline", "1", Set.of(FareType.PUBLISHED));
                }

                @Override
                public List<FareOffer> searchFlights(FlightSearchRequest request, SupplierCall call) {
                    return List.of();
                }

                @Override
                public Optional<FareOffer> reprice(String offerId, FlightSearchRequest originalRequest, SupplierCall call) {
                    return Optional.empty();
                }

                @Override
                public SupplierBooking book(BookingRequest request, SupplierCall call) {
                    return SupplierBooking.pending("slow-1", "Airline still ticketing");
                }

                @Override
                public SupplierBooking checkBooking(String supplierRef, SupplierCall call) {
                    return CHECKS.incrementAndGet() < 2 ? SupplierBooking.pending(supplierRef, "Still ticketing")
                            : SupplierBooking.confirmed("SLW123", supplierRef, Money.inr(4600));
                }

                @Override
                public void cancel(String supplierRef, SupplierCall call) {}
            };
        }
    }

    private static final String SEARCH = """
            {"origin":"DEL","destination":"BOM","departureDate":"2027-01-15","adults":1}""";

    @Autowired
    MockMvc mvc;

    @Autowired
    IdempotencyStore idempotency;

    @Test
    void aPendingBookingIsAnsweredLaterThroughBookingStatus() throws Exception {
        mvc.perform(put("/api/v1/tenants/meridian/suppliers/test-slow").contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":true}")).andExpect(status().isOk());

        mvc.perform(post("/api/v1/flights/book").header("X-Tenant-Id", "meridian").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"supplierId":"test-slow","offerId":"o1","search":%s,
                                 "travellers":[{"type":"ADULT","title":"Dr","firstName":"Asha","lastName":"Rao","gender":"FEMALE","nationality":"IN"}],
                                 "contact":{"email":"asha@example.com","phone":"+91 98200 00000"},"idempotencyKey":"bk-slow"}"""
                                .formatted(SEARCH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.supplierRef").value("slow-1"));

        String check = """
                {"supplierId":"test-slow","supplierRef":"slow-1"}""";
        mvc.perform(post("/api/v1/flights/booking-status").header("X-Tenant-Id", "meridian")
                        .contentType(MediaType.APPLICATION_JSON).content(check))
                .andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(post("/api/v1/flights/booking-status").header("X-Tenant-Id", "meridian")
                        .contentType(MediaType.APPLICATION_JSON).content(check))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.pnr").value("SLW123"));
    }

    @Test
    void deploysAerTicketWhenEnabledWithTheChosenFareTypes() throws Exception {
        mvc.perform(get("/api/v1/suppliers"))
                .andExpect(jsonPath("$[?(@.id == 'aerticket')].displayName").value("AerTicket"))
                .andExpect(jsonPath("$[?(@.id == 'aerticket')].fareTypes[*]").value(org.hamcrest.Matchers.containsInAnyOrder("PUBLISHED", "STUDENT")));
        // Deployed, but no bank sells it until switched on.
        mvc.perform(get("/api/v1/tenants/aurora/suppliers"))
                .andExpect(jsonPath("$[?(@.id == 'aerticket')].enabled").value(false));
    }

    @Test
    void theIdempotencyStoreKeepsTheFirstBookingForAKey() {
        SupplierId aer = new SupplierId("aerticket");
        assertThat(idempotency.find(aer, "k1")).isEmpty();
        assertThat(idempotency.remember(aer, "k1", "booking-a")).isEqualTo("booking-a");
        assertThat(idempotency.remember(aer, "k1", "booking-b")).isEqualTo("booking-a");
        assertThat(idempotency.find(aer, "k1")).contains("booking-a");
    }
}
