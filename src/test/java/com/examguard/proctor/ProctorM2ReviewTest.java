package com.examguard.proctor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.examguard.common.event.FlagReviewedEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class ProctorM2ReviewTest {

    @TestConfiguration
    static class EventRecorderConfig {
        final List<FlagReviewedEvent> reviewedEvents = new ArrayList<>();

        @EventListener
        synchronized void onFlagReviewed(FlagReviewedEvent event) {
            reviewedEvents.add(event);
        }

        synchronized void clear() {
            reviewedEvents.clear();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProctorTestFixtures fixtures;

    @Autowired
    private EventRecorderConfig eventRecorder;

    private final List<UUID> createdExamIds = new ArrayList<>();

    private AppUser admin;
    private AppUser proctor1;
    private AppUser proctor2;
    private AppUser candidate1;
    private Exam exam;
    private ExamSession session;
    private Flag flag;

    @BeforeEach
    void setUp() {
        eventRecorder.clear();
        admin = fixtures.requireUser("admin");
        proctor1 = fixtures.requireUser("proctor1");
        proctor2 = fixtures.requireUser("proctor2");
        candidate1 = fixtures.requireUser("candidate1");

        exam = fixtures.createExam("Proctor M2 Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());
        fixtures.assign(exam.getId(), proctor1.getId(), AssignmentRole.PROCTOR);
        fixtures.assign(exam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE);

        Instant base = Instant.parse("2026-06-02T10:00:00Z");
        session = fixtures.createSession(
            exam.getId(), candidate1.getId(), SessionStatus.ACTIVE,
            base, base, null, base.plusSeconds(200), 60, 27, 1
        );

        Instant firstSig = base.plusSeconds(100);
        Instant lastSig = base.plusSeconds(110);
        flag = fixtures.createFlag(
            session.getId(), exam.getId(), "R1_OVERLAY", Severity.HIGH, 60,
            FlagStatus.OPEN, "Fixed overlay observed",
            "Full-viewport fixed element appeared above exam content",
            firstSig, lastSig, 2
        );

        UUID batchId = UUID.randomUUID();
        // 12 context signals before firstSig -> only 10 closest should be returned
        for (int i = 12; i >= 1; i--) {
            Instant t = firstSig.minusSeconds(i * 5L);
            fixtures.createSignal(
                session.getId(), batchId, SignalType.DOM_ELEMENT_REMOVED,
                t, t, "{\"seq\":" + (100 - i) + "}", 0, "BENIGN", null
            );
        }
        // 2 evidence signals linked to flag
        fixtures.createSignal(
            session.getId(), batchId, SignalType.DOM_ELEMENT_ADDED,
            firstSig, firstSig, "{\"tag\":\"div\",\"zIndex\":2147483647}", 60, "R1_OVERLAY", flag.getId()
        );
        fixtures.createSignal(
            session.getId(), batchId, SignalType.DOM_ELEMENT_ADDED,
            lastSig, lastSig, "{\"tag\":\"div\",\"zIndex\":2147483647}", 60, "R1_OVERLAY", flag.getId()
        );
        // 12 context signals after lastSig -> only 10 closest should be returned
        for (int i = 1; i <= 12; i++) {
            Instant t = lastSig.plusSeconds(i * 5L);
            fixtures.createSignal(
                session.getId(), batchId, SignalType.WINDOW_BLUR,
                t, t, "{\"after\":" + i + "}", 0, null, null
            );
        }
    }

    @AfterEach
    void tearDown() {
        fixtures.cleanupExams(createdExamIds);
        createdExamIds.clear();
    }

    @Test
    void unassignedProctorAndCandidateAreRejectedAndMissingFlagReturns404() throws Exception {
        MockHttpSession proctor2Session = loginAs("proctor2", "proctor123");
        MockHttpSession candidateSession = loginAs("candidate1", "cand123");
        UUID missing = UUID.randomUUID();

        // Candidate rejected
        mockMvc.perform(get("/api/flags/{flagId}", flag.getId()).session(candidateSession))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Unassigned proctor2 rejected on all 4 M2 endpoints
        mockMvc.perform(get("/api/flags/{flagId}", flag.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_REVIEW\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(post("/api/flags/{flagId}/notes", flag.getId())
                .session(proctor2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"Checking\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(get("/api/flags/{flagId}/reviews", flag.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        // Missing flag -> 404
        mockMvc.perform(get("/api/flags/{flagId}", missing).session(proctor2Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(patch("/api/flags/{flagId}/review", missing)
                .session(proctor2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_REVIEW\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(post("/api/flags/{flagId}/notes", missing)
                .session(proctor2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"Note\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(get("/api/flags/{flagId}/reviews", missing).session(proctor2Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void flagDetailReturnsEvidenceContextBounded10BeforeAnd10AfterAndReviews() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");

        fixtures.createReview(
            flag.getId(), proctor1.getId(), FlagStatus.OPEN,
            "Initial observation note", Instant.parse("2026-06-02T10:02:00Z")
        );

        mockMvc.perform(get("/api/flags/{flagId}", flag.getId()).session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.flag.id").value(flag.getId().toString()))
            .andExpect(jsonPath("$.flag.advisory").value(true))
            .andExpect(jsonPath("$.flag.candidate.username").value("candidate1"))
            .andExpect(jsonPath("$.evidence", hasSize(2)))
            .andExpect(jsonPath("$.evidence[0].ruleId").value("R1_OVERLAY"))
            .andExpect(jsonPath("$.context", hasSize(20)))
            // Earliest in context should be 10*5=50s before firstSig (not 60s or 55s)
            .andExpect(jsonPath("$.context[0].serverTime").value("2026-06-02T10:00:50Z"))
            .andExpect(jsonPath("$.context[9].serverTime").value("2026-06-02T10:01:35Z"))
            .andExpect(jsonPath("$.context[10].serverTime").value("2026-06-02T10:01:55Z"))
            .andExpect(jsonPath("$.context[19].serverTime").value("2026-06-02T10:02:40Z"))
            .andExpect(jsonPath("$.reviews", hasSize(1)))
            .andExpect(jsonPath("$.reviews[0].note").value("Initial observation note"));
    }

    @Test
    void reviewTransitionsValidationNotesAndHistoryWorkCorrectly() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");

        // OPEN -> IN_REVIEW (note optional)
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_REVIEW\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.flag.status").value("IN_REVIEW"))
            .andExpect(jsonPath("$.review.statusSet").value("IN_REVIEW"))
            .andExpect(jsonPath("$.review.reviewer.username").value("proctor1"));

        assertThat(eventRecorder.reviewedEvents).hasSize(1);
        assertThat(eventRecorder.reviewedEvents.get(0).flagId()).isEqualTo(flag.getId());

        // IN_REVIEW -> IN_REVIEW -> 409 CONFLICT
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_REVIEW\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        // IN_REVIEW -> CONFIRMED without note -> 400 VALIDATION_FAILED
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CONFIRMED\",\"note\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // Add standalone note while IN_REVIEW -> 201 Created with statusSet = IN_REVIEW
        mockMvc.perform(post("/api/flags/{flagId}/notes", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"Observing element opacity in context\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusSet").value("IN_REVIEW"))
            .andExpect(jsonPath("$.note").value("Observing element opacity in context"));

        // Empty note on POST /notes -> 400 VALIDATION_FAILED
        mockMvc.perform(post("/api/flags/{flagId}/notes", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // IN_REVIEW -> CONFIRMED with note -> 200
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CONFIRMED\",\"note\":\"Confirmed overlay element for follow-up\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.flag.status").value("CONFIRMED"))
            .andExpect(jsonPath("$.review.statusSet").value("CONFIRMED"));

        // CONFIRMED -> IN_REVIEW -> 409 CONFLICT
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_REVIEW\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        // CONFIRMED -> DISMISSED with note -> 200
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DISMISSED\",\"note\":\"Reclassified after checking candidate browser UI\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.flag.status").value("DISMISSED"));

        // DISMISSED -> CONFIRMED with note -> 200
        mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                .session(proctor1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CONFIRMED\",\"note\":\"Re-confirmed after second review\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.flag.status").value("CONFIRMED"));

        // GET /reviews returns all 5 review records in chronological order
        mockMvc.perform(get("/api/flags/{flagId}/reviews", flag.getId()).session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(5)))
            .andExpect(jsonPath("$[0].statusSet").value("IN_REVIEW"))
            .andExpect(jsonPath("$[1].statusSet").value("IN_REVIEW"))
            .andExpect(jsonPath("$[2].statusSet").value("CONFIRMED"))
            .andExpect(jsonPath("$[3].statusSet").value("DISMISSED"))
            .andExpect(jsonPath("$[4].statusSet").value("CONFIRMED"));
    }

    @Test
    void concurrentReviewOnlyAllowsOneWinnerAndReturns409ToSecond() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");
        MockHttpSession adminSession = loginAs("admin", "admin123");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Integer> task1 = () -> {
            ready.countDown();
            go.await();
            return mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                    .session(proctor1Session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"CONFIRMED\",\"note\":\"Proctor confirmed\"}"))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> task2 = () -> {
            ready.countDown();
            go.await();
            return mockMvc.perform(patch("/api/flags/{flagId}/review", flag.getId())
                    .session(adminSession)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"CONFIRMED\",\"note\":\"Admin confirmed\"}"))
                .andReturn().getResponse().getStatus();
        };

        try {
            Future<Integer> f1 = pool.submit(task1);
            Future<Integer> f2 = pool.submit(task2);
            ready.await();
            go.countDown();

            List<Integer> statuses = List.of(f1.get(), f2.get());
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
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
