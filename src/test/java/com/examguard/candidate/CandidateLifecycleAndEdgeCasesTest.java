package com.examguard.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.candidate.service.SessionAbandonJob;
import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Signal;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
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
class CandidateLifecycleAndEdgeCasesTest {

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
    private SessionAbandonJob abandonJob;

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
        exam.setTitle("M5/M7 Lifecycle Exam");
        exam.setDescription("M5 and M7 tests");
        exam.setStatus(ExamStatus.ACTIVE);
        exam.setDurationMinutes(60);
        exam.setNoticeVersion(1);
        exam.setNoticeText("Monitoring notice for lifecycle and edge case tests.");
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
        session.setRiskScore(75);
        session.setSignalCount(3);
        session.setFlagCount(1);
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
    void getSession_redactsScoresAndEnforcesOwnership() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        MockHttpSession cand2 = loginAs("candidate2", "cand123");

        // Owner sees session without riskScore, flagCount, or maxSeverity
        mockMvc.perform(get("/api/sessions/{id}", session.getId()).session(cand1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(session.getId().toString()))
            .andExpect(jsonPath("$.signalCount").value(3))
            .andExpect(jsonPath("$.riskScore").doesNotExist())
            .andExpect(jsonPath("$.flagCount").doesNotExist())
            .andExpect(jsonPath("$.maxSeverity").doesNotExist());

        // Candidate2 cannot read Candidate1's session
        mockMvc.perform(get("/api/sessions/{id}", session.getId()).session(cand2))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void endSession_isIdempotentAndRedactsScores() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");

        mockMvc.perform(post("/api/sessions/{id}/end", session.getId()).session(cand1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ENDED"))
            .andExpect(jsonPath("$.endedAt").isNotEmpty())
            .andExpect(jsonPath("$.riskScore").doesNotExist())
            .andExpect(jsonPath("$.flagCount").doesNotExist());

        // Calling end again is idempotent -> 200 OK
        mockMvc.perform(post("/api/sessions/{id}/end", session.getId()).session(cand1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ENDED"));

        assertThat(applicationEvents.stream(SessionChangedEvent.class).toList())
            .anyMatch(ev -> ev.sessionId().equals(session.getId()) && ev.examId().equals(exam.getId()));
    }

    @Test
    void abandonJob_marksStaleActiveSessionsAsAbandoned() {
        Instant oldSignalTime = Instant.now().minusSeconds(600);
        session.setLastSignalAt(oldSignalTime);
        session = sessionRepository.save(session);

        int abandoned = abandonJob.abandonSessionsBefore(Instant.now().minusSeconds(300));
        assertThat(abandoned).isGreaterThanOrEqualTo(1);

        ExamSession reloaded = sessionRepository.findById(session.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(SessionStatus.ABANDONED);
        assertThat(reloaded.getEndedAt()).isNotNull();
    }

    @Test
    void sequenceGaps_outOfOrder_maxBatch100_andMalformedJson() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        Instant now = Instant.now();

        // Malformed JSON -> 400 VALIDATION_FAILED
        mockMvc.perform(post("/api/sessions/{id}/signals", session.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{bad-json"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // Batch 1: seq 1, then gap to seq 4 (_seqGap=true), then out-of-order seq 2 (_outOfOrder=true)
        String body = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", List.of(
                Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", 1, "payload", Map.of()),
                Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", 4, "payload", Map.of()),
                Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", 2, "payload", Map.of())
            )
        ));

        mockMvc.perform(post("/api/sessions/{id}/signals", session.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.accepted").value(3))
            .andExpect(jsonPath("$.nextExpectedSeq").value(5));

        List<Signal> stored = signalRepository.findBySessionIdOrderByServerTimeAsc(session.getId());
        assertThat(stored).hasSize(3);
        JsonNode p1 = objectMapper.readTree(stored.get(1).getPayload());
        JsonNode p2 = objectMapper.readTree(stored.get(2).getPayload());
        assertThat(p1.get("_seqGap").asBoolean()).isTrue();
        assertThat(p2.get("_outOfOrder").asBoolean()).isTrue();

        // Max boundary: exactly 100 signals succeeds with 202
        List<Map<String, Object>> hundred = new ArrayList<>();
        for (int i = 5; i < 105; i++) {
            hundred.add(Map.of("type", "DOM_ELEMENT_REMOVED", "clientTime", now, "seq", i, "payload", Map.of()));
        }
        String batch100 = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", hundred
        ));
        mockMvc.perform(post("/api/sessions/{id}/signals", session.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(batch100))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.accepted").value(100))
            .andExpect(jsonPath("$.nextExpectedSeq").value(105));

        Instant deadline = Instant.now().plusSeconds(5);
        while (Instant.now().isBefore(deadline)) {
            if (sessionRepository.findById(session.getId()).orElseThrow().getSignalCount() >= 106) {
                break;
            }
            Thread.sleep(50);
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
