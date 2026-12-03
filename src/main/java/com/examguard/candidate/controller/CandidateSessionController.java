package com.examguard.candidate.controller;

import com.examguard.candidate.dto.AckNoticeRequest;
import com.examguard.candidate.dto.ExamPaperResponse;
import com.examguard.candidate.dto.StartSessionResponse;
import com.examguard.candidate.dto.StartSessionResult;
import com.examguard.candidate.service.CandidateSessionService;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.error.ApiException;
import com.examguard.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
    public ResponseEntity<StartSessionResponse> startSession(@PathVariable UUID examId) {
        StartSessionResult result = sessionService.startOrResumeSession(examId, CurrentUser.id());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }

    @PostMapping("/sessions/{id}/ack-notice")
    public SessionSummaryDto ackNotice(
        @PathVariable UUID id,
        @Valid @RequestBody AckNoticeRequest request
    ) {
        return sessionService.ackNotice(id, CurrentUser.id(), request);
    }

    @GetMapping("/sessions/{id}/paper")
    public ExamPaperResponse getPaper(@PathVariable UUID id) {
        return sessionService.getPaper(id, CurrentUser.id());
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
