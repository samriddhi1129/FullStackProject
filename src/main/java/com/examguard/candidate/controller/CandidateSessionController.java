package com.examguard.candidate.controller;

import com.examguard.candidate.service.CandidateSessionService;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.error.ApiException;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateSessionController {

    private final CandidateSessionService sessionService;

    public CandidateSessionController(CandidateSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/exams/{examId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> startSession(@PathVariable UUID examId) {
        throw ApiException.notImplemented("POST /api/exams/" + examId + "/sessions");
    }

    @PostMapping("/sessions/{id}/ack-notice")
    public SessionSummaryDto ackNotice(@PathVariable UUID id) {
        throw ApiException.notImplemented("POST /api/sessions/" + id + "/ack-notice");
    }

    @GetMapping("/sessions/{id}/paper")
    public Map<String, Object> getPaper(@PathVariable UUID id) {
        throw ApiException.notImplemented("GET /api/sessions/" + id + "/paper");
    }

    @PostMapping("/sessions/{id}/end")
    public SessionSummaryDto endSession(@PathVariable UUID id) {
        throw ApiException.notImplemented("POST /api/sessions/" + id + "/end");
    }

    @GetMapping("/sessions/{id}")
    public SessionSummaryDto getSession(@PathVariable UUID id) {
        throw ApiException.notImplemented("GET /api/sessions/" + id);
    }
}
