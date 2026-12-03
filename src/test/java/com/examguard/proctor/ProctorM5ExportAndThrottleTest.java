package com.examguard.proctor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import com.examguard.common.repo.ExamSessionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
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
class ProctorM5ExportAndThrottleTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ExamSessionRepository sessionRepository;

    @Autowired
    private ProctorTestFixtures fixtures;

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
        admin = fixtures.requireUser("admin");
        proctor1 = fixtures.requireUser("proctor1");
        proctor2 = fixtures.requireUser("proctor2");
        candidate1 = fixtures.requireUser("candidate1");

        exam = fixtures.createExam("Proctor M5 Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());
        fixtures.assign(exam.getId(), proctor1.getId(), AssignmentRole.PROCTOR);
        fixtures.assign(exam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE);

        Instant t0 = Instant.parse("2026-06-05T10:00:00Z");
        Instant t1 = Instant.parse("2026-06-05T10:01:00Z");
        session = fixtures.createSession(
            exam.getId(), candidate1.getId(), SessionStatus.ACTIVE,
            t0, t0, null, t1, 20, 3, 1
        );
        flag = fixtures.createFlag(
            session.getId(), exam.getId(), "R1_OVERLAY", Severity.HIGH, 60,
            FlagStatus.CONFIRMED, "Fixed overlay observed",
            "Full-viewport fixed element appeared above exam content",
            t1, t1.plusSeconds(10), 2
        );

        fixtures.createReview(flag.getId(), proctor1.getId(), FlagStatus.IN_REVIEW, "Initial note", t1.plusSeconds(20));
        fixtures.createReview(
            flag.getId(), proctor1.getId(), FlagStatus.CONFIRMED,
            "Confirmed, \"quoted\" and comma, note", t1.plusSeconds(30)
        );
    }

    @AfterEach
    void tearDown() {
        fixtures.cleanupExams(createdExamIds);
        createdExamIds.clear();
    }

    @Test
    void wsInfoReturnsContractShapeAndEnforcesAuthz() throws Exception {
        MockHttpSession proctorSession = loginAs("proctor1", "proctor123");
        MockHttpSession candidateSession = loginAs("candidate1", "cand123");

        mockMvc.perform(get("/api/proctor/ws-info"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/proctor/ws-info").session(candidateSession))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/proctor/ws-info").session(proctorSession))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.endpoint").value("/ws"))
            .andExpect(jsonPath("$.sockjsEndpoint").value("/ws-sockjs"))
            .andExpect(jsonPath("$.topics", contains("/topic/exams/{id}/flags", "/topic/exams/{id}/sessions")));
    }

    @Test
    void csvExportIncludesLatestReviewNoteEscapedAndEnforcesAuthz() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");
        MockHttpSession proctor2Session = loginAs("proctor2", "proctor123");
        MockHttpSession candidateSession = loginAs("candidate1", "cand123");

        mockMvc.perform(get("/api/exams/{examId}/export/flags.csv", exam.getId()).session(candidateSession))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/exams/{examId}/export/flags.csv", exam.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(get("/api/exams/{examId}/export/flags.csv", UUID.randomUUID()).session(proctor2Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        MvcResult result = mockMvc.perform(get("/api/exams/{examId}/export/flags.csv", exam.getId()).session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/csv"))
            .andReturn();

        String csv = result.getResponse().getContentAsString();
        String[] lines = csv.split("\n");
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).isEqualTo("flagId,candidate,severity,score,ruleId,status,firstSignalAt,lastSignalAt,reviewNote");
        assertThat(lines[1]).isEqualTo(
            flag.getId()
                + ",candidate1,HIGH,60,R1_OVERLAY,CONFIRMED,2026-06-05T10:01:00Z,2026-06-05T10:01:10Z,"
                + "\"Confirmed, \"\"quoted\"\" and comma, note\""
        );
    }

    @Test
    void sessionBroadcastsAreThrottledToOnePerSecondAndCoalesceLatestState() throws Exception {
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
            new StompSessionHandlerAdapter() { }
        ).get(3, TimeUnit.SECONDS);

        stompSession.subscribe("/topic/exams/" + exam.getId() + "/sessions", new StompFrameHandler() {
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

            // First event goes out immediately with riskScore=20
            fixtures.publishSessionChanged(session.getId(), exam.getId());
            WsEventEnvelope first = received.poll(2, TimeUnit.SECONDS);
            assertThat(first).isNotNull();
            assertThat(first.type()).isEqualTo(WsEventType.SESSION_UPDATED);
            assertThat(first.session()).isNotNull();
            assertThat(first.session().riskScore()).isEqualTo(20);

            // Burst 4 updates rapidly; final state has riskScore=85
            for (int risk : List.of(40, 55, 70, 85)) {
                session.setRiskScore(risk);
                sessionRepository.save(session);
                fixtures.publishSessionChanged(session.getId(), exam.getId());
            }

            // Should coalesce and NOT send immediately inside throttle window
            assertThat(received.poll(500, TimeUnit.MILLISECONDS)).isNull();

            // Coalesced latest update (riskScore=85) arrives after throttle window (~1 s)
            WsEventEnvelope coalesced = received.poll(2, TimeUnit.SECONDS);
            assertThat(coalesced).isNotNull();
            assertThat(coalesced.type()).isEqualTo(WsEventType.SESSION_UPDATED);
            assertThat(coalesced.session()).isNotNull();
            assertThat(coalesced.session().riskScore()).isEqualTo(85);

            // No extra trailing duplicate messages
            assertThat(received.poll(300, TimeUnit.MILLISECONDS)).isNull();
        } finally {
            stompSession.disconnect();
            client.stop();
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
            String.class
        );
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> cookies = res.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(cookies).isNotNull().isNotEmpty();
        return cookies.get(0).split(";", 2)[0];
    }
}
