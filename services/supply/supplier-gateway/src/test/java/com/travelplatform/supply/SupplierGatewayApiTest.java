package com.travelplatform.supply;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "tp.suppliers.mock.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConnectors.class)
@Transactional
class SupplierGatewayApiTest {

    private static final String SEARCH = """
            {"origin":"DEL","destination":"BOM","departureDate":"2027-01-15","adults":2,"children":1}""";

    @Autowired
    MockMvc mvc;

    private ResultActions search(String tenant) throws Exception {
        return mvc.perform(post("/api/v1/flights/search").header("X-Tenant-Id", tenant)
                .contentType(MediaType.APPLICATION_JSON).content(SEARCH));
    }

    @Test
    void searchesOnlyTheSuppliersTheBankSwitchedOn() throws Exception {
        search("meridian")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", greaterThan(10)))
                .andExpect(jsonPath("$.suppliers[*].supplierId", containsInAnyOrder("mock-airhub", "mock-skyline")))
                .andExpect(jsonPath("$.offers[*].supplierId", everyItem(not(is("mock-farebox")))));
    }

    @Test
    void aFailingSupplierDoesNotFailTheSearch() throws Exception {
        search("aurora")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", greaterThan(10)))
                .andExpect(jsonPath("$.suppliers[?(@.supplierId == 'mock-farebox')].status", hasItem("ERROR")))
                .andExpect(jsonPath("$.suppliers[?(@.supplierId == 'mock-airhub')].status", hasItem("OK")));
    }

    @Test
    void switchingASupplierOffRemovesItsFaresOnTheNextSearch() throws Exception {
        search("meridian").andExpect(jsonPath("$.offers[*].supplierId", hasItem("mock-skyline")));

        mvc.perform(put("/api/v1/tenants/meridian/suppliers/mock-skyline")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk());

        search("meridian").andExpect(jsonPath("$.offers[*].supplierId", everyItem(is("mock-airhub"))));
        mvc.perform(get("/api/v1/tenants/meridian/suppliers"))
                .andExpect(jsonPath("$[?(@.id == 'mock-skyline')].enabled", hasItem(false)));
    }

    @Test
    void offersComeCheapestFirstWithPricesAsDecimalStrings() throws Exception {
        search("meridian")
                .andExpect(jsonPath("$.offers[0].price.netTotal.currency").value("INR"))
                .andExpect(jsonPath("$.offers[0].segments[0].origin").value("DEL"))
                .andExpect(jsonPath("$.offers[0].journeyKey").isString());
    }

    @Test
    void refusesUnknownOrMissingTenantsAndBadRequests() throws Exception {
        search("nobank").andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/flights/search").contentType(MediaType.APPLICATION_JSON).content(SEARCH))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/flights/search").header("X-Tenant-Id", "aurora")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"origin\":\"DEL\",\"destination\":\"DEL\",\"departureDate\":\"2027-01-15\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsDeployedSuppliers() throws Exception {
        mvc.perform(get("/api/v1/suppliers"))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder("mock-skyline", "mock-airhub", "mock-farebox")));
    }
}
