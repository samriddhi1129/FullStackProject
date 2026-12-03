package com.examguard.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.admin.repo.AuditLogRepository;
import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Review;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.event.FlagReviewedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AdminOverviewAndAuditTest {

    private static final String VALID_NOTICE =
        "This controlled exam records first-party page-integrity signals as advisory cues.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private ExamSessionRepository sessionRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private ExamAssignmentRepository assignmentRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private Set<UUID> baselineExamIds;
    private Set<UUID> baselineUserIds;
    private Set<UUID> baselineAuditIds;

    @BeforeEach
    void captureBaseline() {
        baselineExamIds = examRepository.findAll().stream().map(Exam::getId).collect(Collectors.toSet());
        baselineUserIds = userRepository.findAll().stream().map(AppUser::getId).collect(Collectors.toSet());
        baselineAuditIds = auditLogRepository.findAll().stream().map(a -> a.getId()).collect(Collectors.toSet());
    }

    @AfterEach
    void cleanupTestData() {
        List<Flag> extraFlags = flagRepository.findAll().stream()
            .filter(f -> !baselineExamIds.contains(f.getExamId())).toList();
        if (!extraFlags.isEmpty()) {
            Set<UUID> flagIds = extraFlags.stream().map(Flag::getId).collect(Collectors.toSet());
            List<Review> extraReviews = reviewRepository.findAll().stream()
                .filter(r -> flagIds.contains(r.getFlagId())).toList();
            if (!extraReviews.isEmpty()) {
                reviewRepository.deleteAllInBatch(extraReviews);
            }
            flagRepository.deleteAllInBatch(extraFlags);
        }
        List<ExamSession> extraSessions = sessionRepository.findAll().stream()
            .filter(s -> !baselineExamIds.contains(s.getExamId())).toList();
        if (!extraSessions.isEmpty()) {
            sessionRepository.deleteAllInBatch(extraSessions);
        }
        List<ExamAssignment> extraAssignments = assignmentRepository.findAll().stream()
            .filter(a -> !baselineExamIds.contains(a.getExamId())).toList();
        if (!extraAssignments.isEmpty()) {
            assignmentRepository.deleteAllInBatch(extraAssignments);
        }
        List<Exam> extraExams = examRepository.findAll().stream()
            .filter(e -> !baselineExamIds.contains(e.getId())).toList();
        if (!extraExams.isEmpty()) {
            examRepository.deleteAllInBatch(extraExams);
        }
        List<AppUser> extraUsers = userRepository.findAll().stream()
            .filter(u -> !baselineUserIds.contains(u.getId())).toList();
        if (!extraUsers.isEmpty()) {
            userRepository.deleteAllInBatch(extraUsers);
        }
        var extraAudits = auditLogRepository.findAll().stream()
            .filter(a -> !baselineAuditIds.contains(a.getId())).toList();
        if (!extraAudits.isEmpty()) {
            auditLogRepository.deleteAllInBatch(extraAudits);
        }
    }

    @Test
    void examOverviewReturnsAccurateCountsAndHandlesMissingExam() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        mockMvc.perform(get("/api/admin/exams/" + UUID.randomUUID() + "/overview").session(admin))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        UUID examId = createDraftExam(admin, "M3 Overview Exam");
        AppUser proctor1 = userRepository.findByUsername("proctor1").orElseThrow();
        AppUser cand1 = userRepository.findByUsername("candidate1").orElseThrow();
        AppUser cand2 = userRepository.findByUsername("candidate2").orElseThrow();

        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + proctor1.getId() + "\",\"assignmentRole\":\"PROCTOR\"}"))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/exams/" + examId + "/assignments/bulk")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userIds\":[\"" + cand1.getId() + "\",\"" + cand2.getId() + "\"],\"assignmentRole\":\"CANDIDATE\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}"))
            .andExpect(status().isOk());

        ExamSession s1 = saveSession(examId, cand1.getId(), SessionStatus.ACTIVE);
        ExamSession s2 = saveSession(examId, cand2.getId(), SessionStatus.ENDED);

        saveFlag(examId, s1.getId(), FlagStatus.OPEN, Severity.HIGH, 60);
        saveFlag(examId, s1.getId(), FlagStatus.IN_REVIEW, Severity.MEDIUM, 40);
        saveFlag(examId, s2.getId(), FlagStatus.CONFIRMED, Severity.HIGH, 75);
        saveFlag(examId, s2.getId(), FlagStatus.DISMISSED, Severity.LOW, 15);

        mockMvc.perform(get("/api/admin/exams/" + examId + "/overview").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.exam.id").value(examId.toString()))
            .andExpect(jsonPath("$.exam.status").value("ACTIVE"))
            .andExpect(jsonPath("$.proctorCount").value(1))
            .andExpect(jsonPath("$.candidateCount").value(2))
            .andExpect(jsonPath("$.sessionCount").value(2))
            .andExpect(jsonPath("$.activeSessionCount").value(1))
            .andExpect(jsonPath("$.flagCounts.OPEN").value(1))
            .andExpect(jsonPath("$.flagCounts.IN_REVIEW").value(1))
            .andExpect(jsonPath("$.flagCounts.CONFIRMED").value(1))
            .andExpect(jsonPath("$.flagCounts.DISMISSED").value(1))
            .andExpect(jsonPath("$.severityCounts.LOW").value(1))
            .andExpect(jsonPath("$.severityCounts.MEDIUM").value(1))
            .andExpect(jsonPath("$.severityCounts.HIGH").value(2));
    }

    @Test
    void auditLogRecordsAdminActionsAndFlagReviewedEvents() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        // 1. User created
        mockMvc.perform(post("/api/admin/users")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"username":"m3_audit_user","password":"password123","displayName":"Audit User","role":"CANDIDATE"}
                    """))
            .andExpect(status().isCreated());

        // 2. Exam created + updated + deleted
        UUID draftExamId = createDraftExam(admin, "M3 Audit Draft");
        mockMvc.perform(put("/api/exams/" + draftExamId)
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"M3 Audit Draft Updated","durationMinutes":45,"noticeText":"%s"}
                    """.formatted(VALID_NOTICE)))
            .andExpect(status().isOk());

        AppUser proctor1 = userRepository.findByUsername("proctor1").orElseThrow();
        MvcResult assignRes = mockMvc.perform(post("/api/exams/" + draftExamId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + proctor1.getId() + "\",\"assignmentRole\":\"PROCTOR\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        String assignId = objectMapper.readTree(assignRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(delete("/api/exams/" + draftExamId + "/assignments/" + assignId).session(admin))
            .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/exams/" + draftExamId).session(admin))
            .andExpect(status().isNoContent());

        // 3. FlagReviewedEvent consumed
        AppUser cand1 = userRepository.findByUsername("candidate1").orElseThrow();
        ExamSession session = saveSession(draftExamId, cand1.getId(), SessionStatus.ACTIVE);
        Flag flag = saveFlag(draftExamId, session.getId(), FlagStatus.CONFIRMED, Severity.HIGH, 60);

        Review review = new Review();
        review.setFlagId(flag.getId());
        review.setReviewerId(proctor1.getId());
        review.setStatusSet(FlagStatus.CONFIRMED);
        review.setNote("Full-screen fixed overlay confirmed with candidate.");
        review.setCreatedAt(Instant.now());
        Review savedReview = reviewRepository.save(review);

        eventPublisher.publishEvent(new FlagReviewedEvent(flag.getId(), draftExamId, savedReview.getId()));

        MvcResult auditRes = mockMvc.perform(get("/api/admin/audit?page=0&size=50").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(50))
            .andReturn();

        JsonNode items = objectMapper.readTree(auditRes.getResponse().getContentAsString()).get("items");
        List<String> actions = items.findValuesAsText("action");
        assertThat(actions).contains(
            "FLAG_REVIEWED",
            "EXAM_DELETED",
            "ASSIGNMENT_REMOVED",
            "ASSIGNMENT_ADDED",
            "EXAM_UPDATED",
            "EXAM_CREATED",
            "USER_CREATED"
        );

        // Verify FLAG_REVIEWED item fields
        JsonNode flagReviewedItem = null;
        for (JsonNode item : items) {
            if ("FLAG_REVIEWED".equals(item.get("action").asText())
                && flag.getId().toString().equals(item.get("targetId").asText())) {
                flagReviewedItem = item;
                break;
            }
        }
        assertThat(flagReviewedItem).isNotNull();
        assertThat(flagReviewedItem.get("actor").asText()).isEqualTo("proctor1");
        assertThat(flagReviewedItem.get("targetType").asText()).isEqualTo("FLAG");
        assertThat(flagReviewedItem.get("detail").asText()).contains("CONFIRMED");
    }

    private UUID createDraftExam(MockHttpSession admin, String title) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/exams")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"%s","durationMinutes":60,"noticeText":"%s"}
                    """.formatted(title, VALID_NOTICE)))
            .andExpect(status().isCreated())
            .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private ExamSession saveSession(UUID examId, UUID candidateId, SessionStatus status) {
        ExamSession s = new ExamSession();
        s.setExamId(examId);
        s.setCandidateId(candidateId);
        s.setStatus(status);
        s.setRiskScore(0);
        s.setSignalCount(0);
        s.setFlagCount(0);
        s.setStartedAt(Instant.now().minusSeconds(60));
        if (status == SessionStatus.ENDED) {
            s.setEndedAt(Instant.now());
        }
        return sessionRepository.save(s);
    }

    private Flag saveFlag(UUID examId, UUID sessionId, FlagStatus status, Severity severity, int score) {
        Instant now = Instant.now();
        Flag f = new Flag();
        f.setExamId(examId);
        f.setSessionId(sessionId);
        f.setRuleId("R1_OVERLAY");
        f.setSeverity(severity);
        f.setScore(score);
        f.setStatus(status);
        f.setTitle("Overlay element detected");
        f.setSummary("High z-index fixed element appeared above exam content");
        f.setFirstSignalAt(now);
        f.setLastSignalAt(now);
        f.setSignalCount(1);
        f.setCreatedAt(now);
        f.setUpdatedAt(now);
        return flagRepository.save(f);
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
