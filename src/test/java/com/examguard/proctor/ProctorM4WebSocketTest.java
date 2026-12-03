package com.examguard.proctor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProctorM4WebSocketTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProctorTestFixtures fixtures;

    private final List<UUID> createdExamIds = new ArrayList<>();

    private AppUser admin;
    private AppUser proctor1;
    private AppUser candidate1;
    private Exam exam;
    private ExamSession session;
    private Flag flag;

    @BeforeEach
    void setUp() {
        admin = fixtures.requireUser("admin");
        proctor1 = fixtures.requireUser("proctor1");
        candidate1 = fixtures.requireUser("candidate1");

        exam = fixtures.createExam("Proctor M4 WS Exam", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(exam.getId());
        fixtures.assign(exam.getId(), proctor1.getId(), AssignmentRole.PROCTOR);
        fixtures.assign(exam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE);

        Instant now = Instant.parse("2026-06-04T10:00:00Z");
        session = fixtures.createSession(
            exam.getId(), candidate1.getId(), SessionStatus.ACTIVE,
            now, now, null, now, 60, 1, 1
        );
        flag = fixtures.createFlag(
            session.getId(), exam.getId(), "R1_OVERLAY", Severity.HIGH, 60,
            FlagStatus.OPEN, "Fixed overlay observed",
            "Full-viewport fixed element appeared above exam content",
            now, now, 1
        );
    }

    @AfterEach
    void tearDown() {
        fixtures.cleanupExams(createdExamIds);
        createdExamIds.clear();
    }

    @Test
    void assignedProctorAndAdminReceiveFlagEventsWithinTwoSeconds() throws Exception {
        String proctorCookie = loginCookie("proctor1", "proctor123");
        String adminCookie = loginCookie("admin", "admin123");

        WebSocketStompClient proctorClient = createStompClient();
        WebSocketStompClient adminClient = createStompClient();

        BlockingQueue<WsEventEnvelope> proctorEvents = new LinkedBlockingQueue<>();
        BlockingQueue<WsEventEnvelope> adminEvents = new LinkedBlockingQueue<>();

        StompSession proctorStomp = connectAndSubscribe(
            proctorClient, proctorCookie, "/topic/exams/" + exam.getId() + "/flags", proctorEvents, new CompletableFuture<>()
        );
        StompSession adminStomp = connectAndSubscribe(
            adminClient, adminCookie, "/topic/exams/" + exam.getId() + "/flags", adminEvents, new CompletableFuture<>()
        );

        try {
            // Give broker a moment to register subscription
            Thread.sleep(150);

            // 1) Candidate-side FlagRaisedEvent -> FLAG_CREATED reaches assigned proctor & admin < 2 s
            fixtures.publishFlagRaised(flag.getId(), exam.getId(), true);

            WsEventEnvelope proctorCreated = proctorEvents.poll(2, TimeUnit.SECONDS);
            WsEventEnvelope adminCreated = adminEvents.poll(2, TimeUnit.SECONDS);

            assertThat(proctorCreated).isNotNull();
            assertThat(proctorCreated.type()).isEqualTo(WsEventType.FLAG_CREATED);
            assertThat(proctorCreated.examId()).isEqualTo(exam.getId());
            assertThat(proctorCreated.flag()).isNotNull();
            assertThat(proctorCreated.flag().id()).isEqualTo(flag.getId());
            assertThat(proctorCreated.flag().advisory()).isTrue();
            assertThat(proctorCreated.session()).isNull();

            assertThat(adminCreated).isNotNull();
            assertThat(adminCreated.type()).isEqualTo(WsEventType.FLAG_CREATED);

            // 2) Review PATCH -> FlagReviewedEvent -> FLAG_REVIEWED reaches proctor < 2 s
            HttpClient http = HttpClient.newHttpClient();
            HttpRequest patchReq = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/flags/" + flag.getId() + "/review"))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.COOKIE, proctorCookie)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(
                    "{\"status\":\"CONFIRMED\",\"note\":\"Verified via WS test\"}"))
                .build();
            HttpResponse<String> patchRes = http.send(patchReq, HttpResponse.BodyHandlers.ofString());
            assertThat(patchRes.statusCode()).isEqualTo(200);

            WsEventEnvelope reviewed = proctorEvents.poll(2, TimeUnit.SECONDS);
            assertThat(reviewed).isNotNull();
            assertThat(reviewed.type()).isEqualTo(WsEventType.FLAG_REVIEWED);
            assertThat(reviewed.flag()).isNotNull();
            assertThat(reviewed.flag().status()).isEqualTo(FlagStatus.CONFIRMED);
        } finally {
            proctorStomp.disconnect();
            adminStomp.disconnect();
            proctorClient.stop();
            adminClient.stop();
        }
    }

    @Test
    void unassignedProctorCandidateAndClientSendAreRejectedWithErrorFrame() throws Exception {
        // Unauthenticated WS handshake fails
        WebSocketStompClient unauthClient = createStompClient();
        assertThatThrownBy(() -> unauthClient.connectAsync(
            "ws://localhost:" + port + "/ws",
            new StompSessionHandlerAdapter() { }
        ).get(2, TimeUnit.SECONDS)).isInstanceOf(Exception.class);
        unauthClient.stop();

        // Unassigned proctor2 subscription rejected with ERROR frame
        String proctor2Cookie = loginCookie("proctor2", "proctor123");
        WebSocketStompClient proctor2Client = createStompClient();
        CompletableFuture<Throwable> proctor2Error = new CompletableFuture<>();
        BlockingQueue<WsEventEnvelope> proctor2Events = new LinkedBlockingQueue<>();
        StompSession proctor2Stomp = connectAndSubscribe(
            proctor2Client, proctor2Cookie, "/topic/exams/" + exam.getId() + "/flags", proctor2Events, proctor2Error
        );
        try {
            Throwable err = proctor2Error.get(2, TimeUnit.SECONDS);
            assertThat(err).isNotNull();
            fixtures.publishFlagRaised(flag.getId(), exam.getId(), true);
            assertThat(proctor2Events.poll(300, TimeUnit.MILLISECONDS)).isNull();
        } finally {
            if (proctor2Stomp.isConnected()) {
                proctor2Stomp.disconnect();
            }
            proctor2Client.stop();
        }

        // Candidate subscription rejected with ERROR frame
        String candidateCookie = loginCookie("candidate1", "cand123");
        WebSocketStompClient candidateClient = createStompClient();
        CompletableFuture<Throwable> candidateError = new CompletableFuture<>();
        BlockingQueue<WsEventEnvelope> candidateEvents = new LinkedBlockingQueue<>();
        StompSession candidateStomp = connectAndSubscribe(
            candidateClient, candidateCookie, "/topic/exams/" + exam.getId() + "/flags", candidateEvents, candidateError
        );
        try {
            Throwable err = candidateError.get(2, TimeUnit.SECONDS);
            assertThat(err).isNotNull();
            fixtures.publishFlagRaised(flag.getId(), exam.getId(), true);
            assertThat(candidateEvents.poll(300, TimeUnit.MILLISECONDS)).isNull();
        } finally {
            if (candidateStomp.isConnected()) {
                candidateStomp.disconnect();
            }
            candidateClient.stop();
        }

        // Direct client SEND to /topic/** rejected with ERROR frame even for assigned proctor
        String proctor1Cookie = loginCookie("proctor1", "proctor123");
        WebSocketStompClient sendClient = createStompClient();
        CompletableFuture<Throwable> sendError = new CompletableFuture<>();
        StompSession sendSession = sendClient.connectAsync(
            "ws://localhost:" + port + "/ws",
            cookieHeaders(proctor1Cookie),
            new StompSessionHandlerAdapter() {
                @Override
                public void handleTransportError(StompSession s, Throwable exception) {
                    sendError.complete(exception);
                }

                @Override
                public void handleException(StompSession s, StompCommand c, StompHeaders h, byte[] p, Throwable ex) {
                    sendError.complete(ex);
                }
            }
        ).get(2, TimeUnit.SECONDS);
        try {
            sendSession.send("/topic/exams/" + exam.getId() + "/flags", Map.of("bogus", true));
            Throwable err = sendError.get(2, TimeUnit.SECONDS);
            assertThat(err).isNotNull();
        } finally {
            if (sendSession.isConnected()) {
                sendSession.disconnect();
            }
            sendClient.stop();
        }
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

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        client.setMessageConverter(converter);
        return client;
    }

    private StompSession connectAndSubscribe(
        WebSocketStompClient client,
        String cookie,
        String topic,
        BlockingQueue<WsEventEnvelope> received,
        CompletableFuture<Throwable> errorFuture
    ) throws Exception {
        StompSession stompSession = client.connectAsync(
            "ws://localhost:" + port + "/ws",
            cookieHeaders(cookie),
            new StompSessionHandlerAdapter() {
                @Override
                public void handleTransportError(StompSession session, Throwable exception) {
                    errorFuture.complete(exception);
                }

                @Override
                public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                    errorFuture.complete(exception);
                }
            }
        ).get(3, TimeUnit.SECONDS);

        stompSession.subscribe(topic, new StompFrameHandler() {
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
        return stompSession;
    }

    private static WebSocketHttpHeaders cookieHeaders(String cookie) {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie);
        return headers;
    }
}
