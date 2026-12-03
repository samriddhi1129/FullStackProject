package com.examguard.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Signal;
import com.examguard.common.event.SignalsPersistedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class SignalIngestControllerTest {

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
    private Exam activeExam;
    private ExamSession activeSession;
    private ExamSession unackedSession;
    private ExamSession endedSession;

    @BeforeEach
    void setUp() {
        admin = userRepository.findByUsername("admin").orElseThrow();
        candidate1 = userRepository.findByUsername("candidate1").orElseThrow();

        activeExam = new Exam();
        activeExam.setTitle("M2 Ingest Exam");
        activeExam.setDescription("M2 test");
        activeExam.setStatus(ExamStatus.ACTIVE);
        activeExam.setDurationMinutes(60);
        activeExam.setNoticeVersion(1);
        activeExam.setNoticeText("Monitoring notice for M2 ingest test.");
        activeExam.setCreatedBy(admin.getId());
        activeExam.setCreatedAt(Instant.now());
        activeExam = examRepository.save(activeExam);

        assignmentRepository.save(new ExamAssignment(activeExam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE, Instant.now()));

        Instant now = Instant.now();
        activeSession = createSession(SessionStatus.ACTIVE, now, now);
        unackedSession = createSession(SessionStatus.CREATED, null, null);
        endedSession = createSession(SessionStatus.ENDED, now.minusSeconds(300), now.minusSeconds(300));
        endedSession.setEndedAt(now);
        endedSession = sessionRepository.save(endedSession);
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            if (activeExam != null) {
                List<UUID> sessionIds = sessionRepository.findByExamId(activeExam.getId()).stream()
                    .map(ExamSession::getId)
                    .toList();
                if (!sessionIds.isEmpty()) {
                    signalRepository.deleteBySessionIdIn(sessionIds);
                }
                flagRepository.deleteByExamId(activeExam.getId());
                sessionRepository.deleteByExamId(activeExam.getId());
                assignmentRepository.deleteByExamId(activeExam.getId());
                examRepository.deleteById(activeExam.getId());
            }
        });
    }

    @Test
    void ingestSignals_persistsBatch_isIdempotent_andPublishesEvent() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        UUID batchId = UUID.randomUUID();
        Instant now = Instant.now();

        String body = objectMapper.writeValueAsString(Map.of(
            "batchId", batchId,
            "clientSentAt", now,
            "signals", List.of(
                Map.of(
                    "type", "VISIBILITY_HIDDEN",
                    "clientTime", now.minusSeconds(2),
                    "seq", 1,
                    "payload", Map.of("visibilityState", "hidden", "customMeta", "kept", "keystrokes", "should-be-stripped")
                ),
                Map.of(
                    "type", "VISIBILITY_VISIBLE",
                    "clientTime", now,
                    "seq", 2,
                    "payload", Map.of("visibilityState", "visible", "hiddenForMs", 2000)
                )
            )
        ));

        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.accepted").value(2))
            .andExpect(jsonPath("$.duplicate").value(false))
            .andExpect(jsonPath("$.nextExpectedSeq").value(3));

        List<Signal> stored = signalRepository.findBySessionIdOrderByServerTimeAsc(activeSession.getId());
        assertThat(stored).hasSize(2);

        JsonNode payload0 = objectMapper.readTree(stored.get(0).getPayload());
        assertThat(payload0.get("customMeta").asText()).isEqualTo("kept");
        assertThat(payload0.has("keystrokes")).isFalse();

        assertThat(applicationEvents.stream(SignalsPersistedEvent.class).toList())
            .anyMatch(ev -> ev.sessionId().equals(activeSession.getId()) && ev.signalIds().size() == 2);

        // Retry same batchId -> duplicate:true, accepted:0, no extra rows
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.accepted").value(0))
            .andExpect(jsonPath("$.duplicate").value(true))
            .andExpect(jsonPath("$.nextExpectedSeq").value(3));

        assertThat(signalRepository.findBySessionIdOrderByServerTimeAsc(activeSession.getId())).hasSize(2);
    }

    @Test
    void ingestSignals_concurrentDuplicateRetriesInsertOnlyOnce() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        UUID batchId = UUID.randomUUID();
        Instant now = Instant.now();

        String body = objectMapper.writeValueAsString(Map.of(
            "batchId", batchId,
            "clientSentAt", now,
            "signals", List.of(
                Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", 1, "payload", Map.of())
            )
        ));

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                tasks.add(() -> mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                        .session(cand1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                    .andReturn()
                    .getResponse()
                    .getStatus());
            }
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isEqualTo(202);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(signalRepository.findBySessionIdOrderByServerTimeAsc(activeSession.getId())).hasSize(1);
    }

    @Test
    void ingestSignals_marksClockSkew_andEnforcesGuardsAndLimits() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        MockHttpSession cand2 = loginAs("candidate2", "cand123");
        Instant now = Instant.now();

        // Other candidate -> 403 FORBIDDEN
        String smallBody = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", List.of(Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", 1, "payload", Map.of()))
        ));
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand2)
                .contentType(MediaType.APPLICATION_JSON)
                .content(smallBody))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Unacked session -> 403 NOTICE_NOT_ACKNOWLEDGED
        mockMvc.perform(post("/api/sessions/{id}/signals", unackedSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(smallBody))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOTICE_NOT_ACKNOWLEDGED"));

        // Ended session -> 409 SESSION_CLOSED
        mockMvc.perform(post("/api/sessions/{id}/signals", endedSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(smallBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("SESSION_CLOSED"));

        // Clock skew (>10 min) -> accepted with payload._skew=true
        String skewBody = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", List.of(Map.of(
                "type", "WINDOW_BLUR",
                "clientTime", now.minus(20, ChronoUnit.MINUTES),
                "seq", 1,
                "payload", Map.of()
            ))
        ));
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(skewBody))
            .andExpect(status().isAccepted());

        List<Signal> stored = signalRepository.findBySessionIdOrderByServerTimeAsc(activeSession.getId());
        assertThat(stored).hasSize(1);
        JsonNode skewPayload = objectMapper.readTree(stored.get(0).getPayload());
        assertThat(skewPayload.get("_skew").asBoolean()).isTrue();
        assertThat(stored.get(0).getServerTime()).isAfter(now.minusSeconds(5));

        // > 100 signals -> 413 PAYLOAD_TOO_LARGE
        List<Map<String, Object>> tooMany = new ArrayList<>();
        for (int i = 1; i <= 101; i++) {
            tooMany.add(Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", i, "payload", Map.of()));
        }
        String overCountBody = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", tooMany
        ));
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(overCountBody))
            .andExpect(status().isPayloadTooLarge())
            .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));

        // > 64 KB body -> 413 PAYLOAD_TOO_LARGE
        String hugeAttr = "x".repeat(70_000);
        String overBytesBody = "{\"batchId\":\"" + UUID.randomUUID() + "\",\"signals\":[{\"type\":\"DOM_ELEMENT_ADDED\",\"clientTime\":\"" + now + "\",\"seq\":1,\"payload\":{\"pad\":\"" + hugeAttr + "\"}}]}";
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(overBytesBody))
            .andExpect(status().isPayloadTooLarge())
            .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));

        // Single signal payload > 4 KB -> 400 VALIDATION_FAILED
        String overSignalLimitBody = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", List.of(Map.of(
                "type", "DOM_ELEMENT_ADDED",
                "clientTime", now,
                "seq", 2,
                "payload", Map.of("pad", "y".repeat(5000))
            ))
        ));
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(overSignalLimitBody))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void ingestSignals_rateLimitsAfter10BatchesIn10Seconds() throws Exception {
        MockHttpSession cand1 = loginAs("candidate1", "cand123");
        Instant now = Instant.now();

        for (int i = 1; i <= 10; i++) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("batchId", UUID.randomUUID());
            payload.put("clientSentAt", now);
            payload.put("signals", List.of(Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", i, "payload", Map.of())));

            mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                    .session(cand1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isAccepted());
        }

        // 11th batch within 10 s -> 429 RATE_LIMITED with Retry-After header
        String eleventh = objectMapper.writeValueAsString(Map.of(
            "batchId", UUID.randomUUID(),
            "clientSentAt", now,
            "signals", List.of(Map.of("type", "FULLSCREEN_EXIT", "clientTime", now, "seq", 11, "payload", Map.of()))
        ));
        mockMvc.perform(post("/api/sessions/{id}/signals", activeSession.getId())
                .session(cand1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(eleventh))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"))
            .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    private ExamSession createSession(SessionStatus status, Instant noticeAckedAt, Instant startedAt) {
        ExamSession session = new ExamSession();
        session.setExamId(activeExam.getId());
        session.setCandidateId(candidate1.getId());
        session.setStatus(status);
        session.setNoticeAckedAt(noticeAckedAt);
        session.setStartedAt(startedAt);
        session.setRiskScore(0);
        session.setSignalCount(0);
        session.setFlagCount(0);
        return sessionRepository.save(session);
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
