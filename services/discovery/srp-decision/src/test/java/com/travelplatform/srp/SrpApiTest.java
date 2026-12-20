package com.travelplatform.srp;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.srp.source.OfferSource;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SrpApiTest.Fixture.class)
@Transactional
class SrpApiTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        @Bean
        @Primary
        OfferSource mockMarket() {
            return (tenant, request) -> MockMarket.delBom();
        }

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(MockMarket.TODAY.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata"));
        }
    }

    private static final String SEARCH = """
            "search":{"origin":"DEL","destination":"BOM","departureDate":"2027-01-15","adults":1}""";

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    record Leg(java.time.OffsetDateTime departure) {}

    @Test
    void flightTimesFromTheGatewayKeepTheirAirportOffset() {
        // Customers see times as printed on the ticket, so +05:30 must not be turned into UTC on the way in.
        Leg leg = json.readValue("""
                {"departure":"2027-01-15T06:00:00+05:30"}""", Leg.class);
        assertThat(leg.departure().getOffset()).isEqualTo(ZoneOffset.ofHoursMinutes(5, 30));
        assertThat(leg.departure().getHour()).isEqualTo(6);
        assertThat(json.writeValueAsString(leg)).contains("2027-01-15T06:00:00+05:30");
    }

    private ResultActions results(String tenant, String extra) throws Exception {
        return mvc.perform(post("/api/v1/flights/results").header("X-Tenant-Id", tenant)
                .contentType(MediaType.APPLICATION_JSON).content("{" + SEARCH + extra + "}"));
    }

    @Test
    void customersGetRankedJourneysWithReasonsAndNoSupplierDetails() throws Exception {
        results("aurora", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", greaterThan(5)))
                .andExpect(jsonPath("$.journeys[0].badges", hasItem("RECOMMENDED")))
                .andExpect(jsonPath("$.topPick.reasons[0]").isString())
                .andExpect(jsonPath("$.summary.cheapestPrice.currency").value("INR"))
                .andExpect(content().string(not(containsString("mock-"))))
                .andExpect(content().string(not(containsString("margin"))));
    }

    @Test
    void auroraCardOfferShowsAStrikePrice() throws Exception {
        results("aurora", ",\"sort\":\"CHEAPEST\"")
                .andExpect(jsonPath("$.journeys[0].fares[0].promotion").value("₹300 off with Aurora card"))
                .andExpect(jsonPath("$.journeys[0].fares[0].strikePrice.amount").isString());
    }

    @Test
    void meridianPrivateBankingCustomersPayNoMarkup() throws Exception {
        String standard = results("meridian", ",\"sort\":\"CHEAPEST\"").andReturn().getResponse().getContentAsString();
        String privateCustomer = results("meridian", ",\"sort\":\"CHEAPEST\",\"customer\":{\"segment\":\"PRIVATE\"}")
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(cheapest(privateCustomer)).isLessThan(cheapest(standard));
    }

    @Test
    void specialFaresNeedEligibility() throws Exception {
        results("saffron", "").andExpect(jsonPath("$.journeys[*].fares[*].fareType", everyItem(is("PUBLISHED"))));
        results("saffron", ",\"customer\":{\"eligibleFareTypes\":[\"SENIOR_CITIZEN\"]}")
                .andExpect(jsonPath("$.journeys[*].fares[*].fareType", hasItem("SENIOR_CITIZEN")));
    }

    @Test
    void policyCanBeReadUpdatedAndSimulatedBeforeSaving() throws Exception {
        mvc.perform(get("/api/v1/tenants/saffron/srp/policy"))
                .andExpect(jsonPath("$.strategy").value("MARGIN_FIRST"));

        String draft = """
                {"policy":{"strategy":"CUSTOMER_FIRST","defaultMarkup":{"name":"Low","percent":1,"fixedInr":0}},""" + SEARCH + "}";
        mvc.perform(post("/api/v1/tenants/saffron/srp/simulate").contentType(MediaType.APPLICATION_JSON).content(draft))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current.topFive[0].supplierId").isString())
                .andExpect(jsonPath("$.draft.stats.promotionsApplied").value(0))
                .andExpect(jsonPath("$.marginChange.amount", containsString("-")));

        mvc.perform(put("/api/v1/tenants/saffron/srp/policy").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"BALANCED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/tenants/saffron/srp/policy"))
                .andExpect(jsonPath("$.strategy").value("BALANCED"))
                .andExpect(jsonPath("$.guardrails.maxTopPickPremiumPercent").value(10));
    }

    @Test
    void refusesUnknownTenantsAndBadPolicies() throws Exception {
        results("nobank", "").andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/tenants/aurora/srp/policy").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"BALANCED\",\"defaultMarkup\":{\"name\":\"x\",\"percent\":-5}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tenants/aurora/srp/policy"))
                .andExpect(jsonPath("$.defaultMarkup.percent", not(nullValue())));
    }

    @Test
    void quotesTheChosenFareAtTheSamePriceAsTheResultsPage() throws Exception {
        String page = results("aurora", "").andReturn().getResponse().getContentAsString();
        String offerRef = com.jayway.jsonpath.JsonPath.read(page, "$.journeys[0].fares[0].offerRef");
        String shownPrice = com.jayway.jsonpath.JsonPath.read(page, "$.journeys[0].fares[0].price.amount");
        quote("aurora", offerRef, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offerRef").value(offerRef))
                .andExpect(jsonPath("$.sell.amount").value(shownPrice))
                .andExpect(jsonPath("$.margin.amount").isString())
                .andExpect(jsonPath("$.segments[0].origin").value("DEL"));
    }

    @Test
    void quoteSaysWhenTheFareIsGoneOrNotForThisCustomer() throws Exception {
        String gone = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("mock-airhub|nope".getBytes());
        quote("aurora", gone, "").andExpect(status().isGone());
        quote("aurora", "%%%", "").andExpect(status().isBadRequest());

        String page = results("saffron", ",\"customer\":{\"eligibleFareTypes\":[\"SENIOR_CITIZEN\"]}")
                .andReturn().getResponse().getContentAsString();
        java.util.List<String> senior = com.jayway.jsonpath.JsonPath.read(page, "$.journeys[*].fares[?(@.fareType == 'SENIOR_CITIZEN')].offerRef");
        quote("saffron", senior.getFirst(), "").andExpect(status().isForbidden());
    }

    private ResultActions quote(String tenant, String offerRef, String extra) throws Exception {
        return mvc.perform(post("/api/v1/flights/quote").header("X-Tenant-Id", tenant).contentType(MediaType.APPLICATION_JSON)
                .content("{\"offerRef\":\"" + offerRef + "\"," + SEARCH + extra + "}"));
    }

    private static java.math.BigDecimal cheapest(String json) {
        int i = json.indexOf("\"cheapestPrice\":{\"amount\":\"") + 27;
        return new java.math.BigDecimal(json.substring(i, json.indexOf('"', i)));
    }
}
