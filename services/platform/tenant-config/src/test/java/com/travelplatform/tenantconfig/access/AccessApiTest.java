package com.travelplatform.tenantconfig.access;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Console users and rights against the migrated in-memory database with the demo staff seeded. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccessApiTest {

    @Autowired
    MockMvc mvc;

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String json) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void listsEachBanksOwnUsers() throws Exception {
        mvc.perform(get("/api/v1/tenants/meridian/console-users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem("neha")))
                .andExpect(jsonPath("$[?(@.id == 'priya')]").isEmpty())
                // Disabled users sort last.
                .andExpect(jsonPath("$[2].status").value("DISABLED"));
    }

    @Test
    void invitesAtTheBanksDomainOnlyAndOncePerEmail() throws Exception {
        String body = """
                {"name":"Ira Das","email":"Ira.Das@aurorabank.example","title":"Analyst","roles":["REPORTS"]}""";
        send(post("/api/v1/tenants/aurora/console-users"), body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("ira-das"))
                .andExpect(jsonPath("$.email").value("ira.das@aurorabank.example"))
                .andExpect(jsonPath("$.status").value("INVITED"));
        send(post("/api/v1/tenants/aurora/console-users"), body)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail", containsString("already has")));
        send(post("/api/v1/tenants/aurora/console-users"), body.replace("aurorabank.example", "gmail.com"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail", containsString("@aurorabank.example")));
        send(post("/api/v1/tenants/aurora/console-users"), body.replace("\"REPORTS\"", "\"GOD_MODE\""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invitedUsersBecomeActiveAtFirstSignInAndDisabledUsersCannotSignIn() throws Exception {
        mvc.perform(post("/api/v1/tenants/aurora/console-users/sana/sign-in"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.lastSignInAt").isNotEmpty());
        mvc.perform(post("/api/v1/tenants/meridian/console-users/omar/sign-in"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.detail", containsString("disabled")));
        mvc.perform(post("/api/v1/tenants/meridian/console-users/priya/sign-in")).andExpect(status().isNotFound());
    }

    @Test
    void changesRightsButNeverLocksTheBankOut() throws Exception {
        send(put("/api/v1/tenants/aurora/console-users/rahul"), """
                {"roles":["BRANDING","REPORTS"],"status":"ACTIVE","actorId":"priya"}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[1]").value("REPORTS"));
        // Priya cannot take away her own user rights...
        send(put("/api/v1/tenants/aurora/console-users/priya"), """
                {"roles":["BRANDING"],"status":"ACTIVE","actorId":"priya"}""")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail", containsString("your own")));
        // ...and nobody else can either while she is the only user admin.
        send(put("/api/v1/tenants/aurora/console-users/priya"), """
                {"roles":["BRANDING","USERS"],"status":"DISABLED"}""")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail", containsString("at least one")));
        // Once Rahul can manage users too, the platform team can disable Priya.
        send(put("/api/v1/tenants/aurora/console-users/rahul"), """
                {"roles":["BRANDING","USERS"],"status":"ACTIVE","actorId":"priya"}""").andExpect(status().isOk());
        send(put("/api/v1/tenants/aurora/console-users/priya"), """
                {"roles":["BRANDING","USERS"],"status":"DISABLED"}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISABLED"));
    }

    @Test
    void signInPolicyIsCheckedAndSaved() throws Exception {
        mvc.perform(get("/api/v1/tenants/saffron/console-sign-in-policy"))
                .andExpect(jsonPath("$.sessionHours").value(4)).andExpect(jsonPath("$.emailDomain").value("saffronfinance.example"));
        send(put("/api/v1/tenants/saffron/console-sign-in-policy"), """
                {"sessionHours":2,"mfaRequired":true,"emailDomain":"saffronfinance.example"}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionHours").value(2));
        send(put("/api/v1/tenants/saffron/console-sign-in-policy"), """
                {"sessionHours":24,"mfaRequired":true}""")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail", containsString("1 to 12")));
    }
}
