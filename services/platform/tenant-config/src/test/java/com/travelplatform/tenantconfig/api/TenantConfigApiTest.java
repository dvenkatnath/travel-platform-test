package com.travelplatform.tenantconfig.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Runs the real service against an in-memory database migrated by Flyway with the demo banks seeded. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TenantConfigApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void listsTheThreeDemoBanks() throws Exception {
        mvc.perform(get("/api/v1/tenants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].displayName", contains("Aurora Bank", "Meridian Bank", "Saffron Finance")));
    }

    @Test
    void experienceCarriesBrandingFontsAndActiveLayoutWithAnEtag() throws Exception {
        mvc.perform(get("/api/v1/tenants/meridian/experience"))
                .andExpect(status().isOk())
                .andExpect(header().exists("ETag"))
                .andExpect(jsonPath("$.branding.theme").value("CLASSIC"))
                .andExpect(jsonPath("$.branding.primaryColor").value("#0F6B53"))
                .andExpect(jsonPath("$.branding.pointsName").value("Meridian Miles"))
                .andExpect(jsonPath("$.branding.pointsDisplay.mode").value("EARN"))
                .andExpect(jsonPath("$.branding.pointsDisplay.earnPercent").value("3"))
                .andExpect(jsonPath("$.branding.effectiveFonts.heading").value("Figtree"))
                .andExpect(jsonPath("$.layout.version").value(2))
                .andExpect(jsonPath("$.layout.widgets", contains("TABS", "SEARCH", "BALANCE", "OFFER", "TRIPS")));
    }

    @Test
    void eachBankLooksDifferent() throws Exception {
        mvc.perform(get("/api/v1/tenants/aurora/experience")).andExpect(jsonPath("$.branding.theme").value("PREMIUM"));
        mvc.perform(get("/api/v1/tenants/saffron/experience")).andExpect(jsonPath("$.branding.theme").value("VIVID"));
    }

    @Test
    void switchingThemeIsOneCallAndKeepsTheOldLayoutForRollback() throws Exception {
        mvc.perform(put("/api/v1/tenants/aurora/theme").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"theme\":\"VIVID\",\"applyPresetLayout\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branding.theme").value("VIVID"))
                .andExpect(jsonPath("$.branding.effectiveFonts.body").value("Plus Jakarta Sans"))
                .andExpect(jsonPath("$.layout.version").value(3))
                .andExpect(jsonPath("$.layout.note").value("Vivid preset"));

        mvc.perform(post("/api/v1/tenants/aurora/layouts/2/activate")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/tenants/aurora/experience")).andExpect(jsonPath("$.layout.version").value(2));
        mvc.perform(get("/api/v1/tenants/aurora/layouts")).andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void publishesAReorderedLayout() throws Exception {
        mvc.perform(post("/api/v1/tenants/saffron/layouts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"widgets\":[\"SEARCH\",\"BALANCE\",\"TRUST\"],\"note\":\"Festive sale\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/api/v1/tenants/saffron/experience"))
                .andExpect(jsonPath("$.layout.widgets", contains("SEARCH", "BALANCE", "TRUST")));
    }

    @Test
    void refusesLayoutsWithoutSearchOrWithUnknownWidgets() throws Exception {
        mvc.perform(post("/api/v1/tenants/saffron/layouts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"widgets\":[\"GREET\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("SEARCH")));
        mvc.perform(post("/api/v1/tenants/saffron/layouts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"widgets\":[\"SEARCH\",\"CASINO\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updatesBrandingAndRejectsUnreadableColours() throws Exception {
        String body = """
                {"theme":"CLASSIC","primaryColor":"#14532D","accentColor":"#FACC15",
                 "logoUrl":"/assets/demo/aurora/logo.svg","headingFont":"Poppins","pointsName":"Aurora Rewards",
                 "pointsDisplay":{"mode":"EARN","earnPercent":4.5}}""";
        mvc.perform(put("/api/v1/tenants/aurora/branding").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectiveFonts.heading").value("Poppins"))
                .andExpect(jsonPath("$.effectiveFonts.body").value("Figtree"))
                .andExpect(jsonPath("$.pointsDisplay.mode").value("EARN"))
                .andExpect(jsonPath("$.pointsDisplay.earnPercent").value("4.5"));

        mvc.perform(put("/api/v1/tenants/aurora/branding").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("#14532D", "#FDE68A")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("too light")));
    }

    @Test
    void unknownBanksAreNotFoundAndBadIdsAreRejected() throws Exception {
        mvc.perform(get("/api/v1/tenants/nobank/experience")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenants/Bad..Id/experience")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/tenants/aurora/layouts/99/activate")).andExpect(status().isNotFound());
    }
}
