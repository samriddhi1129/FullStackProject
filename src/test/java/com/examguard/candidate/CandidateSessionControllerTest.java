package com.examguard.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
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
class CandidateSessionControllerTest {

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
    private TransactionTemplate transactionTemplate;

    private AppUser admin;
    private AppUser candidate1;
    private AppUser candidate2;
    private Exam activeExam;
    private Exam draftExam;

    @BeforeEach
    void setUp() {
        admin = userRepository.findByUsername("admin").orElseThrow();
        candidate1 = userRepository.findByUsername("candidate1").orElseThrow();
        candidate2 = userRepository.findByUsername("candidate2").orElseThrow();

        activeExam = createExam("M1 Active Exam", ExamStatus.ACTIVE, 2);
        draftExam = createExam("M1 Draft Exam", ExamStatus.DRAFT, 1);

        assignmentRepository.save(new ExamAssignment(activeExam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE, Instant.now()));
        assignmentRepository.save(new ExamAssignment(draftExam.getId(), candidate1.getId(), AssignmentRole.CANDIDATE, Instant.now()));
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            if (activeExam != null) {
                sessionRepository.deleteByExamId(activeExam.getId());
                assignmentRepository.deleteByExamId(activeExam.getId());
                examRepository.deleteById(activeExam.getId());
            }
            if (draftExam != null) {
                sessionRepository.deleteByExamId(draftExam.getId());
                assignmentRepository.deleteByExamId(draftExam.getId());
                examRepository.deleteById(draftExam.getId());
            }
        });
    }

    @Test
    void startSession_ackNotice_and_getPaper_happyPathAndIdempotentResume() throws Exception {
        MockHttpSession cand1Session = loginAs("candidate1", "cand123");

        // 1. Start session -> 201 CREATED
        MvcResult startRes = mockMvc.perform(post("/api/exams/{examId}/sessions", activeExam.getId())
                .session(cand1Session))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.sessionId").isNotEmpty())
            .andExpect(jsonPath("$.status").value("CREATED"))
            .andExpect(jsonPath("$.noticeVersion").value(2))
            .andExpect(jsonPath("$.noticeText").value(activeExam.getNoticeText()))
            .andExpect(jsonPath("$.requiresAck").value(true))
            .andReturn();

        UUID sessionId = UUID.fromString(
            objectMapper.readTree(startRes.getResponse().getContentAsString()).get("sessionId").asText());

        // 2. Starting again while CREATED returns existing session with 200 OK
        mockMvc.perform(post("/api/exams/{examId}/sessions", activeExam.getId())
                .session(cand1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sessionId").value(sessionId.toString()))
            .andExpect(jsonPath("$.status").value("CREATED"))
            .andExpect(jsonPath("$.requiresAck").value(true));

        // 3. Paper before ack -> 403 NOTICE_NOT_ACKNOWLEDGED
        mockMvc.perform(get("/api/sessions/{id}/paper", sessionId)
                .session(cand1Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOTICE_NOT_ACKNOWLEDGED"));

        // 4. Ack notice with wrong version -> 409 CONFLICT
        mockMvc.perform(post("/api/sessions/{id}/ack-notice", sessionId)
                .session(cand1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"noticeVersion\":1}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 5. Ack notice with matching version -> 200 ACTIVE + redacted scores
        mockMvc.perform(post("/api/sessions/{id}/ack-notice", sessionId)
                .session(cand1Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"noticeVersion\":2}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(sessionId.toString()))
            .andExpect(jsonPath("$.examId").value(activeExam.getId().toString()))
            .andExpect(jsonPath("$.candidate.username").value("candidate1"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.startedAt").isNotEmpty())
            .andExpect(jsonPath("$.riskScore").doesNotExist())
            .andExpect(jsonPath("$.flagCount").doesNotExist())
            .andExpect(jsonPath("$.maxSeverity").doesNotExist());

        assertThat(applicationEvents.stream(SessionChangedEvent.class).toList())
            .anyMatch(ev -> ev.sessionId().equals(sessionId) && ev.examId().equals(activeExam.getId()));

        // 6. Starting again while ACTIVE returns 200 with requiresAck=false
        mockMvc.perform(post("/api/exams/{examId}/sessions", activeExam.getId())
                .session(cand1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sessionId").value(sessionId.toString()))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.requiresAck").value(false));

        // 7. Paper after ack -> 200 with 5 questions and endsAt
        MvcResult paperRes = mockMvc.perform(get("/api/sessions/{id}/paper", sessionId)
                .session(cand1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.examTitle").value("M1 Active Exam"))
            .andExpect(jsonPath("$.durationMinutes").value(45))
            .andExpect(jsonPath("$.endsAt").isNotEmpty())
            .andExpect(jsonPath("$.questions.length()").value(5))
            .andExpect(jsonPath("$.questions[0].id").value("q1"))
            .andExpect(jsonPath("$.questions[0].options.length()").value(4))
            .andReturn();

        JsonNode paperJson = objectMapper.readTree(paperRes.getResponse().getContentAsString());
        assertThat(paperJson.get("questions").get(0).has("answer")).isFalse();
    }

    @Test
    void startSession_guardsUnassignedAndInactiveExam() throws Exception {
        MockHttpSession cand1Session = loginAs("candidate1", "cand123");
        MockHttpSession cand2Session = loginAs("candidate2", "cand123");

        // Unassigned candidate -> 403 NOT_ASSIGNED
        mockMvc.perform(post("/api/exams/{examId}/sessions", activeExam.getId())
                .session(cand2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        // Non-active exam -> 409 EXAM_NOT_ACTIVE
        mockMvc.perform(post("/api/exams/{examId}/sessions", draftExam.getId())
                .session(cand1Session))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EXAM_NOT_ACTIVE"));

        // Missing exam -> 404 NOT_FOUND
        mockMvc.perform(post("/api/exams/{examId}/sessions", UUID.randomUUID())
                .session(cand1Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void ackNoticeAndPaper_rejectOtherCandidate() throws Exception {
        MockHttpSession cand1Session = loginAs("candidate1", "cand123");
        MockHttpSession cand2Session = loginAs("candidate2", "cand123");

        MvcResult startRes = mockMvc.perform(post("/api/exams/{examId}/sessions", activeExam.getId())
                .session(cand1Session))
            .andExpect(status().isCreated())
            .andReturn();

        UUID sessionId = UUID.fromString(
            objectMapper.readTree(startRes.getResponse().getContentAsString()).get("sessionId").asText());

        // Candidate2 cannot ack candidate1's session
        mockMvc.perform(post("/api/sessions/{id}/ack-notice", sessionId)
                .session(cand2Session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"noticeVersion\":2}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Candidate2 cannot fetch candidate1's paper
        mockMvc.perform(get("/api/sessions/{id}/paper", sessionId)
                .session(cand2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Missing session returns 404 NOT_FOUND
        mockMvc.perform(get("/api/sessions/{id}/paper", UUID.randomUUID())
                .session(cand1Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private Exam createExam(String title, ExamStatus status, int noticeVersion) {
        Exam exam = new Exam();
        exam.setTitle(title);
        exam.setDescription("Candidate M1 test exam");
        exam.setStatus(status);
        exam.setDurationMinutes(45);
        exam.setNoticeVersion(noticeVersion);
        exam.setNoticeText("Monitoring notice for M1 test exam (first-party signals only).");
        exam.setCreatedBy(admin.getId());
        exam.setCreatedAt(Instant.now());
        return examRepository.save(exam);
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
