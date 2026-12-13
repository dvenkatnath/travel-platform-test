package com.travelplatform.transaction.payments;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentsApiTest {

    @Autowired
    MockMvc mvc;

    private ResultActions authorize(String tenant, String type, String token, String key) throws Exception {
        return mvc.perform(post("/api/v1/payments/authorize").header("X-Tenant-Id", tenant).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"amount":5378,"method":{"type":"%s","token":"%s"},"idempotencyKey":"%s","reference":"BK-1"}"""
                        .formatted(type, token, key)));
    }

    @Test
    void authorisesThenCaptures() throws Exception {
        String body = authorize("aurora", "CARD", "tok_visa_4242", "a1").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHORIZED"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        mvc.perform(post("/api/v1/payments/" + id + "/capture").header("X-Tenant-Id", "aurora"))
                .andExpect(jsonPath("$.status").value("CAPTURED"));
        mvc.perform(post("/api/v1/payments/" + id + "/void").header("X-Tenant-Id", "aurora"))
                .andExpect(status().isConflict());
    }

    @Test
    void aDeclineIsAnAnswer() throws Exception {
        authorize("meridian", "UPI", "fail@upi", "a2").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.declineReason").isString());
    }

    @Test
    void aPaymentBelongsToOneBank() throws Exception {
        String body = authorize("aurora", "UPI", "asha@okaurora", "a3").andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        mvc.perform(post("/api/v1/payments/" + id + "/capture").header("X-Tenant-Id", "saffron"))
                .andExpect(status().isBadRequest());
        authorize("nobank", "UPI", "asha@okaurora", "a4").andExpect(status().isForbidden());
    }

    @Test
    void refusesCardNumbers() throws Exception {
        authorize("aurora", "CARD", "4111111111111111", "a5").andExpect(status().isBadRequest());
    }
}
