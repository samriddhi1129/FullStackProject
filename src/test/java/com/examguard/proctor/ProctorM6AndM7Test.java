package com.examguard.proctor;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.examguard.common.dto.WsEventEnvelope;
import com.examguard.common.dto.WsEventType;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.proctor.repo.ProctorFlagRepository;
import com.examguard.proctor.service.ProctorBroadcastServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class ProctorM6AndM7Test {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private ProctorFlagRepository proctorFlagRepository;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private ExamSessionRepository sessionRepository;

    @Autowired
    private ProctorTestFixtures fixtures;

    private final List<UUID> createdExamIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        fixtures.cleanupExams(createdExamIds);
        createdExamIds.clear();
    }

    @Test
    void m6SyntheticFixturePublishesFlagCreatedAndFlagUpdatedEvents() throws Exception {
        AppUser admin = fixtures.requireUser("admin");
        AppUser proctor1 = fixtures.requireUser("proctor1");
        AppUser candidate1 = fixtures.requireUser("candidate1");

        Exam exam = fixtures.createExam("Proctor M6 Fixture Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());
        fixtures.assign(exam.getId(), proctor1.getId(), AssignmentRole.PROCTOR);
        fixtures.assign(exam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE);

        Instant t0 = Instant.parse("2026-06-06T10:00:00Z");
        ExamSession session = fixtures.createSession(
                exam.getId(), candidate1.getId(), SessionStatus.ACTIVE,
                t0, t0, null, t0, 0, 0, 0);

        String proctorCookie = loginCookie("proctor1", "proctor123");
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        client.setMessageConverter(converter);

        BlockingQueue<WsEventEnvelope> received = new LinkedBlockingQueue<>();
        WebSocketHttpHeaders wsHeaders = new WebSocketHttpHeaders();
        wsHeaders.add(HttpHeaders.COOKIE, proctorCookie);

        StompSession stompSession = client.connectAsync(
                "ws://localhost:" + port + "/ws",
                wsHeaders,
                new StompSessionHandlerAdapter() {
                }).get(3, TimeUnit.SECONDS);

        stompSession.subscribe("/topic/exams/" + exam.getId() + "/flags", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WsEventEnvelope.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                if (payload instanceof WsEventEnvelope envelope) {
                    received.offer(envelope);
                }
            }
        });

        try {
            Thread.sleep(150);

            Flag flag = fixtures.raiseSyntheticFlag(
                    session.getId(), exam.getId(), "R1_OVERLAY", Severity.HIGH, 60,
                    "Fixed overlay observed",
                    "Full-viewport fixed element appeared above exam content",
                    t0.plusSeconds(10));

            WsEventEnvelope created = received.poll(2, TimeUnit.SECONDS);
            assertThat(created).isNotNull();
            assertThat(created.type()).isEqualTo(WsEventType.FLAG_CREATED);
            assertThat(created.flag().id()).isEqualTo(flag.getId());
            assertThat(created.flag().score()).isEqualTo(60);

            fixtures.extendFlag(flag.getId(), 75, Severity.HIGH, t0.plusSeconds(20));

            WsEventEnvelope updated = received.poll(2, TimeUnit.SECONDS);
            assertThat(updated).isNotNull();
            assertThat(updated.type()).isEqualTo(WsEventType.FLAG_UPDATED);
            assertThat(updated.flag().id()).isEqualTo(flag.getId());
            assertThat(updated.flag().score()).isEqualTo(75);
            assertThat(updated.flag().signalCount()).isEqualTo(2);
        } finally {
            stompSession.disconnect();
            client.stop();
        }
    }

    @Test
    void m7FlagListUsesIndexAndQueriesScaleUnder500SessionsAndFlags() throws Exception {
        AppUser admin = fixtures.requireUser("admin");
        AppUser proctor1 = fixtures.requireUser("proctor1");
        AppUser candidate1 = fixtures.requireUser("candidate1");

        Exam exam = fixtures.createExam("Proctor M7 Scale Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());
        fixtures.assign(exam.getId(), proctor1.getId(), AssignmentRole.PROCTOR);

        Instant now = Instant.parse("2026-06-07T10:00:00Z");
        List<ExamSession> sessions = new ArrayList<>(500);
        for (int i = 0; i < 500; i++) {
            ExamSession s = new ExamSession();
            s.setExamId(exam.getId());
            s.setCandidateId(candidate1.getId());
            s.setStatus(SessionStatus.ACTIVE);
            s.setNoticeAckedAt(now);
            s.setStartedAt(now);
            s.setLastSignalAt(now.plusSeconds(i));
            s.setRiskScore(i % 100);
            s.setSignalCount(5);
            s.setFlagCount(1);
            sessions.add(s);
        }
        sessions = sessionRepository.saveAll(sessions);

        List<Flag> flags = new ArrayList<>(500);
        for (int i = 0; i < 500; i++) {
            Flag f = new Flag();
            f.setSessionId(sessions.get(i).getId());
            f.setExamId(exam.getId());
            f.setRuleId("R1_OVERLAY");
            f.setSeverity(i % 2 == 0 ? Severity.HIGH : Severity.LOW);
            f.setScore(i % 2 == 0 ? 60 : 15);
            f.setStatus(FlagStatus.OPEN);
            f.setTitle("Overlay review cue");
            f.setSummary("Fixed element observed above exam content");
            f.setFirstSignalAt(now.plusSeconds(i));
            f.setLastSignalAt(now.plusSeconds(i));
            f.setSignalCount(1);
            f.setCreatedAt(now.plusSeconds(i));
            f.setUpdatedAt(now.plusSeconds(i));
            flags.add(f);
        }
        flagRepository.saveAll(flags);

        String flagPlan = jdbcTemplate.queryForObject(
                "EXPLAIN ANALYZE SELECT id, session_id, exam_id, rule_id, severity, score, status, "
                        + "title, summary, first_signal_at, last_signal_at, signal_count, created_at, updated_at "
                        + "FROM flag WHERE exam_id = ? AND status = ? AND severity = ? ORDER BY created_at DESC LIMIT 20",
                String.class,
                exam.getId(),
                "OPEN",
                "HIGH");
        assertThat(flagPlan).containsIgnoringCase("IDX_FLAG_EXAM_STATUS_SEVERITY");

        String sessionPlan = jdbcTemplate.queryForObject(
                "EXPLAIN ANALYZE SELECT id, exam_id, candidate_id, status, notice_acked_at, started_at, ended_at, "
                        + "last_signal_at, risk_score, signal_count, flag_count "
                        + "FROM exam_session WHERE exam_id = ? AND status = ? AND risk_score >= ? ORDER BY risk_score DESC LIMIT 20",
                String.class,
                exam.getId(),
                "ACTIVE",
                50);
        assertThat(sessionPlan).containsIgnoringCase("IDX_SESSION_EXAM_STATUS");

        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");

        long startNs = System.nanoTime();
        mockMvc.perform(get("/api/exams/{examId}/flags", exam.getId())
                .param("status", "OPEN")
                .param("severity", "HIGH")
                .param("page", "0")
                .param("size", "20")
                .session(proctor1Session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(250));

        mockMvc.perform(get("/api/exams/{examId}/sessions", exam.getId())
                .param("status", "ACTIVE")
                .param("minRisk", "50")
                .param("page", "0")
                .param("size", "20")
                .session(proctor1Session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(250));
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
        assertThat(elapsedMs).isLessThan(5000L);
    }

    @Test
    void m7BroadcastUnder500SessionsKeepsThrottleMapBoundedAndEvictsExpiredEntries() throws Exception {
        AppUser admin = fixtures.requireUser("admin");
        AppUser candidate1 = fixtures.requireUser("candidate1");

        Exam exam = fixtures.createExam("Proctor M7 Broadcast Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());

        Instant now = Instant.parse("2026-06-07T11:00:00Z");
        List<ExamSession> sessions = new ArrayList<>(500);
        for (int i = 0; i < 500; i++) {
            ExamSession s = new ExamSession();
            s.setExamId(exam.getId());
            s.setCandidateId(candidate1.getId());
            s.setStatus(SessionStatus.ACTIVE);
            s.setNoticeAckedAt(now);
            s.setStartedAt(now);
            s.setLastSignalAt(now);
            s.setRiskScore(60);
            s.setSignalCount(1);
            s.setFlagCount(0);
            sessions.add(s);
        }
        sessions = sessionRepository.saveAll(sessions);

        List<Message<?>> sentMessages = Collections.synchronizedList(new ArrayList<>());
        MessageChannel recordingChannel = (message, timeout) -> {
            sentMessages.add(message);
            return true;
        };

        ProctorBroadcastServiceImpl service = new ProctorBroadcastServiceImpl(
                flagRepository,
                proctorFlagRepository,
                sessionRepository,
                userRepository,
                new SimpMessagingTemplate(recordingChannel),
                1000L,
                200L);

        try {
            // Fire 3 rapid updates per session across 500 sessions (1500 events total)
            for (ExamSession s : sessions) {
                for (int round = 0; round < 3; round++) {
                    service.onSessionChanged(new SessionChangedEvent(s.getId(), exam.getId()));
                }
            }

            assertThat(service.throttleMapSize()).isEqualTo(500);

            // Wait up to 3s for initial 500 + 500 coalesced flushes = 1000 messages
            // (coalesced from 1500)
            long deadline = System.currentTimeMillis() + 3000L;
            while (sentMessages.size() < 1000 && System.currentTimeMillis() < deadline) {
                Thread.sleep(25);
            }
            assertThat(sentMessages.size()).isEqualTo(1000);
            assertThat(sentMessages.get(0).getPayload()).isInstanceOf(WsEventEnvelope.class);
            WsEventEnvelope sample = (WsEventEnvelope) sentMessages.get(0).getPayload();
            assertThat(sample.type()).isEqualTo(WsEventType.SESSION_UPDATED);
            assertThat(sample.examId()).isEqualTo(exam.getId());

            Thread.sleep(250);
            int evicted = service.evictExpiredThrottleEntries();
            assertThat(evicted).isEqualTo(500);
            assertThat(service.throttleMapSize()).isEqualTo(0);
        } finally {
            service.shutdown();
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

    private String loginCookie(String username, String password) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> res = restTemplate.postForEntity(
                "/api/auth/login",
                new HttpEntity<>("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", headers),
                String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> cookies = res.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(cookies).isNotNull().isNotEmpty();
        return cookies.get(0).split(";", 2)[0];
    }
}
