package com.examguard.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.event.FlagRaisedEvent;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class AsyncScoringPipelineTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private ExamAssignmentRepository assignmentRepository;

    @Autowired
    private ExamSessionRepository sessionRepository;

    @Autowired
    private SignalRepository signalRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private AppUser admin;
    private AppUser candidate1;
    private Exam exam;
    private ExamSession session;

    @BeforeEach
    void setUp() {
        admin = userRepository.findByUsername("admin").orElseThrow();
        candidate1 = userRepository.findByUsername("candidate1").orElseThrow();

        exam = new Exam();
        exam.setTitle("M4 Async Pipeline Exam");
        exam.setDescription("M4 integration test");
        exam.setStatus(ExamStatus.ACTIVE);
        exam.setDurationMinutes(60);
        exam.setNoticeVersion(1);
        exam.setNoticeText("Monitoring notice for M4 async scoring test.");
        exam.setCreatedBy(admin.getId());
        exam.setCreatedAt(Instant.now());
        exam = examRepository.save(exam);

        assignmentRepository.save(new ExamAssignment(exam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE, Instant.now()));

        Instant now = Instant.now();
        session = new ExamSession();
        session.setExamId(exam.getId());
        session.setCandidateId(candidate1.getId());
        session.setStatus(SessionStatus.ACTIVE);
        session.setNoticeAckedAt(now);
        session.setStartedAt(now);
        session.setRiskScore(0);
        session.setSignalCount(0);
        session.setFlagCount(0);
        session = sessionRepository.save(session);
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            if (exam != null) {
                List<UUID> sessionIds = sessionRepository.findByExamId(exam.getId()).stream()
                    .map(ExamSession::getId)
                    .toList();
                if (!sessionIds.isEmpty()) {
                    signalRepository.deleteBySessionIdIn(sessionIds);
                }
                flagRepository.deleteByExamId(exam.getId());
                sessionRepository.deleteByExamId(exam.getId());
                assignmentRepository.deleteByExamId(exam.getId());
                examRepository.deleteById(exam.getId());
            }
        });
    }

    @Test
    void syntheticOverlayAndBenignSignal_runAsyncPipeline_dedupeAndPublishEvents() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        Instant now = Instant.now();

        // Batch 1: synthetic overlay (R1 + R1B = 75 HIGH) + benign allowlisted toast (score 0)
        String batch1 = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", List.of(
                Map.of(
                    "type", "DOM_ELEMENT_ADDED",
                    "clientTime", now,
                    "seq", 1,
                    "payload", Map.of(
                        "tag", "div",
                        "selector", "body > div#synthetic-overlay",
                        "position", "fixed",
                        "zIndex", 2147483647,
                        "opacity", 0.01,
                        "pointerEvents", "none",
                        "coveragePct", 95.0,
                        "attrs", Map.of()
                    )
                ),
                Map.of(
                    "type", "DOM_ELEMENT_ADDED",
                    "clientTime", now,
                    "seq", 2,
                    "payload", Map.of(
                        "tag", "div",
                        "selector", "body > div#toast",
                        "position", "fixed",
                        "zIndex", 2147483647,
                        "coveragePct", 10.0,
                        "attrs", Map.of("data-exam-ui", "toast"),
                        "allowlisted", true
                    )
                )
            )
        ));

        mockMvc.perform(post("/api/sessions/{id}/signals", session.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(batch1))
            .andExpect(status().isAccepted());

        // Wait up to 5s for async scoringExecutor to finish
        List<Flag> flags = awaitFlags(session.getId(), 1);
        assertThat(flags).hasSize(1);
        Flag flag = flags.get(0);
        assertThat(flag.getRuleId()).isEqualTo("R1_OVERLAY");
        assertThat(flag.getSeverity()).isEqualTo(Severity.HIGH);
        assertThat(flag.getScore()).isEqualTo(75);
        assertThat(flag.getSignalCount()).isEqualTo(1);
        assertThat(flag.getSummary().toLowerCase()).doesNotContain("cheat");

        ExamSession updatedSession = awaitSessionAggregates(session.getId(), 2, 1, 75);
        assertThat(updatedSession.getRiskScore()).isEqualTo(75);

        List<Signal> stored = signalRepository.findBySessionIdOrderByServerTimeAsc(session.getId());
        assertThat(stored).hasSize(2);
        assertThat(stored.get(0).getScore()).isEqualTo(75);
        assertThat(stored.get(0).getFlagId()).isEqualTo(flag.getId());
        assertThat(stored.get(1).getScore()).isEqualTo(0);
        assertThat(stored.get(1).getFlagId()).isNull();

        assertThat(applicationEvents.stream(FlagRaisedEvent.class).toList())
            .anyMatch(ev -> ev.flagId().equals(flag.getId()) && ev.examId().equals(exam.getId()) && ev.created());
        assertThat(applicationEvents.stream(SessionChangedEvent.class).toList())
            .anyMatch(ev -> ev.sessionId().equals(session.getId()) && ev.examId().equals(exam.getId()));

        // Batch 2: same rule + same selector within 30s -> deduped into existing flag (signalCount=2)
        String batch2 = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now.plusSeconds(5),
            "signals", List.of(
                Map.of(
                    "type", "DOM_ELEMENT_ADDED",
                    "clientTime", now.plusSeconds(5),
                    "seq", 3,
                    "payload", Map.of(
                        "tag", "div",
                        "selector", "body > div#synthetic-overlay",
                        "position", "fixed",
                        "zIndex", 2147483647,
                        "opacity", 0.5,
                        "pointerEvents", "auto",
                        "coveragePct", 80.0
                    )
                )
            )
        ));

        mockMvc.perform(post("/api/sessions/{id}/signals", session.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(batch2))
            .andExpect(status().isAccepted());

        awaitSessionAggregates(session.getId(), 3, 1, 75);
        List<Flag> afterDedupe = flagRepository.findBySessionIdOrderByCreatedAtAsc(session.getId());
        assertThat(afterDedupe).hasSize(1);
        assertThat(afterDedupe.get(0).getSignalCount()).isEqualTo(2);
        assertThat(afterDedupe.get(0).getScore()).isEqualTo(75);
    }

    private List<Flag> awaitFlags(UUID sessionId, int expectedCount) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (Instant.now().isBefore(deadline)) {
            List<Flag> flags = flagRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
            if (flags.size() >= expectedCount) {
                return flags;
            }
            Thread.sleep(50);
        }
        return flagRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }

    private ExamSession awaitSessionAggregates(UUID sessionId, int expectedSignals, int expectedFlags, int expectedRisk)
        throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (Instant.now().isBefore(deadline)) {
            ExamSession s = sessionRepository.findById(sessionId).orElseThrow();
            if (s.getSignalCount() >= expectedSignals && s.getFlagCount() >= expectedFlags && s.getRiskScore() == expectedRisk) {
                return s;
            }
            Thread.sleep(50);
        }
        return sessionRepository.findById(sessionId).orElseThrow();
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
