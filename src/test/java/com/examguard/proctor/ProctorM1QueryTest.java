package com.examguard.proctor;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
class ProctorM1QueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProctorTestFixtures fixtures;

    private final List<UUID> createdExamIds = new ArrayList<>();

    private AppUser admin;
    private AppUser proctor1;
    private AppUser proctor2;
    private AppUser candidate1;
    private AppUser candidate2;

    private Exam examAssigned;
    private Exam examUnassigned;
    private ExamSession session1;
    private ExamSession session2;

    @BeforeEach
    void setUp() {
        admin = fixtures.requireUser("admin");
        proctor1 = fixtures.requireUser("proctor1");
        proctor2 = fixtures.requireUser("proctor2");
        candidate1 = fixtures.requireUser("candidate1");
        candidate2 = fixtures.requireUser("candidate2");

        examAssigned = fixtures.createExam("Proctor M1 Exam A", ExamStatus.ACTIVE, admin.getId());
        examUnassigned = fixtures.createExam("Proctor M1 Exam B", ExamStatus.ACTIVE, admin.getId());
        createdExamIds.add(examAssigned.getId());
        createdExamIds.add(examUnassigned.getId());

        fixtures.assign(examAssigned.getId(), proctor1.getId(), AssignmentRole.PROCTOR);
        fixtures.assign(examAssigned.getId(), candidate1.getId(), AssignmentRole.CANDIDATE);
        fixtures.assign(examAssigned.getId(), candidate2.getId(), AssignmentRole.CANDIDATE);
        fixtures.assign(examUnassigned.getId(), proctor2.getId(), AssignmentRole.PROCTOR);

        Instant t0 = Instant.parse("2026-06-01T10:00:00Z");
        Instant t1 = Instant.parse("2026-06-01T10:05:00Z");
        Instant t2 = Instant.parse("2026-06-01T10:10:00Z");

        session1 = fixtures.createSession(
            examAssigned.getId(), candidate1.getId(), SessionStatus.ACTIVE,
            t0, t0, null, t1, 75, 5, 2
        );
        session2 = fixtures.createSession(
            examAssigned.getId(), candidate2.getId(), SessionStatus.ENDED,
            t0, t1, t2, t2, 20, 3, 1
        );

        fixtures.createFlag(
            session1.getId(), examAssigned.getId(), "R1_OVERLAY", Severity.HIGH, 60,
            FlagStatus.OPEN, "Fixed overlay observed",
            "Full-viewport fixed element appeared above exam content",
            t1, t1, 1
        );
        fixtures.createFlag(
            session1.getId(), examAssigned.getId(), "R6_FULLSCREEN", Severity.LOW, 15,
            FlagStatus.CONFIRMED, "Fullscreen exit observed",
            "Browser exited fullscreen mode during active session",
            t1.plusSeconds(30), t1.plusSeconds(30), 1
        );
        fixtures.createFlag(
            session2.getId(), examAssigned.getId(), "R4_VIS_LONG", Severity.LOW, 20,
            FlagStatus.OPEN, "Extended tab hidden observed",
            "Page visibility changed to hidden for more than 5 seconds",
            t2, t2, 1
        );
    }

    @AfterEach
    void tearDown() {
        fixtures.cleanupExams(createdExamIds);
        createdExamIds.clear();
    }

    @Test
    void unassignedProctorAndCandidateAreRejected() throws Exception {
        MockHttpSession proctor2Session = loginAs("proctor2", "proctor123");
        MockHttpSession candidateSession = loginAs("candidate1", "cand123");

        // Unauthenticated
        mockMvc.perform(get("/api/proctor/exams"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // Candidate forbidden
        mockMvc.perform(get("/api/proctor/exams").session(candidateSession))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Unassigned proctor2 cannot view examAssigned sessions, flags, or single session
        mockMvc.perform(get("/api/exams/{examId}/sessions", examAssigned.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(get("/api/exams/{examId}/flags", examAssigned.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        mockMvc.perform(get("/api/proctor/sessions/{sessionId}", session1.getId()).session(proctor2Session))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("NOT_ASSIGNED"));

        // proctor2's exam list only includes examUnassigned, not examAssigned
        mockMvc.perform(get("/api/proctor/exams").session(proctor2Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].exam.id", hasItem(examUnassigned.getId().toString())))
            .andExpect(jsonPath("$[*].exam.id", not(hasItem(examAssigned.getId().toString()))));
    }

    @Test
    void nonExistentResourcesReturn404() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");
        UUID missing = UUID.randomUUID();

        mockMvc.perform(get("/api/exams/{examId}/sessions", missing).session(proctor1Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(get("/api/exams/{examId}/flags", missing).session(proctor1Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(get("/api/proctor/sessions/{sessionId}", missing).session(proctor1Session))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void assignedProctorSeesExamSummariesAndAdminSeesAll() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");
        MockHttpSession adminSession = loginAs("admin", "admin123");

        String assignedId = examAssigned.getId().toString();
        mockMvc.perform(get("/api/proctor/exams").session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].exam.id", hasItem(assignedId)))
            .andExpect(jsonPath("$[*].exam.id", not(hasItem(examUnassigned.getId().toString()))))
            .andExpect(jsonPath("$[?(@.exam.id == '" + assignedId + "')].exam.title").value(hasItem("Proctor M1 Exam A")))
            .andExpect(jsonPath("$[?(@.exam.id == '" + assignedId + "')].sessionCount").value(hasItem(2)))
            .andExpect(jsonPath("$[?(@.exam.id == '" + assignedId + "')].activeSessionCount").value(hasItem(1)))
            .andExpect(jsonPath("$[?(@.exam.id == '" + assignedId + "')].openFlagCount").value(hasItem(2)))
            .andExpect(jsonPath("$[?(@.exam.id == '" + assignedId + "')].highOpenFlagCount").value(hasItem(1)));

        mockMvc.perform(get("/api/proctor/exams").session(adminSession))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].exam.id", hasItem(examAssigned.getId().toString())))
            .andExpect(jsonPath("$[*].exam.id", hasItem(examUnassigned.getId().toString())));

        // Admin can query examAssigned without explicit assignment
        mockMvc.perform(get("/api/exams/{examId}/sessions", examAssigned.getId()).session(adminSession))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void assignedProctorCanFilterSortAndPageSessionsAndFlags() throws Exception {
        MockHttpSession proctor1Session = loginAs("proctor1", "proctor123");

        // Default session sort: risk,desc -> session1 (75) before session2 (20)
        mockMvc.perform(get("/api/exams/{examId}/sessions", examAssigned.getId()).session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(2))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.items", hasSize(2)))
            .andExpect(jsonPath("$.items[0].id").value(session1.getId().toString()))
            .andExpect(jsonPath("$.items[0].riskScore").value(75))
            .andExpect(jsonPath("$.items[0].maxSeverity").value("HIGH"))
            .andExpect(jsonPath("$.items[0].candidate.username").value("candidate1"))
            .andExpect(jsonPath("$.items[1].id").value(session2.getId().toString()))
            .andExpect(jsonPath("$.items[1].maxSeverity").value("LOW"));

        // Filter sessions by status, minRisk, q, sort=startedAt,desc, paging
        mockMvc.perform(get("/api/exams/{examId}/sessions", examAssigned.getId())
                .param("status", "ACTIVE")
                .param("minRisk", "50")
                .param("q", "cand")
                .session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.items[0].id").value(session1.getId().toString()));

        mockMvc.perform(get("/api/exams/{examId}/sessions", examAssigned.getId())
                .param("sort", "startedAt,desc")
                .param("page", "0")
                .param("size", "1")
                .session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(2))
            .andExpect(jsonPath("$.size").value(1))
            .andExpect(jsonPath("$.items", hasSize(1)))
            .andExpect(jsonPath("$.items[0].id").value(session2.getId().toString()));

        // Single session summary includes scores
        mockMvc.perform(get("/api/proctor/sessions/{sessionId}", session1.getId()).session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(session1.getId().toString()))
            .andExpect(jsonPath("$.riskScore").value(75))
            .andExpect(jsonPath("$.flagCount").value(2))
            .andExpect(jsonPath("$.maxSeverity").value("HIGH"));

        // Flag list: filters + sort=score,desc + advisory=true
        mockMvc.perform(get("/api/exams/{examId}/flags", examAssigned.getId())
                .param("sort", "score,desc")
                .param("page", "0")
                .param("size", "2")
                .session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(3))
            .andExpect(jsonPath("$.items", hasSize(2)))
            .andExpect(jsonPath("$.items[0].ruleId").value("R1_OVERLAY"))
            .andExpect(jsonPath("$.items[0].score").value(60))
            .andExpect(jsonPath("$.items[0].advisory").value(true))
            .andExpect(jsonPath("$.items[0].candidate.username").value("candidate1"))
            .andExpect(jsonPath("$.items[1].ruleId").value("R4_VIS_LONG"));

        mockMvc.perform(get("/api/exams/{examId}/flags", examAssigned.getId())
                .param("status", "OPEN")
                .param("severity", "HIGH")
                .param("sessionId", session1.getId().toString())
                .session(proctor1Session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(1))
            .andExpect(jsonPath("$.items[0].ruleId").value("R1_OVERLAY"));

        // Invalid sort parameter -> 400 VALIDATION_FAILED
        mockMvc.perform(get("/api/exams/{examId}/flags", examAssigned.getId())
                .param("sort", "bogus,desc")
                .session(proctor1Session))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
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
