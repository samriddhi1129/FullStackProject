package com.examguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    private static final UUID SAMPLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void authLifecycleWorksWithSessionCookie() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MockHttpSession session = loginAs("candidate1", "cand123");

        mockMvc.perform(get("/api/auth/me").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("candidate1"))
            .andExpect(jsonPath("$.role").value("CANDIDATE"));

        mockMvc.perform(post("/api/auth/logout").session(session))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").session(session))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/ws"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @ParameterizedTest(name = "[{index}] {0} {1} unauthenticated -> 401")
    @MethodSource("endpointMatrix")
    void unauthenticatedRequestsReturn401(HttpMethod method, String path, boolean adminAllowed, boolean proctorAllowed, boolean candidateAllowed) throws Exception {
        mockMvc.perform(requestFor(method, path))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @ParameterizedTest(name = "[{index}] {0} {1} role matrix")
    @MethodSource("endpointMatrix")
    void roleAccessMatrixIsEnforced(HttpMethod method, String path, boolean adminAllowed, boolean proctorAllowed, boolean candidateAllowed) throws Exception {
        MockHttpSession adminSession = loginAs("admin", "admin123");
        MockHttpSession proctorSession = loginAs("proctor1", "proctor123");
        MockHttpSession candidateSession = loginAs("candidate1", "cand123");

        assertAccess(adminSession, method, path, adminAllowed);
        assertAccess(proctorSession, method, path, proctorAllowed);
        assertAccess(candidateSession, method, path, candidateAllowed);
    }

    private void assertAccess(MockHttpSession session, HttpMethod method, String path, boolean expectedAllowed) throws Exception {
        MvcResult result = mockMvc.perform(requestFor(method, path).session(session)).andReturn();
        int status = result.getResponse().getStatus();

        if (!expectedAllowed) {
            assertThat(status)
                .as("Expected 403 Forbidden for %s %s", method, path)
                .isEqualTo(403);
            JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
            assertThat(body.get("code").asText()).isEqualTo("FORBIDDEN");
        } else {
            assertThat(status)
                .as("Expected access allowed (not 401/403) for %s %s", method, path)
                .isNotIn(401, 403);
            if (status == 501) {
                JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
                assertThat(body.get("status").asInt()).isEqualTo(501);
                assertThat(body.get("code").asText()).isEqualTo("NOT_IMPLEMENTED");
                assertThat(body.hasNonNull("message")).isTrue();
                assertThat(body.hasNonNull("details")).isTrue();
                assertThat(body.hasNonNull("timestamp")).isTrue();
            }
        }
    }

    private MockHttpSession loginAs(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private static MockHttpServletRequestBuilder requestFor(HttpMethod method, String path) {
        if (HttpMethod.GET.equals(method)) {
            return get(path);
        }
        if (HttpMethod.POST.equals(method)) {
            return post(path).contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        if (HttpMethod.PUT.equals(method)) {
            return put(path).contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        if (HttpMethod.PATCH.equals(method)) {
            return patch(path).contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        if (HttpMethod.DELETE.equals(method)) {
            return delete(path);
        }
        throw new IllegalArgumentException("Unsupported method: " + method);
    }

    static Stream<Arguments> endpointMatrix() {
        String id = SAMPLE_ID.toString();
        return Stream.of(
            // Admin endpoints
            Arguments.of(HttpMethod.POST, "/api/exams", true, false, false),
            Arguments.of(HttpMethod.PUT, "/api/exams/" + id, true, false, false),
            Arguments.of(HttpMethod.PUT, "/api/exams/" + id + "/status", true, false, false),
            Arguments.of(HttpMethod.DELETE, "/api/exams/" + id, true, false, false),
            Arguments.of(HttpMethod.POST, "/api/admin/users", true, false, false),
            Arguments.of(HttpMethod.GET, "/api/admin/users", true, false, false),
            Arguments.of(HttpMethod.POST, "/api/exams/" + id + "/assignments", true, false, false),
            Arguments.of(HttpMethod.POST, "/api/exams/" + id + "/assignments/bulk", true, false, false),
            Arguments.of(HttpMethod.GET, "/api/exams/" + id + "/assignments", true, false, false),
            Arguments.of(HttpMethod.DELETE, "/api/exams/" + id + "/assignments/" + id, true, false, false),
            Arguments.of(HttpMethod.GET, "/api/admin/exams/" + id + "/overview", true, false, false),
            Arguments.of(HttpMethod.GET, "/api/admin/audit", true, false, false),
            Arguments.of(HttpMethod.POST, "/api/admin/loadtest/seed", true, false, false),
            Arguments.of(HttpMethod.DELETE, "/api/admin/loadtest/" + id, true, false, false),
            Arguments.of(HttpMethod.GET, "/api/admin/loadtest/results", true, false, false),
            Arguments.of(HttpMethod.GET, "/api/admin/loadtest/results/" + id, true, false, false),

            // Shared exam read endpoints (route allowed for all authenticated roles; fine-grained assignment checked inside service)
            Arguments.of(HttpMethod.GET, "/api/exams", true, true, true),
            Arguments.of(HttpMethod.GET, "/api/exams/" + id, true, true, true),

            // Candidate endpoints
            Arguments.of(HttpMethod.POST, "/api/exams/" + id + "/sessions", false, false, true),
            Arguments.of(HttpMethod.POST, "/api/sessions/" + id + "/ack-notice", false, false, true),
            Arguments.of(HttpMethod.GET, "/api/sessions/" + id + "/paper", false, false, true),
            Arguments.of(HttpMethod.POST, "/api/sessions/" + id + "/signals", false, false, true),
            Arguments.of(HttpMethod.POST, "/api/sessions/" + id + "/end", false, false, true),
            Arguments.of(HttpMethod.GET, "/api/sessions/" + id, false, false, true),

            // Proctor + Admin endpoints
            Arguments.of(HttpMethod.GET, "/api/proctor/exams", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/exams/" + id + "/sessions", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/exams/" + id + "/flags", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/flags/" + id, true, true, false),
            Arguments.of(HttpMethod.PATCH, "/api/flags/" + id + "/review", true, true, false),
            Arguments.of(HttpMethod.POST, "/api/flags/" + id + "/notes", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/flags/" + id + "/reviews", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/sessions/" + id + "/timeline", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/proctor/sessions/" + id, true, true, false),
            Arguments.of(HttpMethod.GET, "/api/exams/" + id + "/export/flags.csv", true, true, false),
            Arguments.of(HttpMethod.GET, "/api/proctor/ws-info", true, true, false)
        );
    }
}
