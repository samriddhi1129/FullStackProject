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
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class ExamControllerTest {

    private static final String VALID_NOTICE =
        "This controlled exam records first-party page-integrity signals as advisory cues.";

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
    private ApplicationEvents applicationEvents;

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
    void createValidateUpdateAndDeleteDraftExam() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        String createBody = """
            {
              "title": "Midterm Integrity Check",
              "description": "Demo description",
              "startsAt": "2026-06-01T09:00:00Z",
              "endsAt": "2026-06-01T11:00:00Z",
              "durationMinutes": 90,
              "noticeText": "%s"
            }
            """.formatted(VALID_NOTICE);

        MvcResult createdRes = mockMvc.perform(post("/api/exams")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.title").value("Midterm Integrity Check"))
            .andExpect(jsonPath("$.status").value("DRAFT"))
            .andExpect(jsonPath("$.noticeVersion").value(1))
            .andExpect(jsonPath("$.durationMinutes").value(90))
            .andReturn();

        UUID examId = UUID.fromString(
            objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText());

        // Same noticeText -> noticeVersion stays 1
        String sameNoticeUpdate = """
            {
              "title": "Midterm Integrity Check v2",
              "description": "Updated desc",
              "durationMinutes": 100,
              "noticeText": "%s"
            }
            """.formatted(VALID_NOTICE);

        mockMvc.perform(put("/api/exams/" + examId)
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(sameNoticeUpdate))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Midterm Integrity Check v2"))
            .andExpect(jsonPath("$.noticeVersion").value(1));

        // Changed noticeText -> noticeVersion increments to 2
        String changedNoticeUpdate = """
            {
              "title": "Midterm Integrity Check v2",
              "description": "Updated desc",
              "durationMinutes": 100,
              "noticeText": "Updated monitoring notice text with at least twenty characters."
            }
            """;

        mockMvc.perform(put("/api/exams/" + examId)
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(changedNoticeUpdate))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.noticeVersion").value(2));

        // Delete DRAFT exam with no sessions -> 204
        mockMvc.perform(delete("/api/exams/" + examId).session(admin))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/exams/" + examId).session(admin))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void validationErrorsReturn400WithDetails() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        String invalidBody = """
            {
              "title": "",
              "durationMinutes": 2,
              "noticeText": "too short"
            }
            """;

        mockMvc.perform(post("/api/exams")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidBody))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.details").isArray())
            .andExpect(jsonPath("$.details.length()").value(3));

        String badWindow = """
            {
              "title": "Bad Window",
              "startsAt": "2026-06-01T11:00:00Z",
              "endsAt": "2026-06-01T10:00:00Z",
              "durationMinutes": 60,
              "noticeText": "%s"
            }
            """.formatted(VALID_NOTICE);

        mockMvc.perform(post("/api/exams")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(badWindow))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.details[0].field").value("endsAt"));
    }

    @Test
    void statusTransitionsAndSessionClosureWork() throws Exception {
        MockHttpSession admin = login("admin", "admin123");
        UUID examId = createDraftExam(admin, "Transition Exam");

        // Cannot activate without proctor and candidate
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        AppUser proctor1 = userRepository.findByUsername("proctor1").orElseThrow();
        AppUser candidate1 = userRepository.findByUsername("candidate1").orElseThrow();
        AppUser candidate2 = userRepository.findByUsername("candidate2").orElseThrow();

        assignmentRepository.save(new ExamAssignment(examId, proctor1.getId(), AssignmentRole.PROCTOR, Instant.now()));

        // Still missing candidate -> 409
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}"))
            .andExpect(status().isConflict());

        assignmentRepository.save(new ExamAssignment(examId, candidate1.getId(), AssignmentRole.CANDIDATE, Instant.now()));

        // Cannot jump DRAFT -> ENDED
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ENDED\"}"))
            .andExpect(status().isConflict());

        // DRAFT -> ACTIVE succeeds
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Cannot delete ACTIVE exam
        mockMvc.perform(delete("/api/exams/" + examId).session(admin))
            .andExpect(status().isConflict());

        // Create open sessions (one ACTIVE, one CREATED) and one already ENDED
        ExamSession activeSession = newSession(examId, candidate1.getId(), SessionStatus.ACTIVE);
        ExamSession createdSession = newSession(examId, candidate2.getId(), SessionStatus.CREATED);
        ExamSession endedSession = newSession(examId, candidate1.getId(), SessionStatus.ENDED);
        endedSession.setEndedAt(Instant.now().minusSeconds(60));
        sessionRepository.saveAll(List.of(activeSession, createdSession, endedSession));

        applicationEvents.clear();

        // ACTIVE -> ENDED closes open sessions and emits SessionChangedEvent per closed session
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ENDED\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ENDED"));

        ExamSession reloadedActive = sessionRepository.findById(activeSession.getId()).orElseThrow();
        ExamSession reloadedCreated = sessionRepository.findById(createdSession.getId()).orElseThrow();
        assertThat(reloadedActive.getStatus()).isEqualTo(SessionStatus.ENDED);
        assertThat(reloadedActive.getEndedAt()).isNotNull();
        assertThat(reloadedCreated.getStatus()).isEqualTo(SessionStatus.ABANDONED);
        assertThat(reloadedCreated.getEndedAt()).isNotNull();

        List<SessionChangedEvent> events = applicationEvents.stream(SessionChangedEvent.class).toList();
        assertThat(events).extracting(SessionChangedEvent::sessionId)
            .containsExactlyInAnyOrder(activeSession.getId(), createdSession.getId());

        // Cannot update ENDED exam
        mockMvc.perform(put("/api/exams/" + examId)
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "title": "Blocked",
                      "durationMinutes": 60,
                      "noticeText": "%s"
                    }
                    """.formatted(VALID_NOTICE)))
            .andExpect(status().isConflict());

        // Cannot transition ENDED -> ACTIVE
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}"))
            .andExpect(status().isConflict());
    }

    @Test
    void draftExamWithExistingSessionsCannotBeDeleted() throws Exception {
        MockHttpSession admin = login("admin", "admin123");
        UUID examId = createDraftExam(admin, "Draft With Session");
        AppUser candidate1 = userRepository.findByUsername("candidate1").orElseThrow();
        sessionRepository.save(newSession(examId, candidate1.getId(), SessionStatus.CREATED));

        mockMvc.perform(delete("/api/exams/" + examId).session(admin))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void examListAndGetAreFilteredByAssignmentForNonAdmin() throws Exception {
        MockHttpSession admin = login("admin", "admin123");
        MockHttpSession proctor1Session = login("proctor1", "proctor123");
        MockHttpSession candidate1Session = login("candidate1", "cand123");

        String unassignedUsername = "m1_cand_none_" + UUID.randomUUID().toString().substring(0, 6);
        mockMvc.perform(post("/api/admin/users")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"username":"%s","password":"password123","displayName":"Unassigned Cand","role":"CANDIDATE"}
                    """.formatted(unassignedUsername)))
            .andExpect(status().isCreated());
        MockHttpSession unassignedCandSession = login(unassignedUsername, "password123");

        UUID assignedExamId = createDraftExam(admin, "Assigned Exam Filter Test");
        UUID unassignedExamId = createDraftExam(admin, "Unassigned Exam Filter Test");

        AppUser proctor1 = userRepository.findByUsername("proctor1").orElseThrow();
        AppUser candidate1 = userRepository.findByUsername("candidate1").orElseThrow();
        assignmentRepository.save(new ExamAssignment(assignedExamId, proctor1.getId(), AssignmentRole.PROCTOR, Instant.now()));
        assignmentRepository.save(new ExamAssignment(assignedExamId, candidate1.getId(), AssignmentRole.CANDIDATE, Instant.now()));

        // Admin sees both
        MvcResult adminList = mockMvc.perform(get("/api/exams?size=50").session(admin))
            .andExpect(status().isOk())
            .andReturn();
        List<String> adminIds = extractIds(adminList);
        assertThat(adminIds).contains(assignedExamId.toString(), unassignedExamId.toString());

        // Proctor1 and Candidate1 see only assignedExamId
        MvcResult proctorList = mockMvc.perform(get("/api/exams?size=50").session(proctor1Session))
            .andExpect(status().isOk())
            .andReturn();
        assertThat(extractIds(proctorList)).contains(assignedExamId.toString())
            .doesNotContain(unassignedExamId.toString());

        MvcResult cand1List = mockMvc.perform(get("/api/exams?size=50").session(candidate1Session))
            .andExpect(status().isOk())
            .andReturn();
        assertThat(extractIds(cand1List)).contains(assignedExamId.toString())
            .doesNotContain(unassignedExamId.toString());

        // Fresh candidate has no assignments
        mockMvc.perform(get("/api/exams").session(unassignedCandSession))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items").isEmpty());

        // Direct GET /api/exams/{id}
        mockMvc.perform(get("/api/exams/" + assignedExamId).session(candidate1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(assignedExamId.toString()));

        mockMvc.perform(get("/api/exams/" + unassignedExamId).session(candidate1Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(get("/api/exams/" + unassignedExamId).session(proctor1Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));
    }

    private UUID createDraftExam(MockHttpSession admin, String title) throws Exception {
        String body = """
            {
              "title": "%s",
              "durationMinutes": 60,
              "noticeText": "%s"
            }
            """.formatted(title, VALID_NOTICE);
        MvcResult res = mockMvc.perform(post("/api/exams")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private ExamSession newSession(UUID examId, UUID candidateId, SessionStatus status) {
        ExamSession s = new ExamSession();
        s.setExamId(examId);
        s.setCandidateId(candidateId);
        s.setStatus(status);
        s.setRiskScore(0);
        s.setSignalCount(0);
        s.setFlagCount(0);
        if (status == SessionStatus.ACTIVE || status == SessionStatus.ENDED) {
            s.setNoticeAckedAt(Instant.now().minusSeconds(120));
            s.setStartedAt(Instant.now().minusSeconds(120));
        }
        return s;
    }

    private List<String> extractIds(MvcResult res) throws Exception {
        JsonNode items = objectMapper.readTree(res.getResponse().getContentAsString()).get("items");
        return items.findValuesAsText("id");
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
