package com.travelplatform.transaction.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.travelplatform.payments.Authorization;
import com.travelplatform.payments.mock.MockPaymentGateway;
import com.travelplatform.transaction.booking.saga.BookingWorkflow;
import io.temporal.client.WorkflowClient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The booking saga end to end: real Temporal (in-process), real bank databases (H2), mock neighbours. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FakeServices.class)
class BookingSagaTest {

    private static final LocalDate DATE = LocalDate.now().plusDays(25);

    @Autowired
    MockMvc mvc;

    @Autowired
    WorkflowClient temporal;

    private String body(String customer, String offerRef, String price, long points, String payType, String token, String surname) {
        return """
                {"customer":{"ref":"%s","segment":"STANDARD","eligibleFareTypes":[]},
                 "offerRef":"%s",
                 "search":{"origin":"DEL","destination":"BOM","departureDate":"%s","adults":1},
                 "expectedPrice":%s,"pointsToUse":%d,
                 "payment":{"type":"%s","token":"%s"},
                 "travellers":[{"type":"ADULT","title":"Ms","firstName":"Asha","lastName":"%s"}],
                 "contact":{"email":"asha@example.com","phone":"+91 98200 00000"}}"""
                .formatted(customer, offerRef.replace("\"", ""), DATE, price, points, payType, token, surname);
    }

    private ResultActions create(String tenant, String json) throws Exception {
        return mvc.perform(post("/api/v1/bookings").header("X-Tenant-Id", tenant).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Starts a booking, waits for its saga, and returns the booking as the customer sees it. */
    private String book(String tenant, String customer, String json) throws Exception {
        String created = create(tenant, json).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");
        temporal.newUntypedWorkflowStub(BookingWorkflow.workflowId(tenant, id)).getResult(20, TimeUnit.SECONDS, String.class);
        return mvc.perform(get("/api/v1/bookings/" + id).param("customerRef", customer).header("X-Tenant-Id", tenant))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void confirmsWithPointsAndCardThenCommitsAndCaptures() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("6000"));
        long before = FakeServices.lms("aurora").availablePoints("aur-1001");

        String booking = book("aurora", "aur-1001", body("aur-1001", ref, "6000", 4000, "CARD", MockPaymentGateway.APPROVED_CARD, "Rao"));

        assertThat((String) JsonPath.read(booking, "$.status")).isEqualTo("CONFIRMED");
        assertThat((String) JsonPath.read(booking, "$.pnr")).matches("[A-Z2-9]{6}");
        assertThat((String) JsonPath.read(booking, "$.pointsValue.amount")).isEqualTo("2000.00");
        assertThat((String) JsonPath.read(booking, "$.cardAmount.amount")).isEqualTo("4000.00");
        assertThat((String) JsonPath.read(booking, "$.paymentLabel")).isEqualTo("Visa ending 4242");
        assertThat(booking).doesNotContain("margin").doesNotContain("tok_visa");
        assertThat(FakeServices.lms("aurora").availablePoints("aur-1001")).isEqualTo(before - 4000);
    }

    @Test
    void aDeclinedPaymentReleasesThePoints() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("6100"));
        long before = FakeServices.lms("aurora").availablePoints("aur-1002");

        String booking = book("aurora", "aur-1002", body("aur-1002", ref, "6100", 1000, "UPI", MockPaymentGateway.DECLINED_UPI, "Rao"));

