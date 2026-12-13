package com.travelplatform.supply;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "tp.suppliers.mock.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConnectors.class)
class SupplierBookingApiTest {

    private static final String SEARCH = """
            {"origin":"DEL","destination":"BOM","departureDate":"2027-01-15","adults":1}""";

    @Autowired
    MockMvc mvc;

    private String firstOfferId(String supplier) throws Exception {
        String body = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/flights/search").header("X-Tenant-Id", "meridian")
                        .contentType(MediaType.APPLICATION_JSON).content(SEARCH))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<java.util.List<String>>read(body, "$.offers[?(@.supplierId == '" + supplier + "')].offerId").getFirst();
    }

    private ResultActions post(String path, String tenant, String json) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                .header("X-Tenant-Id", tenant).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String book(String offerId, String surname, String key) {
        return """
                {"supplierId":"mock-airhub","offerId":"%s","search":%s,
                 "travellers":[{"type":"ADULT","title":"Mr","firstName":"Rahul","lastName":"%s"}],
                 "contact":{"email":"rahul@example.com","phone":"+91 98200 00000"},"idempotencyKey":"%s"}"""
                .formatted(offerId, SEARCH, surname, key);
    }

    @Test
    void repricesAnOfferOrSaysItIsGone() throws Exception {
        String offerId = firstOfferId("mock-airhub");
        post("/api/v1/flights/reprice", "meridian", """
                {"supplierId":"mock-airhub","offerId":"%s","search":%s}""".formatted(offerId, SEARCH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offerId").value(offerId));
        post("/api/v1/flights/reprice", "meridian", """
                {"supplierId":"mock-airhub","offerId":"gone","search":%s}""".formatted(SEARCH))
                .andExpect(status().isGone());
    }

    @Test
    void booksOnceForAnIdempotencyKeyAndCancels() throws Exception {
        String offerId = firstOfferId("mock-airhub");
        String first = post("/api/v1/flights/book", "meridian", book(offerId, "Mehta", "bk-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.pnr").isString())
                .andReturn().getResponse().getContentAsString();
        String again = post("/api/v1/flights/book", "meridian", book(offerId, "Mehta", "bk-1"))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(again).isEqualTo(first);

        String ref = JsonPath.read(first, "$.supplierRef");
        post("/api/v1/flights/cancel", "meridian", """
                {"supplierId":"mock-airhub","supplierRef":"%s"}""".formatted(ref))
                .andExpect(status().isNoContent());
    }

    @Test
    void aRejectionIsAnAnswerNotAnError() throws Exception {
        post("/api/v1/flights/book", "meridian", book(firstOfferId("mock-airhub"), "Soldout", "bk-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.reason").isString());
    }

    @Test
    void refusesSuppliersTheBankHasSwitchedOff() throws Exception {
        // Meridian has farebox switched off in the seed.
        post("/api/v1/flights/reprice", "meridian", """
                {"supplierId":"mock-farebox","offerId":"x","search":%s}""".formatted(SEARCH))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidTravellerNames() throws Exception {
        post("/api/v1/flights/book", "meridian", book(firstOfferId("mock-airhub"), "M3hta", "bk-3"))
                .andExpect(status().isBadRequest());
    }
}
