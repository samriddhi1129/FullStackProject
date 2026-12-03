package com.examguard.proctor.controller;

import com.examguard.common.domain.SessionStatus;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.proctor.dto.ProctorExamSummaryDto;
import com.examguard.proctor.dto.WsInfoDto;
import com.examguard.proctor.service.ProctorQueryService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    public List<ProctorExamSummaryDto> listProctorExams() {
        return proctorQueryService.listProctorExams();
    }

    @GetMapping("/exams/{examId}/sessions")
    public PagedResponse<SessionSummaryDto> listExamSessions(
        @PathVariable UUID examId,
        @RequestParam(required = false) SessionStatus status,
        @RequestParam(required = false) Integer minRisk,
        @RequestParam(required = false) String q,
        @RequestParam(defaultValue = "risk,desc") String sort,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return proctorQueryService.listExamSessions(examId, status, minRisk, q, sort, page, size);
    }

    @GetMapping("/proctor/sessions/{sessionId}")
    public SessionSummaryDto getProctorSession(@PathVariable UUID sessionId) {
        return proctorQueryService.getProctorSession(sessionId);
    }

    @GetMapping("/proctor/ws-info")
    public WsInfoDto getWsInfo() {
        return new WsInfoDto(
            "/ws",
            "/ws-sockjs",
            List.of("/topic/exams/{id}/flags", "/topic/exams/{id}/sessions")
        );
    }
}
