package com.examguard.admin;

import static org.hamcrest.Matchers.hasItem;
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
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AdminUserAndAssignmentTest {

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
    void createListFilterAndDuplicateUserGuards() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        String createBody = """
            {
              "username": "m2_cand_alpha",
              "password": "password123",
              "displayName": "Alpha Candidate",
              "role": "CANDIDATE"
            }
            """;

        mockMvc.perform(post("/api/admin/users")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.username").value("m2_cand_alpha"))
            .andExpect(jsonPath("$.displayName").value("Alpha Candidate"))
            .andExpect(jsonPath("$.role").value("CANDIDATE"))
            .andExpect(jsonPath("$.passwordHash").doesNotExist());

        // Created user can log in with raw password
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"m2_cand_alpha\",\"password\":\"password123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("m2_cand_alpha"));

        // Duplicate username -> 409 CONFLICT
        mockMvc.perform(post("/api/admin/users")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        // Invalid short password -> 400 VALIDATION_FAILED
        mockMvc.perform(post("/api/admin/users")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "username": "shortpw",
                      "password": "123",
                      "displayName": "Short",
                      "role": "CANDIDATE"
                    }
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // Filter by role and q
        mockMvc.perform(get("/api/admin/users?role=CANDIDATE&q=alpha").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[*].username", hasItem("m2_cand_alpha")))
            .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void singleBulkListAndDeleteAssignmentsWithGuards() throws Exception {
        MockHttpSession admin = login("admin", "admin123");
        UUID examId = createDraftExam(admin, "M2 Assignment Exam");
        UUID otherExamId = createDraftExam(admin, "M2 Other Exam");

        AppUser proctor1 = userRepository.findByUsername("proctor1").orElseThrow();
        AppUser cand1 = userRepository.findByUsername("candidate1").orElseThrow();
        AppUser cand2 = userRepository.findByUsername("candidate2").orElseThrow();
        AppUser cand3 = userRepository.findByUsername("candidate3").orElseThrow();
        AppUser adminUser = userRepository.findByUsername("admin").orElseThrow();

        // Role mismatch -> 409
        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"userId":"%s","assignmentRole":"PROCTOR"}
                    """.formatted(cand1.getId())))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"userId":"%s","assignmentRole":"PROCTOR"}
                    """.formatted(adminUser.getId())))
            .andExpect(status().isConflict());

        // Single assign proctor1 -> 201
        MvcResult proctorAssign = mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"userId":"%s","assignmentRole":"PROCTOR"}
                    """.formatted(proctor1.getId())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.examId").value(examId.toString()))
            .andExpect(jsonPath("$.assignmentRole").value("PROCTOR"))
            .andExpect(jsonPath("$.user.username").value("proctor1"))
            .andReturn();
        UUID proctorAssignId = UUID.fromString(
            objectMapper.readTree(proctorAssign.getResponse().getContentAsString()).get("id").asText());

        // Duplicate single assign -> 409
        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"userId":"%s","assignmentRole":"PROCTOR"}
                    """.formatted(proctor1.getId())))
            .andExpect(status().isConflict());

        // Bulk assign: cand1, cand2, cand2 (dup in list), proctor1 (role mismatch), random UUID (missing)
        mockMvc.perform(post("/api/exams/" + examId + "/assignments/bulk")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "userIds": ["%s", "%s", "%s", "%s", "%s"],
                      "assignmentRole": "CANDIDATE"
                    }
                    """.formatted(cand1.getId(), cand2.getId(), cand2.getId(), proctor1.getId(), UUID.randomUUID())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.created").value(2))
            .andExpect(jsonPath("$.skipped").value(3));

        // List all and filtered by role
        mockMvc.perform(get("/api/exams/" + examId + "/assignments").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/exams/" + examId + "/assignments?assignmentRole=CANDIDATE").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));

        // Find cand1 assignment id
        MvcResult candListRes = mockMvc.perform(
                get("/api/exams/" + examId + "/assignments?assignmentRole=CANDIDATE").session(admin))
            .andReturn();
        JsonNode candArr = objectMapper.readTree(candListRes.getResponse().getContentAsString());
        UUID cand1AssignId = null;
        UUID cand2AssignId = null;
        for (JsonNode n : candArr) {
            String uname = n.get("user").get("username").asText();
            if ("candidate1".equals(uname)) {
                cand1AssignId = UUID.fromString(n.get("id").asText());
            } else if ("candidate2".equals(uname)) {
                cand2AssignId = UUID.fromString(n.get("id").asText());
            }
        }

        // Cross-exam delete -> 404
        mockMvc.perform(delete("/api/exams/" + otherExamId + "/assignments/" + cand1AssignId).session(admin))
            .andExpect(status().isNotFound());

        // Delete cand2 assignment when no session exists -> 204
        mockMvc.perform(delete("/api/exams/" + examId + "/assignments/" + cand2AssignId).session(admin))
            .andExpect(status().isNoContent());

        // Activate exam, give cand1 a session -> delete cand1 assignment blocked with 409
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}"))
            .andExpect(status().isOk());

        ExamSession s = new ExamSession();
        s.setExamId(examId);
        s.setCandidateId(cand1.getId());
        s.setStatus(SessionStatus.CREATED);
        s.setRiskScore(0);
        s.setSignalCount(0);
        s.setFlagCount(0);
        sessionRepository.save(s);

        mockMvc.perform(delete("/api/exams/" + examId + "/assignments/" + cand1AssignId).session(admin))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        // End exam -> further assignment adds/deletes rejected with 409
        mockMvc.perform(put("/api/exams/" + examId + "/status")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ENDED\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/exams/" + examId + "/assignments")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"userId":"%s","assignmentRole":"CANDIDATE"}
                    """.formatted(cand3.getId())))
            .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/exams/" + examId + "/assignments/" + proctorAssignId).session(admin))
            .andExpect(status().isConflict());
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

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
