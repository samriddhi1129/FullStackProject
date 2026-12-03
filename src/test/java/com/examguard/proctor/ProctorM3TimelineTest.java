package com.examguard.proctor;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.SignalType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class ProctorM3TimelineTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProctorTestFixtures fixtures;

    private final List<UUID> createdExamIds = new ArrayList<>();

    private AppUser admin;
    private AppUser proctor1;
    private AppUser proctor2;
    private AppUser candidate1;
    private Exam exam;
    private ExamSession session;

    private final Instant tAck = Instant.parse("2026-06-03T10:00:00Z");
    private final Instant tStart = Instant.parse("2026-06-03T10:00:10Z");
    private final Instant tBenign = Instant.parse("2026-06-03T10:01:00Z");
    private final Instant tOverlay = Instant.parse("2026-06-03T10:02:00Z");
    private final Instant tFlagUpdated = Instant.parse("2026-06-03T10:02:20Z");
    private final Instant tReview = Instant.parse("2026-06-03T10:03:00Z");
    private final Instant tEnd = Instant.parse("2026-06-03T10:05:00Z");

    @BeforeEach
    void setUp() {
        admin = fixtures.requireUser("admin");
        proctor1 = fixtures.requireUser("proctor1");
        proctor2 = fixtures.requireUser("proctor2");
        candidate1 = fixtures.requireUser("candidate1");

        exam = fixtures.createExam("Proctor M3 Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());
        fixtures.assign(exam.getId(), proctor1.getId(), AssignmentRole.PROCTOR);
        fixtures.assign(exam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE);

        session = fixtures.createSession(
            exam.getId(), candidate1.getId(), SessionStatus.ENDED,
            tAck, tStart, tEnd, tFlagUpdated, 60, 2, 1
        );

        UUID batchId = UUID.randomUUID();
        fixtures.createSignal(
            session.getId(), batchId, SignalType.DOM_ELEMENT_ADDED,
            tBenign, tBenign, "{\"allowlisted\":true}", 0, "BENIGN", null
        );

        Flag flag = fixtures.createFlag(
            session.getId(), exam.getId(), "R1_OVERLAY", Severity.HIGH, 60,
            FlagStatus.CONFIRMED, "Fixed overlay observed",
            "Full-viewport fixed element appeared above exam content",
            tOverlay, tFlagUpdated, 2
        );

        fixtures.createSignal(
            session.getId(), batchId, SignalType.DOM_ELEMENT_ADDED,
            tOverlay, tOverlay, "{\"tag\":\"div\",\"zIndex\":2147483647}", 60, "R1_OVERLAY", flag.getId()
        );

        fixtures.createReview(
            flag.getId(), proctor1.getId(), FlagStatus.CONFIRMED,
            "Confirmed review cue for follow-up", tReview
        );
    }

    @AfterEach
    void tearDown() {
        fixtures.cleanupExams(createdExamIds);
        createdExamIds.clear();
    }

    @Test
    void unauthorizedAndMissingSessionAreHandledProperly() throws Exception {
        MockHttpSession proctor2Session = loginAs("proctor2", "proctor123");
        MockHttpSession candidateSession = loginAs("candidate1", "cand123");

        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId()))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId()).session(candidateSession))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", UUID.randomUUID()).session(proctor2Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void timelineOrdersEventsAndFiltersBenignAndDateRange() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");

        // Default includeBenign=false: 7 items (NOTICE_ACKED, SESSION_STARTED, SIGNAL(score=60), FLAG_CREATED, FLAG_UPDATED, REVIEW, SESSION_ENDED)
        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId()).session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(7)))
            .andExpect(jsonPath("$[0].kind").value("NOTICE_ACKED"))
            .andExpect(jsonPath("$[1].kind").value("SESSION_STARTED"))
            .andExpect(jsonPath("$[2].kind").value("SIGNAL"))
            .andExpect(jsonPath("$[2].severity").value("HIGH"))
            .andExpect(jsonPath("$[3].kind").value("FLAG_CREATED"))
            .andExpect(jsonPath("$[4].kind").value("FLAG_UPDATED"))
            .andExpect(jsonPath("$[5].kind").value("REVIEW"))
            .andExpect(jsonPath("$[6].kind").value("SESSION_ENDED"));

        // includeBenign=true includes the score=0 signal at tBenign (8 items)
        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId())
                .param("includeBenign", "true")
                .session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(8)))
            .andExpect(jsonPath("$[2].kind").value("SIGNAL"))
            .andExpect(jsonPath("$[2].severity").value("NONE"))
            .andExpect(jsonPath("$[3].kind").value("SIGNAL"))
            .andExpect(jsonPath("$[3].severity").value("HIGH"));

        // from/to range filter
        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId())
                .param("from", tOverlay.toString())
                .param("to", tReview.toString())
                .session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(4)))
            .andExpect(jsonPath("$[0].kind").value("SIGNAL"))
            .andExpect(jsonPath("$[1].kind").value("FLAG_CREATED"))
            .andExpect(jsonPath("$[2].kind").value("FLAG_UPDATED"))
            .andExpect(jsonPath("$[3].kind").value("REVIEW"));

        // Invalid range (from > to) -> 400 VALIDATION_FAILED
        mockMvc.perform(get("/api/sessions/{sessionId}/timeline", session.getId())
                .param("from", tEnd.toString())
                .param("to", tStart.toString())
                .session(proctor1Session))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private MockHttpSession loginAs(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
