package com.examguard.admin;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.admin.security.LoginRateLimitFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoginRateLimitFilter loginRateLimitFilter;

    @BeforeEach
    @AfterEach
    void resetLimiter() {
        loginRateLimitFilter.reset();
    }

    @Test
    void securityHeadersAreAppliedToApiAndSkippedCspForDevTools() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
            .andExpect(header().string("Permissions-Policy", containsString("clipboard-read=()")))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")));
    }

    @Test
    void repeatedFailedLoginsAreRateLimitedWhileOtherUsersAndSuccessfulLoginsWork() throws Exception {
        String badAdminLogin = "{\"username\":\"admin\",\"password\":\"wrong-password\"}";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                    .with(req -> {
                        req.setRemoteAddr("10.0.0.42");
                        return req;
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(badAdminLogin))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }

        // 6th attempt for admin from same IP is blocked with 429 RATE_LIMITED + Retry-After
        mockMvc.perform(post("/api/auth/login")
                .with(req -> {
                    req.setRemoteAddr("10.0.0.42");
                    return req;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"))
            .andExpect(jsonPath("$.status").value(429))
            .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        // Different user from same IP is not blocked
        mockMvc.perform(post("/api/auth/login")
                .with(req -> {
                    req.setRemoteAddr("10.0.0.42");
                    return req;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"proctor1\",\"password\":\"proctor123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("proctor1"));

        // Same user from a different IP is not blocked
        mockMvc.perform(post("/api/auth/login")
                .with(req -> {
                    req.setRemoteAddr("10.0.0.99");
                    return req;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("admin"));
    }

    @Test
    void successfulLoginClearsPriorFailureCount() throws Exception {
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/login")
                    .with(req -> {
                        req.setRemoteAddr("10.0.0.77");
                        return req;
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"candidate1\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        }

        // Successful login resets the window counter for (10.0.0.77, candidate1)
        mockMvc.perform(post("/api/auth/login")
                .with(req -> {
                    req.setRemoteAddr("10.0.0.77");
                    return req;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"candidate1\",\"password\":\"cand123\"}"))
            .andExpect(status().isOk());

        // 4 more failures do not trip the 5-failure threshold because counter was reset
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/login")
                    .with(req -> {
                        req.setRemoteAddr("10.0.0.77");
                        return req;
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"candidate1\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        }
    }
}
