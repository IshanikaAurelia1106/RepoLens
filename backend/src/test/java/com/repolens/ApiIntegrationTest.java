package com.repolens;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void authConfigAndFullDemoWorkspaceEndToEndFlow() throws Exception {
        mockMvc.perform(get("/api/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoModeEnabled").value(true));

        MvcResult demoResult = mockMvc.perform(post("/api/auth/demo").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.demo").value(true))
                .andReturn();

        Cookie sessionCookie = demoResult.getResponse().getCookie("REPOLENS_TOKEN");
        assertThat(sessionCookie).isNotNull();

        mockMvc.perform(get("/api/dashboard/summary").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRepositories").value(5))
                .andExpect(jsonPath("$.totalContributors").value(4))
                .andExpect(jsonPath("$.totalCommits").value(36))
                .andExpect(jsonPath("$.databaseStatus.connected").value(true));

        mockMvc.perform(get("/api/repositories").cookie(sessionCookie).param("language", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("repolens-core-api"));

        mockMvc.perform(get("/api/issues").cookie(sessionCookie).param("state", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/pull-requests").cookie(sessionCookie).param("status", "MERGED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/analytics/overview").cookie(sessionCookie).param("range", "30d"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCommitsInRange").isNumber());

        mockMvc.perform(put("/api/settings").cookie(sessionCookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"syncIntervalMinutes\":30,\"themePreference\":\"warm\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncIntervalMinutes").value(30))
                .andExpect(jsonPath("$.themePreference").value("warm"));
    }

    @Test
    void githubWebhookValidatesHmacSignature() throws Exception {
        String payload = "{\"action\":\"published\"}";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-webhook-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = "sha256=" + HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(post("/api/webhooks/github")
                        .header("X-GitHub-Event", "ping")
                        .header("X-Hub-Signature-256", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));

        mockMvc.perform(post("/api/webhooks/github")
                        .header("X-GitHub-Event", "ping")
                        .header("X-Hub-Signature-256", "sha256=invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());
    }
}