        assertThat((String) JsonPath.read(booking, "$.status")).isEqualTo("FAILED");
        assertThat((String) JsonPath.read(booking, "$.failure.code")).isEqualTo("PAYMENT_DECLINED");
        assertThat((String) JsonPath.read(booking, "$.failure.message")).contains("Nothing was charged");
        assertThat(FakeServices.lms("aurora").availablePoints("aur-1002")).isEqualTo(before);
    }

    @Test
    void anAirlineRejectionUndoesPaymentAndPoints() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("6200"));
        long before = FakeServices.lms("meridian").availablePoints("mer-2002");

        String booking = book("meridian", "mer-2002", body("mer-2002", ref, "6200", 2000, "CARD", MockPaymentGateway.APPROVED_CARD, "Soldout"));

        assertThat((String) JsonPath.read(booking, "$.failure.code")).isEqualTo("AIRLINE_REJECTED");
        assertThat(FakeServices.lms("meridian").availablePoints("mer-2002")).isEqualTo(before);
        assertThat(lastPaymentStatus("meridian")).isEqualTo(Authorization.Status.VOIDED);
    }

    @Test
    void aTicketTheAirlineConfirmsLaterIsWaitedForNotUndone() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("6300"));
        long before = FakeServices.lms("aurora").availablePoints("aur-1001");

        String booking = book("aurora", "aur-1001", body("aur-1001", ref, "6300", 1000, "CARD", MockPaymentGateway.APPROVED_CARD, "Slowly"));

        assertThat((String) JsonPath.read(booking, "$.status")).isEqualTo("CONFIRMED");
        assertThat((String) JsonPath.read(booking, "$.pnr")).matches("[A-Z2-9]{6}");
        assertThat(FakeServices.lms("aurora").availablePoints("aur-1001")).isEqualTo(before - 1000);
        assertThat(lastPaymentStatus("aurora")).isEqualTo(Authorization.Status.CAPTURED);
    }

    @Test
    void aTicketTheAirlineRefusesLaterIsUndone() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("6350"));
        long before = FakeServices.lms("meridian").availablePoints("mer-2002");

        String booking = book("meridian", "mer-2002", body("mer-2002", ref, "6350", 1000, "CARD", MockPaymentGateway.APPROVED_CARD, "SlowFail"));

        assertThat((String) JsonPath.read(booking, "$.status")).isEqualTo("FAILED");
        assertThat((String) JsonPath.read(booking, "$.failure.code")).isEqualTo("AIRLINE_REJECTED");
        assertThat(FakeServices.lms("meridian").availablePoints("mer-2002")).isEqualTo(before);
        assertThat(lastPaymentStatus("meridian")).isEqualTo(Authorization.Status.VOIDED);
    }

    @Test
    void aPriceChangeStopsBeforeAnythingIsHeldOrCharged() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("6400"));
        long before = FakeServices.lms("aurora").availablePoints("aur-1001");

        String booking = book("aurora", "aur-1001", body("aur-1001", ref, "6300", 1000, "CARD", MockPaymentGateway.APPROVED_CARD, "Rao"));

        assertThat((String) JsonPath.read(booking, "$.failure.code")).isEqualTo("PRICE_CHANGED");
        assertThat((String) JsonPath.read(booking, "$.price.amount")).isEqualTo("6400.00");
        assertThat(FakeServices.lms("aurora").availablePoints("aur-1001")).isEqualTo(before);
    }

    @Test
    void aGoneFareFailsCleanly() throws Exception {
        String booking = book("aurora", "aur-1001", body("aur-1001", "mock-airhub|gone", "5000", 0, "UPI", "asha@okaurora", "Rao"));
        assertThat((String) JsonPath.read(booking, "$.failure.code")).isEqualTo("FARE_GONE");
    }

    @Test
    void bookingsStayInTheirBanksDatabaseAndWithTheirCustomer() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("5500"));
        String booking = book("aurora", "aur-1001", body("aur-1001", ref, "5500", 0, "UPI", "asha@okaurora", "Rao"));
        String id = JsonPath.read(booking, "$.id");

        // Same id, another bank: not in Meridian's database.
        mvc.perform(get("/api/v1/bookings/" + id).param("customerRef", "aur-1001").header("X-Tenant-Id", "meridian"))
                .andExpect(status().isNotFound());
        // Same bank, another customer: not theirs.
        mvc.perform(get("/api/v1/bookings/" + id).param("customerRef", "aur-1002").header("X-Tenant-Id", "aurora"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/customers/aur-1001/bookings").header("X-Tenant-Id", "aurora"))
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].status").value(org.hamcrest.Matchers.hasItem("CONFIRMED")));
        mvc.perform(get("/api/v1/customers/aur-1001/bookings").header("X-Tenant-Id", "meridian"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void refusesBadRequestsBeforeStoringAnything() throws Exception {
        String ref = FakeServices.offerRef(DATE, new BigDecimal("5500"));
        create("aurora", body("aur-1001", ref, "5500", 0, "CARD", "4111111111111111", "R4o")).andExpect(status().isBadRequest());
        create("aurora", body("aur-1001", ref, "5500", 0, "CASH", "x", "Rao")).andExpect(status().isBadRequest());
        create("nobank", body("aur-1001", ref, "5500", 0, "UPI", "asha@okaurora", "Rao")).andExpect(status().is4xxClientError());
        create("aurora", body("aur-1001", ref, "5500", 0, "UPI", "asha@okaurora", "Rao")
                .replace("\"lastName\":\"Rao\"", "\"lastName\":\"Rao\",\"nationality\":\"India\"")).andExpect(status().isBadRequest());
    }

    private static final LocalDate BACK = DATE.plusDays(4);

    /** A round trip: the outbound body plus the return flight, BOM to DEL on {@link #BACK}. */
    private String roundTrip(String customer, String offerRef, String price, String returnRef, String returnPrice, long points) {
        String outbound = body(customer, offerRef, price, points, "CARD", MockPaymentGateway.APPROVED_CARD, "Rao");
        return outbound.substring(0, outbound.lastIndexOf('}')) + """
                ,"returnOfferRef":"%s",
                 "returnSearch":{"origin":"BOM","destination":"DEL","departureDate":"%s","adults":1},
                 "returnExpectedPrice":%s}""".formatted(returnRef, BACK, returnPrice);
    }

    @Test
    void aRoundTripTicketsBothLegsAndChargesOnce() throws Exception {
        String out = FakeServices.offerRef(DATE, new BigDecimal("5000"));
        String back = FakeServices.offerRef("BOM", "DEL", BACK, new BigDecimal("4500"));
        long before = FakeServices.lms("saffron").availablePoints("saf-3001");

        String booking = book("saffron", "saf-3001", roundTrip("saf-3001", out, "5000", back, "4500", 1500));

        assertThat((String) JsonPath.read(booking, "$.status")).isEqualTo("CONFIRMED");
        assertThat((String) JsonPath.read(booking, "$.price.amount")).isEqualTo("9500.00");
        assertThat((String) JsonPath.read(booking, "$.outboundPrice.amount")).isEqualTo("5000.00");
        assertThat((String) JsonPath.read(booking, "$.returnLeg.price.amount")).isEqualTo("4500.00");
        assertThat((String) JsonPath.read(booking, "$.returnLeg.pnr")).matches("[A-Z2-9]{6}");
        assertThat((String) JsonPath.read(booking, "$.returnLeg.search.departureDate")).isEqualTo(BACK.toString());
        // Saffron: 1 rupee per point, so 1,500 points take 1,500 off the 9,500 total.
        assertThat((String) JsonPath.read(booking, "$.cardAmount.amount")).isEqualTo("8000.00");
        assertThat(lastPaymentStatus("saffron")).isEqualTo(Authorization.Status.CAPTURED);
        assertThat(FakeServices.lms("saffron").availablePoints("saf-3001")).isEqualTo(before - 1500);
    }

    @Test
    void aRefusedReturnFlightCancelsTheOutboundTicketToo() throws Exception {
        String out = FakeServices.offerRef(DATE, new BigDecimal("5100"));
        String back = FakeServices.offerRef("BOM", "DEL", BACK, new BigDecimal("4600"));
        FakeServices.REFUSE_RETURN.add(back.split("\\|", 2)[1]);
        long before = FakeServices.lms("meridian").availablePoints("mer-2001");

        String booking = book("meridian", "mer-2001", roundTrip("mer-2001", out, "5100", back, "4600", 1000));
        String id = JsonPath.read(booking, "$.id");

        assertThat((String) JsonPath.read(booking, "$.failure.code")).isEqualTo("AIRLINE_REJECTED");
        assertThat(FakeServices.SUPPLIER.isCancelled(FakeServices.TICKETS.get(id + ":ticket"))).isTrue();
        assertThat(lastPaymentStatus("meridian")).isEqualTo(Authorization.Status.VOIDED);
        assertThat(FakeServices.lms("meridian").availablePoints("mer-2001")).isEqualTo(before);
    }

    @Test
    void refusesAReturnFlightThatDoesNotFlyBack() throws Exception {
        String out = FakeServices.offerRef(DATE, new BigDecimal("5000"));
        String json = roundTrip("aur-1001", out, "5000", out, "5000", 0).replace("\"origin\":\"BOM\",\"destination\":\"DEL\"",
                "\"origin\":\"BOM\",\"destination\":\"GOI\"");
        create("aurora", json).andExpect(status().isBadRequest());
    }

    private static Authorization.Status lastPaymentStatus(String tenant) {
        return FakeServices.LAST_PAYMENT.get(tenant).status();
    }
}
