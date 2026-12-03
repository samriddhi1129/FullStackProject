import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Standalone Java 21 load-test runner for the Browser Overlay Detection Dashboard.
 *
 * <p>Uses {@link HttpClient} + virtual threads + RFC-6455 {@link WebSocket} STOMP subscribers
 * with zero external dependencies.
 */
public final class LoadTestRunner {

    private static final DateTimeFormatter ID_FMT =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private static final Pattern JSON_UUID = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*\"([0-9a-fA-F-]{36})\"");
    private static final Pattern JSON_INT = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*(\\d+)");
    private static final Pattern JSON_STRING = Pattern.compile("\"([a-zA-Z0-9_]+)\"\\s*:\\s*\"([^\"]*)\"");

    public record Config(
        String baseUrl,
        String adminUser,
        String adminPass,
        int sessions,
        int proctors,
        int durationSec,
        int batchIntervalMs,
        int signalsPerBatch,
        String resultsDir,
        String dbKind,
        boolean cleanupAfterRun
    ) {
        public static Config fromArgs(String[] args) {
            String baseUrl = "http://localhost:8080";
            String adminUser = "admin";
            String adminPass = "admin123";
            int sessions = 500;
            int proctors = 3;
            int durationSec = 120;
            int batchIntervalMs = 2000;
            int signalsPerBatch = 8;
            String resultsDir = "loadtest/results";
            String dbKind = "h2";
            boolean cleanup = true;

            for (String arg : args) {
                if (arg.startsWith("--base-url=")) {
                    baseUrl = stripTrailingSlash(arg.substring("--base-url=".length()));
                } else if (arg.startsWith("--admin-user=")) {
                    adminUser = arg.substring("--admin-user=".length());
                } else if (arg.startsWith("--admin-pass=")) {
                    adminPass = arg.substring("--admin-pass=".length());
                } else if (arg.startsWith("--sessions=")) {
                    sessions = Integer.parseInt(arg.substring("--sessions=".length()));
                } else if (arg.startsWith("--proctors=")) {
                    proctors = Integer.parseInt(arg.substring("--proctors=".length()));
                } else if (arg.startsWith("--duration-sec=")) {
                    durationSec = Integer.parseInt(arg.substring("--duration-sec=".length()));
                } else if (arg.startsWith("--batch-interval-ms=")) {
                    batchIntervalMs = Integer.parseInt(arg.substring("--batch-interval-ms=".length()));
                } else if (arg.startsWith("--signals-per-batch=")) {
                    signalsPerBatch = Integer.parseInt(arg.substring("--signals-per-batch=".length()));
                } else if (arg.startsWith("--results-dir=")) {
                    resultsDir = arg.substring("--results-dir=".length());
                } else if (arg.startsWith("--db=")) {
                    dbKind = arg.substring("--db=".length());
                } else if (arg.startsWith("--cleanup=")) {
                    cleanup = Boolean.parseBoolean(arg.substring("--cleanup=".length()));
                }
            }
            return new Config(
                baseUrl, adminUser, adminPass, sessions, proctors,
                durationSec, batchIntervalMs, signalsPerBatch, resultsDir, dbKind, cleanup);
        }

        private static String stripTrailingSlash(String s) {
            return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
        }
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.fromArgs(args);
        Path reportPath = new LoadTestRunner(config).run();
        System.out.println("Load test report written to: " + reportPath);
    }

    private final Config config;
    private final HttpClient http;
    private final ConcurrentLinkedQueue<Double> ingestLatenciesMs = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Double> wsLagsMs = new ConcurrentLinkedQueue<>();
    private final Set<String> observedFlagIds = ConcurrentHashMap.newKeySet();
    private final Map<String, AtomicInteger> errorReasons = new ConcurrentHashMap<>();
    private final AtomicLong totalRequests = new AtomicLong();
    private final AtomicLong totalErrors = new AtomicLong();
    private final AtomicLong signalsIngested = new AtomicLong();

    public LoadTestRunner(Config config) {
        this.config = config;
        this.http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .executor(Executors.newVirtualThreadPerTaskExecutor())
            .build();
    }

    public Path run() throws Exception {
        Instant startedAt = Instant.now();
        String runId = ID_FMT.format(startedAt);

        String adminCookie = login(config.adminUser(), config.adminPass());
        SeedResult seed = seedExam(adminCookie);

        List<StompSubscriber> subscribers = connectProctors(seed);

        long runStartNanos = System.nanoTime();
        long runEndMillis = System.currentTimeMillis() + (config.durationSec() * 1000L);

        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<Void>> futures = new ArrayList<>(config.sessions());
            for (int i = 1; i <= config.sessions(); i++) {
                final int index = i;
                final String username = String.format("%s%04d", seed.candidatePrefix(), index);
                futures.add(CompletableFuture.runAsync(
                    () -> runCandidate(username, seed.password(), seed.examId(), index, runEndMillis),
                    pool));
            }
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        }

        long elapsedNanos = System.nanoTime() - runStartNanos;
        double elapsedSec = Math.max(0.001, elapsedNanos / 1_000_000_000.0);

        // Allow trailing async scoring / STOMP frames up to 2 seconds
        Thread.sleep(2000);
        for (StompSubscriber sub : subscribers) {
            sub.closeQuietly();
        }

        if (config.cleanupAfterRun() && adminCookie != null) {
            cleanupExam(adminCookie, seed.examId());
        }

        return writeReports(runId, startedAt, elapsedSec);
    }

    private SeedResult seedExam(String adminCookie) throws Exception {
        String body = String.format(
            Locale.ROOT,
            "{\"sessions\":%d,\"proctors\":%d,\"examTitle\":\"Load Test %s\"}",
            config.sessions(), config.proctors(), ID_FMT.format(Instant.now()));
        HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/admin/loadtest/seed"))
            .header("Content-Type", "application/json")
            .header("Cookie", adminCookie)
            .timeout(Duration.ofSeconds(30))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() < 200 || res.statusCode() >= 300) {
            throw new IllegalStateException("Seed failed with HTTP " + res.statusCode() + ": " + res.body());
        }
        String respBody = res.body();
        String examId = extractField(respBody, "examId");
        String prefix = extractStringField(respBody, "candidateUsernamePrefix", "load_c");
        String password = extractStringField(respBody, "password", "load-pass-1");
        List<String> proctors = extractStringArray(respBody, "proctorUsernames");
        return new SeedResult(examId, prefix, password, proctors);
    }

    private void cleanupExam(String adminCookie, String examId) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/admin/loadtest/" + examId))
                .header("Cookie", adminCookie)
                .timeout(Duration.ofSeconds(30))
                .DELETE()
                .build();
            http.send(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ex) {
            recordError("cleanup:exception");
        }
    }

    private List<StompSubscriber> connectProctors(SeedResult seed) {
        List<StompSubscriber> subs = new ArrayList<>();
        String wsUrl = toWsUrl(config.baseUrl()) + "/ws";
        for (String proctorUsername : seed.proctorUsernames()) {
            try {
                String cookie = login(proctorUsername, seed.password());
                StompSubscriber sub = new StompSubscriber(
                    http, URI.create(wsUrl), cookie, seed.examId(), wsLagsMs, observedFlagIds);
                sub.connectAndSubscribe();
                subs.add(sub);
            } catch (Exception ex) {
                recordError("stomp-connect:" + ex.getClass().getSimpleName());
            }
        }
        return subs;
    }

    private void runCandidate(
        String username,
        String password,
        String examId,
        int candidateIndex,
        long runEndMillis
    ) {
        try {
            // Stagger startup gently across one batch interval to avoid an artificial thundering herd
            long staggerMs = (long) ((candidateIndex % Math.max(1, config.batchIntervalMs())) * 0.5);
            if (staggerMs > 0) {
                Thread.sleep(staggerMs);
            }

            String cookie = login(username, password);
            SessionInfo session = startSession(cookie, examId);
            if (session == null) {
                return;
            }
            if (!ackNotice(cookie, session.sessionId(), session.noticeVersion())) {
                return;
            }

            int seq = 1;
            int batchNo = 0;
            while (System.currentTimeMillis() < runEndMillis) {
                long iterStart = System.nanoTime();
                int mixBucket = (candidateIndex + batchNo) % 100;
                List<String> signalJsons = buildSignalBatch(seq, mixBucket);
                seq += signalJsons.size();
                batchNo++;

                sendSignalBatch(cookie, session.sessionId(), signalJsons);

                long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - iterStart);
                long sleepMs = config.batchIntervalMs() - elapsedMs;
                if (sleepMs > 0) {
                    long remaining = runEndMillis - System.currentTimeMillis();
                    if (remaining <= 0) {
                        break;
                    }
                    Thread.sleep(Math.min(sleepMs, remaining));
                }
            }

            endSession(cookie, session.sessionId());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            recordError("candidate:" + ex.getClass().getSimpleName());
        }
    }

    private String login(String username, String password) throws IOException, InterruptedException {
        String body = "{\"username\":\"" + escapeJson(username) + "\",\"password\":\"" + escapeJson(password) + "\"}";
        HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/auth/login"))
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        totalRequests.incrementAndGet();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            totalErrors.incrementAndGet();
            recordError("login:" + res.statusCode());
            throw new IllegalStateException("Login failed (" + res.statusCode() + ") for " + username);
        }
        return extractSessionCookie(res)
            .orElseThrow(() -> new IllegalStateException("Missing JSESSIONID cookie for " + username));
    }

    private SessionInfo startSession(String cookie, String examId) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/exams/" + examId + "/sessions"))
            .header("Content-Type", "application/json")
            .header("Cookie", cookie)
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
        totalRequests.incrementAndGet();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() < 200 || res.statusCode() >= 300) {
            totalErrors.incrementAndGet();
            recordError("startSession:" + res.statusCode());
            return null;
        }
        String sessionId = extractField(res.body(), "sessionId");
        int noticeVersion = extractIntField(res.body(), "noticeVersion", 1);
        return new SessionInfo(sessionId, noticeVersion);
    }

    private boolean ackNotice(String cookie, String sessionId, int noticeVersion)
        throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/sessions/" + sessionId + "/ack-notice"))
            .header("Content-Type", "application/json")
            .header("Cookie", cookie)
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString("{\"noticeVersion\":" + noticeVersion + "}"))
            .build();
        totalRequests.incrementAndGet();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() < 200 || res.statusCode() >= 300) {
            totalErrors.incrementAndGet();
            recordError("ackNotice:" + res.statusCode());
            return false;
        }
        return true;
    }

    private void sendSignalBatch(String cookie, String sessionId, List<String> signalJsons)
        throws IOException, InterruptedException {
        String batchId = UUID.randomUUID().toString();
        String nowIso = Instant.now().toString();
        String body = "{\"batchId\":\"" + batchId + "\",\"clientSentAt\":\"" + nowIso
            + "\",\"signals\":[" + String.join(",", signalJsons) + "]}";

        HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/sessions/" + sessionId + "/signals"))
            .header("Content-Type", "application/json")
            .header("Cookie", cookie)
            .timeout(Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        long startNanos = System.nanoTime();
        totalRequests.incrementAndGet();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        double latencyMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        ingestLatenciesMs.add(latencyMs);

        if (res.statusCode() >= 200 && res.statusCode() < 300) {
            signalsIngested.addAndGet(signalJsons.size());
        } else {
            totalErrors.incrementAndGet();
            recordError("signals:" + res.statusCode());
        }
    }

    private void endSession(String cookie, String sessionId) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/sessions/" + sessionId + "/end"))
                .header("Content-Type", "application/json")
                .header("Cookie", cookie)
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
            totalRequests.incrementAndGet();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                totalErrors.incrementAndGet();
                recordError("endSession:" + res.statusCode());
            }
        } catch (Exception ex) {
            totalErrors.incrementAndGet();
            recordError("endSession:" + ex.getClass().getSimpleName());
        }
    }

    private List<String> buildSignalBatch(int startSeq, int mixBucket) {
        int count = Math.max(1, config.signalsPerBatch());
        List<String> list = new ArrayList<>(count);
        String nowIso = Instant.now().toString();

        for (int i = 0; i < count; i++) {
            int seq = startSeq + i;
            if (i == 0 && mixBucket >= 92 && mixBucket < 98) {
                // ~6% synthetic overlay (R1_OVERLAY)
                list.add("""
                    {"type":"DOM_ELEMENT_ADDED","clientTime":"%s","seq":%d,"payload":{"tag":"div","selector":"body > div#lt-overlay","position":"fixed","zIndex":2147483647,"opacity":0.95,"pointerEvents":"auto","coveragePct":78.5,"textLen":42,"allowlisted":false}}"""
                    .formatted(nowIso, seq));
            } else if (i == 0 && mixBucket >= 98) {
                // ~2% tamper / iframe (R3_TAMPER or R2_IFRAME)
                if (seq % 2 == 0) {
                    list.add("""
                        {"type":"DOM_ATTR_CHANGED","clientTime":"%s","seq":%d,"payload":{"selector":"#exam-root","attribute":"style","oldValue":"","newValue":"display:none","protectedTarget":true}}"""
                        .formatted(nowIso, seq));
                } else {
                    list.add("""
                        {"type":"IFRAME_ADDED","clientTime":"%s","seq":%d,"payload":{"src":"about:blank","selector":"body > iframe","crossOrigin":true,"coveragePct":80.0}}"""
                        .formatted(nowIso, seq));
                }
            } else if (i % 3 == 0) {
                // Allowlisted toast (benign)
                list.add("""
                    {"type":"DOM_ELEMENT_ADDED","clientTime":"%s","seq":%d,"payload":{"tag":"div","selector":"#exam-toast","position":"fixed","zIndex":1500,"coveragePct":8.0,"attrs":{"data-exam-ui":"toast"},"allowlisted":true}}"""
                    .formatted(nowIso, seq));
            } else if (i % 3 == 1) {
                list.add("""
                    {"type":"VISIBILITY_HIDDEN","clientTime":"%s","seq":%d,"payload":{"visibilityState":"hidden"}}"""
                    .formatted(nowIso, seq));
            } else {
                list.add("""
                    {"type":"VISIBILITY_VISIBLE","clientTime":"%s","seq":%d,"payload":{"visibilityState":"visible","hiddenForMs":800}}"""
                    .formatted(nowIso, seq));
            }
        }
        return list;
    }

    private Path writeReports(String runId, Instant startedAt, double elapsedSec) throws IOException {
        Path dir = Path.of(config.resultsDir());
        Files.createDirectories(dir);

        List<Double> latencies = new ArrayList<>(ingestLatenciesMs);
        Collections.sort(latencies);
        List<Double> lags = new ArrayList<>(wsLagsMs);
        Collections.sort(lags);

        long requests = totalRequests.get();
        long errors = totalErrors.get();
        double errorRatePct = requests == 0 ? 0.0 : (errors * 100.0) / requests;
        double throughput = requests / elapsedSec;

        double p50 = percentile(latencies, 50);
        double p95 = percentile(latencies, 95);
        double p99 = percentile(latencies, 99);
        double max = latencies.isEmpty() ? 0.0 : latencies.get(latencies.size() - 1);

        double wsP50 = percentile(lags, 50);
        double wsP95 = percentile(lags, 95);
        double wsP99 = percentile(lags, 99);

        final double p95Threshold = 300.0;
        final double errorThreshold = 1.0;
        final double wsLagThreshold = 2000.0;

        boolean pass = errorRatePct <= errorThreshold
            && (latencies.isEmpty() || p95 <= p95Threshold)
            && (lags.isEmpty() || wsP95 <= wsLagThreshold)
            && signalsIngested.get() > 0;
        String verdict = pass ? "PASS" : "FAIL";

        String jvmInfo = System.getProperty("java.vm.name", "Java") + " " + Runtime.version();

        String json = String.format(
            Locale.ROOT,
            """
            {
              "id": "%s",
              "startedAt": "%s",
              "config": {
                "sessions": %d,
                "batchIntervalMs": %d,
                "durationSec": %d,
                "signalsPerBatchAvg": %d
              },
              "summary": {
                "requests": %d,
                "errors": %d,
                "errorRatePct": %.2f,
                "ingestLatencyMs": {
                  "p50": %.2f,
                  "p95": %.2f,
                  "p99": %.2f,
                  "max": %.2f
                },
                "signalsIngested": %d,
                "flagsRaised": %d,
                "wsLagMs": {
                  "p50": %.2f,
                  "p95": %.2f,
                  "p99": %.2f
                },
                "throughputReqPerSec": %.2f,
                "app": {
                  "jvm": "%s",
                  "db": "%s"
                }
              },
              "verdict": "%s",
              "thresholds": {
                "p95Ms": 300,
                "errorRatePct": 1,
                "wsLagP95Ms": 2000
              }
            }
            """,
            escapeJson(runId),
            startedAt.toString(),
            config.sessions(),
            config.batchIntervalMs(),
            config.durationSec(),
            config.signalsPerBatch(),
            requests,
            errors,
            errorRatePct,
            p50,
            p95,
            p99,
            max,
            signalsIngested.get(),
            observedFlagIds.size(),
            wsP50,
            wsP95,
            wsP99,
            throughput,
            escapeJson(jvmInfo),
            escapeJson(config.dbKind()),
            verdict
        );

        Path jsonPath = dir.resolve(runId + ".json");
        Files.writeString(jsonPath, json, StandardCharsets.UTF_8);

        StringBuilder md = new StringBuilder();
        md.append("# Load Test Report — ").append(runId).append("\n\n");
        md.append("- **Verdict:** **").append(verdict).append("**\n");
        md.append("- **Started At:** ").append(startedAt).append("\n");
        md.append("- **Target:** `").append(config.baseUrl()).append("` (`db=").append(config.dbKind()).append("`)\n");
        md.append("- **Config:** sessions=").append(config.sessions())
            .append(", proctors=").append(config.proctors())
            .append(", durationSec=").append(config.durationSec())
            .append(", batchIntervalMs=").append(config.batchIntervalMs())
            .append(", signalsPerBatch=").append(config.signalsPerBatch()).append("\n\n");
        md.append("## Summary\n\n");
        md.append("| Metric | Value | Threshold |\n|---|---|---|\n");
        md.append(String.format(Locale.ROOT, "| Requests | %d | - |\n", requests));
        md.append(String.format(Locale.ROOT, "| Errors | %d (%.2f%%) | <= 1%% |\n", errors, errorRatePct));
        md.append(String.format(Locale.ROOT, "| Throughput | %.2f req/s | - |\n", throughput));
        md.append(String.format(Locale.ROOT, "| Ingest p50 / p95 / p99 / max (ms) | %.2f / %.2f / %.2f / %.2f | p95 <= 300 ms |\n",
            p50, p95, p99, max));
        md.append(String.format(Locale.ROOT, "| Signals Ingested | %d | > 0 |\n", signalsIngested.get()));
        md.append(String.format(Locale.ROOT, "| Flags Observed on WS | %d | - |\n", observedFlagIds.size()));
        md.append(String.format(Locale.ROOT, "| WS Lag p50 / p95 / p99 (ms) | %.2f / %.2f / %.2f | p95 <= 2000 ms |\n",
            wsP50, wsP95, wsP99));

        if (!errorReasons.isEmpty()) {
            md.append("\n## Error Breakdown & Bottleneck Notes\n\n");
            errorReasons.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> md.append("- `").append(e.getKey()).append("`: ")
                    .append(e.getValue().get()).append("\n"));
            if (errorReasons.keySet().stream().anyMatch(k -> k.endsWith(":501"))) {
                md.append("\n> **Note:** HTTP 501 responses indicate candidate/proctor role endpoints are still stubbed on the running server build.\n");
            }
        }

        Files.writeString(dir.resolve(runId + ".md"), md.toString(), StandardCharsets.UTF_8);
        return jsonPath;
    }

    private void recordError(String key) {
        errorReasons.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
    }

    static double percentile(List<Double> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0.0;
        }
        int index = (int) Math.ceil((p / 100.0) * sorted.size()) - 1;
        int clamped = Math.max(0, Math.min(index, sorted.size() - 1));
        return sorted.get(clamped);
    }

    private static java.util.Optional<String> extractSessionCookie(HttpResponse<?> res) {
        return res.headers().allValues("Set-Cookie").stream()
            .filter(v -> v.startsWith("JSESSIONID="))
            .map(v -> v.split(";", 2)[0])
            .findFirst();
    }

    private static String toWsUrl(String httpUrl) {
        if (httpUrl.startsWith("https://")) {
            return "wss://" + httpUrl.substring("https://".length());
        }
        if (httpUrl.startsWith("http://")) {
            return "ws://" + httpUrl.substring("http://".length());
        }
        return httpUrl;
    }

    private static String extractField(String json, String field) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        if (m.find()) {
            return m.group(1);
        }
        throw new IllegalStateException("Missing field '" + field + "' in: " + json);
    }

    private static String extractStringField(String json, String field, String fallback) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : fallback;
    }

    private static int extractIntField(String json, String field, int fallback) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*(\\d+)").matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
    }

    private static List<String> extractStringArray(String json, String field) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);
        if (!m.find()) {
            return List.of();
        }
        String inner = m.group(1).trim();
        if (inner.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        Matcher elem = Pattern.compile("\"([^\"]+)\"").matcher(inner);
        while (elem.find()) {
            out.add(elem.group(1));
        }
        return out;
    }

    private static String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record SeedResult(String examId, String candidatePrefix, String password, List<String> proctorUsernames) {
    }

    private record SessionInfo(String sessionId, int noticeVersion) {
    }

    private static final class StompSubscriber implements WebSocket.Listener {

        private final HttpClient http;
        private final URI wsUri;
        private final String cookie;
        private final String examId;
        private final ConcurrentLinkedQueue<Double> wsLagsMs;
        private final Set<String> observedFlagIds;
        private final StringBuilder frameBuffer = new StringBuilder();
        private final CompletableFuture<Void> connectedFuture = new CompletableFuture<>();
        private WebSocket webSocket;

        StompSubscriber(
            HttpClient http,
            URI wsUri,
            String cookie,
            String examId,
            ConcurrentLinkedQueue<Double> wsLagsMs,
            Set<String> observedFlagIds
        ) {
            this.http = http;
            this.wsUri = wsUri;
            this.cookie = cookie;
            this.examId = examId;
            this.wsLagsMs = wsLagsMs;
            this.observedFlagIds = observedFlagIds;
        }

        void connectAndSubscribe() throws Exception {
            this.webSocket = http.newWebSocketBuilder()
                .header("Cookie", cookie)
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(wsUri, this)
                .get(10, TimeUnit.SECONDS);

            String connectFrame = "CONNECT\naccept-version:1.2\nhost:localhost\nheart-beat:0,0\n\n\u0000";
            webSocket.sendText(connectFrame, true).get(5, TimeUnit.SECONDS);
            connectedFuture.get(5, TimeUnit.SECONDS);

            String subFrame = "SUBSCRIBE\nid:sub-" + examId + "\ndestination:/topic/exams/" + examId + "/flags\n\n\u0000";
            webSocket.sendText(subFrame, true).get(5, TimeUnit.SECONDS);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            frameBuffer.append(data);
            if (last) {
                String full = frameBuffer.toString();
                frameBuffer.setLength(0);
                for (String frame : full.split("\u0000")) {
                    if (!frame.isBlank()) {
                        handleFrame(frame);
                    }
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            connectedFuture.completeExceptionally(error);
        }

        private void handleFrame(String frame) {
            if (frame.startsWith("CONNECTED")) {
                connectedFuture.complete(null);
                return;
            }
            if (!frame.startsWith("MESSAGE")) {
                return;
            }
            int bodyIdx = frame.indexOf("\n\n");
            if (bodyIdx < 0) {
                return;
            }
            String body = frame.substring(bodyIdx + 2);
            Instant now = Instant.now();

            // Extract flag id and createdAt (or envelope 'at')
            Matcher idMatcher = Pattern.compile("\"flag\"\\s*:\\s*\\{[^}]*\"id\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
            if (idMatcher.find()) {
                observedFlagIds.add(idMatcher.group(1));
            }
            Matcher createdMatcher = Pattern.compile("\"createdAt\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
            Matcher atMatcher = Pattern.compile("\"at\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
            String ts = createdMatcher.find() ? createdMatcher.group(1)
                : (atMatcher.find() ? atMatcher.group(1) : null);
            if (ts != null) {
                try {
                    Instant created = Instant.parse(ts);
                    double lagMs = Math.max(0.0, (now.toEpochMilli() - created.toEpochMilli()));
                    wsLagsMs.add(lagMs);
                } catch (Exception ignored) {
                }
            }
        }

        void closeQuietly() {
            if (webSocket != null) {
                try {
                    webSocket.sendText("DISCONNECT\n\n\u0000", true).get(1, TimeUnit.SECONDS);
                    webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(1, TimeUnit.SECONDS);
                } catch (Exception ignored) {
                }
            }
        }
    }
}
