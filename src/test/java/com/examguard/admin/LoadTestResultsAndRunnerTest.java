package com.examguard.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.admin.service.LoadTestServiceImpl;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class LoadTestResultsAndRunnerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private ExamAssignmentRepository assignmentRepository;

    @Autowired
    private ExamSessionRepository sessionRepository;

    @Autowired
    private SignalRepository signalRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void resultsServiceReadsReportsSortedAndGuardsAgainstTraversal(@TempDir Path tempDir) throws Exception {
        String older = """
            {
              "id": "20261203-100000",
              "startedAt": "2026-12-03T10:00:00Z",
              "config": {"sessions": 50, "batchIntervalMs": 2000, "durationSec": 10, "signalsPerBatchAvg": 8},
              "summary": {"requests": 200, "errors": 0, "errorRatePct": 0.0, "signalsIngested": 1600},
              "verdict": "PASS",
              "thresholds": {"p95Ms": 300, "errorRatePct": 1, "wsLagP95Ms": 2000}
            }
            """;
        String newer = """
            {
              "id": "20261203-110000",
              "startedAt": "2026-12-03T11:00:00Z",
              "config": {"sessions": 500, "batchIntervalMs": 2000, "durationSec": 120, "signalsPerBatchAvg": 8},
              "summary": {"requests": 30000, "errors": 0, "errorRatePct": 0.0, "signalsIngested": 240000},
              "verdict": "PASS",
              "thresholds": {"p95Ms": 300, "errorRatePct": 1, "wsLagP95Ms": 2000}
            }
            """;

        Files.writeString(tempDir.resolve("20261203-100000.json"), older);
        Files.writeString(tempDir.resolve("20261203-110000.json"), newer);
        Files.writeString(tempDir.resolve("20261203-110000.md"), "# summary");

        LoadTestServiceImpl service = new LoadTestServiceImpl(
            examRepository, userRepository, assignmentRepository, sessionRepository,
            signalRepository, flagRepository, reviewRepository, passwordEncoder,
            null, objectMapper, tempDir.toString()
        );

        var summaries = service.listResults();
        assertThat(summaries).hasSize(2);
        assertThat(summaries.get(0).get("id")).isEqualTo("20261203-110000");
        assertThat(summaries.get(1).get("id")).isEqualTo("20261203-100000");
        assertThat(summaries.get(0)).containsOnlyKeys("id", "startedAt", "config", "summary");

        var full = service.getResult("20261203-110000");
        assertThat(full.get("verdict")).isEqualTo("PASS");
        assertThat(full).containsKey("thresholds");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.getResult("../secret"))
            .isInstanceOf(com.examguard.common.error.ApiException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.getResult("nonexistent"))
            .isInstanceOf(com.examguard.common.error.NotFoundException.class);
    }

    @Test
    void resultsEndpointsReturn200EmptyOr404ForMissingReport() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        mockMvc.perform(get("/api/admin/loadtest/results").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/api/admin/loadtest/results/does-not-exist").session(admin))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void standaloneRunnerExecutesAgainstContractFakeAndProducesJsonAndMdReports(@TempDir Path tempDir)
        throws Exception {
        UUID examId = UUID.randomUUID();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/api/auth/login", exchange -> {
            exchange.getResponseHeaders().add("Set-Cookie", "JSESSIONID=fake-session; Path=/; HttpOnly");
            sendJson(exchange, 200, "{\"id\":\"" + UUID.randomUUID() + "\",\"username\":\"u\",\"displayName\":\"U\",\"role\":\"ADMIN\"}");
        });
        server.createContext("/api/admin/loadtest/seed", exchange ->
            sendJson(exchange, 201, "{\"examId\":\"" + examId + "\",\"candidateUsernamePrefix\":\"load_c\",\"password\":\"load-pass-1\",\"proctorUsernames\":[]}"));
        server.createContext("/api/admin/loadtest/", exchange -> sendJson(exchange, 204, ""));
        server.createContext("/api/exams/", exchange ->
            sendJson(exchange, 201, "{\"sessionId\":\"" + UUID.randomUUID() + "\",\"status\":\"CREATED\",\"noticeVersion\":1,\"noticeText\":\"n\",\"requiresAck\":true}"));
        server.createContext("/api/sessions/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if (path.endsWith("/ack-notice") || path.endsWith("/end")) {
                sendJson(exchange, 200, "{\"id\":\"" + UUID.randomUUID() + "\",\"status\":\"ACTIVE\"}");
            } else if (path.endsWith("/signals")) {
                sendJson(exchange, 202, "{\"accepted\":8,\"duplicate\":false,\"nextExpectedSeq\":9}");
            } else {
                sendJson(exchange, 404, "{}");
            }
        });

        server.start();
        try {
            int port = server.getAddress().getPort();
            String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            ProcessBuilder pb = new ProcessBuilder(
                javaBin,
                "loadtest/LoadTestRunner.java",
                "--base-url=http://127.0.0.1:" + port,
                "--sessions=5",
                "--proctors=0",
                "--duration-sec=2",
                "--batch-interval-ms=400",
                "--signals-per-batch=8",
                "--results-dir=" + tempDir
            );
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int exit = p.waitFor();
            assertThat(exit).as("Runner output: %s", output).isEqualTo(0);

            var jsonFiles = Files.list(tempDir).filter(f -> f.toString().endsWith(".json")).toList();
            var mdFiles = Files.list(tempDir).filter(f -> f.toString().endsWith(".md")).toList();
            assertThat(jsonFiles).hasSize(1);
            assertThat(mdFiles).hasSize(1);

            JsonNode report = objectMapper.readTree(jsonFiles.get(0).toFile());
            assertThat(report.get("verdict").asText()).isEqualTo("PASS");
            assertThat(report.get("summary").get("errors").asLong()).isZero();
            assertThat(report.get("summary").get("signalsIngested").asLong()).isGreaterThan(0);
            assertThat(report.get("summary").get("ingestLatencyMs").get("p95").asDouble()).isLessThan(300.0);
        } finally {
            server.stop(0);
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
        exchange.close();
    }

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
