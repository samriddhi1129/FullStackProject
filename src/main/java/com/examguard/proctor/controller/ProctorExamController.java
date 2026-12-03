package com.examguard.proctor.controller;

import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.error.ApiException;
import com.examguard.proctor.service.ProctorQueryService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('PROCTOR', 'ADMIN')")
public class ProctorExamController {

    private final ProctorQueryService proctorQueryService;

    public ProctorExamController(ProctorQueryService proctorQueryService) {
        this.proctorQueryService = proctorQueryService;
    }

    @GetMapping("/proctor/exams")
    public List<Map<String, Object>> listProctorExams() {
        throw ApiException.notImplemented("GET /api/proctor/exams");
    }

    @GetMapping("/exams/{examId}/sessions")
    public PagedResponse<SessionSummaryDto> listExamSessions(@PathVariable UUID examId) {
        throw ApiException.notImplemented("GET /api/exams/" + examId + "/sessions");
    }

    @GetMapping("/proctor/sessions/{sessionId}")
    public SessionSummaryDto getProctorSession(@PathVariable UUID sessionId) {
        throw ApiException.notImplemented("GET /api/proctor/sessions/" + sessionId);
    }

    @GetMapping("/proctor/ws-info")
    public Map<String, Object> getWsInfo() {
        throw ApiException.notImplemented("GET /api/proctor/ws-info");
    }
}
