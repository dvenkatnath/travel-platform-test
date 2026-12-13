package com.travelplatform.engagement.loyalty;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LoyaltyApiTest {

    @Autowired
    MockMvc mvc;

    private ResultActions hold(String tenant, String member, long points, String key) throws Exception {
        return mvc.perform(post("/api/v1/points/holds").header("X-Tenant-Id", tenant).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":\"%s\",\"points\":%d,\"idempotencyKey\":\"%s\"}".formatted(member, points, key)));
    }

    @Test
    void showsTheBalanceInTheBanksOwnPoints() throws Exception {
        mvc.perform(get("/api/v1/members/mer-2001/points").header("X-Tenant-Id", "meridian"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(18200))
                .andExpect(jsonPath("$.value").value("7280"))
                .andExpect(jsonPath("$.programme.pointsName").value("Meridian Miles"));
    }

    @Test
    void holdsThenCommitsOrReleases() throws Exception {
        String body = hold("aurora", "aur-1001", 10_000, "b1").andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("5000"))
                .andReturn().getResponse().getContentAsString();
        String holdId = JsonPath.read(body, "$.holdId");
        mvc.perform(get("/api/v1/members/aur-1001/points").header("X-Tenant-Id", "aurora"))
                .andExpect(jsonPath("$.available").value(32_500));
        mvc.perform(post("/api/v1/points/holds/" + holdId + "/release").header("X-Tenant-Id", "aurora"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/members/aur-1001/points").header("X-Tenant-Id", "aurora"))
                .andExpect(jsonPath("$.available").value(42_500));
    }

    @Test
    void pointsNeverCrossBanks() throws Exception {
        // An Aurora member does not exist in Meridian's loyalty system.
        mvc.perform(get("/api/v1/members/aur-1001/points").header("X-Tenant-Id", "meridian"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/members/aur-1001/points").header("X-Tenant-Id", "nobank"))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesOverspending() throws Exception {
        hold("saffron", "saf-3002", 9_999, "x").andExpect(status().isConflict())
                .andExpect(jsonPath("$.kind").value("INSUFFICIENT_POINTS"));
    }
}
