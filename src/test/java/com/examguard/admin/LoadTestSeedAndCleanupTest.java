package com.examguard.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import com.examguard.common.domain.Review;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.repo.SignalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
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
class LoadTestSeedAndCleanupTest {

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

    @Test
    void seedIsIdempotentAndCleanupDeletesAllSeededData() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        String seedPayload = """
            {"sessions":50,"proctors":2,"examTitle":"Load Test M4 Run"}
            """;

        MvcResult first = mockMvc.perform(post("/api/admin/loadtest/seed")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(seedPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.candidateUsernamePrefix").value("load_c"))
            .andExpect(jsonPath("$.password").value("load-pass-1"))
            .andExpect(jsonPath("$.proctorUsernames.length()").value(2))
            .andExpect(jsonPath("$.proctorUsernames[0]").value("load_p01"))
            .andExpect(jsonPath("$.proctorUsernames[1]").value("load_p02"))
            .andReturn();

        JsonNode firstJson = objectMapper.readTree(first.getResponse().getContentAsString());
        UUID examId = UUID.fromString(firstJson.get("examId").asText());

        Exam seededExam = examRepository.findById(examId).orElseThrow();
        assertThat(seededExam.getStatus()).isEqualTo(ExamStatus.ACTIVE);
        assertThat(assignmentRepository.countByExamIdAndAssignmentRole(examId, AssignmentRole.CANDIDATE))
            .isEqualTo(50);
        assertThat(assignmentRepository.countByExamIdAndAssignmentRole(examId, AssignmentRole.PROCTOR))
            .isEqualTo(2);

        // Seeded candidate can authenticate with load-pass-1
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"load_c0001\",\"password\":\"load-pass-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("CANDIDATE"));

        // Second seed call with same examTitle is idempotent
        MvcResult second = mockMvc.perform(post("/api/admin/loadtest/seed")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(seedPayload))
            .andExpect(status().isCreated())
            .andReturn();

        UUID secondExamId = UUID.fromString(
            objectMapper.readTree(second.getResponse().getContentAsString()).get("examId").asText());
        assertThat(secondExamId).isEqualTo(examId);
        assertThat(assignmentRepository.countByExamIdAndAssignmentRole(examId, AssignmentRole.CANDIDATE))
            .isEqualTo(50);

        // Attach session, signal, flag, review to verify full cascading cleanup
        AppUser cand1 = userRepository.findByUsername("load_c0001").orElseThrow();
        AppUser proc1 = userRepository.findByUsername("load_p01").orElseThrow();
        Instant now = Instant.now();

        ExamSession session = new ExamSession();
        session.setExamId(examId);
        session.setCandidateId(cand1.getId());
        session.setStatus(SessionStatus.ACTIVE);
        session.setStartedAt(now);
        session.setRiskScore(60);
        session.setSignalCount(1);
        session.setFlagCount(1);
        session = sessionRepository.save(session);

        Flag flag = new Flag();
        flag.setExamId(examId);
        flag.setSessionId(session.getId());
        flag.setRuleId("R1_OVERLAY");
        flag.setSeverity(Severity.HIGH);
        flag.setScore(60);
        flag.setStatus(FlagStatus.OPEN);
        flag.setTitle("Overlay");
        flag.setSummary("Fixed overlay element appeared");
        flag.setFirstSignalAt(now);
        flag.setLastSignalAt(now);
        flag.setSignalCount(1);
        flag.setCreatedAt(now);
        flag.setUpdatedAt(now);
        flag = flagRepository.save(flag);

        Signal signal = new Signal();
        signal.setSessionId(session.getId());
        signal.setBatchId(UUID.randomUUID());
        signal.setType(SignalType.DOM_ELEMENT_ADDED);
        signal.setClientTime(now);
        signal.setServerTime(now);
        signal.setPayload("{\"tag\":\"div\"}");
        signal.setScore(60);
        signal.setRuleId("R1_OVERLAY");
        signal.setFlagId(flag.getId());
        signalRepository.save(signal);

        Review review = new Review();
        review.setFlagId(flag.getId());
        review.setReviewerId(proc1.getId());
        review.setStatusSet(FlagStatus.CONFIRMED);
        review.setNote("Test review");
        review.setCreatedAt(now);
        reviewRepository.save(review);

        // Cleanup
        mockMvc.perform(delete("/api/admin/loadtest/" + examId).session(admin))
            .andExpect(status().isNoContent());

        assertThat(examRepository.findById(examId)).isEmpty();
        assertThat(assignmentRepository.findByExamId(examId)).isEmpty();
        assertThat(sessionRepository.findByExamId(examId)).isEmpty();
        assertThat(flagRepository.findByExamId(examId)).isEmpty();
        assertThat(userRepository.findByUsernameStartingWith("load_c")).isEmpty();
        assertThat(userRepository.findByUsernameStartingWith("load_p")).isEmpty();
        // Dev users untouched
        assertThat(userRepository.findByUsername("admin")).isPresent();
        assertThat(userRepository.findByUsername("candidate1")).isPresent();

        // Repeat delete -> 404
        mockMvc.perform(delete("/api/admin/loadtest/" + examId).session(admin))
            .andExpect(status().isNotFound());
    }

    @Test
    void seedValidationRejectsOutOfRangeValues() throws Exception {
        MockHttpSession admin = login("admin", "admin123");

        mockMvc.perform(post("/api/admin/loadtest/seed")
                .session(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessions\":0,\"proctors\":0}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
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
