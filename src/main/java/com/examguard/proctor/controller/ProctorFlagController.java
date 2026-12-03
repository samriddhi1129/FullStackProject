package com.examguard.proctor.controller;

import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.ReviewDto;
import com.examguard.common.error.ApiException;
import com.examguard.proctor.service.FlagReviewService;
import com.examguard.proctor.service.ProctorQueryService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('PROCTOR', 'ADMIN')")
public class ProctorFlagController {

    private final ProctorQueryService proctorQueryService;
    private final FlagReviewService flagReviewService;

    public ProctorFlagController(ProctorQueryService proctorQueryService, FlagReviewService flagReviewService) {
        this.proctorQueryService = proctorQueryService;
        this.flagReviewService = flagReviewService;
    }

    @GetMapping("/exams/{examId}/flags")
    public PagedResponse<FlagDto> listExamFlags(
        @PathVariable UUID examId,
        @RequestParam(required = false) FlagStatus status,
        @RequestParam(required = false) Severity severity,
        @RequestParam(required = false) UUID sessionId,
        @RequestParam(defaultValue = "createdAt,desc") String sort,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return proctorQueryService.listExamFlags(examId, status, severity, sessionId, sort, page, size);
    }

    @GetMapping("/flags/{flagId}")
    public Map<String, Object> getFlagDetail(@PathVariable UUID flagId) {
        throw ApiException.notImplemented("GET /api/flags/" + flagId);
    }

    @PatchMapping("/flags/{flagId}/review")
    public Map<String, Object> reviewFlag(@PathVariable UUID flagId) {
        throw ApiException.notImplemented("PATCH /api/flags/" + flagId + "/review");
    }

    @PostMapping("/flags/{flagId}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto addNote(@PathVariable UUID flagId) {
        throw ApiException.notImplemented("POST /api/flags/" + flagId + "/notes");
    }

    @GetMapping("/flags/{flagId}/reviews")
    public List<ReviewDto> listReviews(@PathVariable UUID flagId) {
        throw ApiException.notImplemented("GET /api/flags/" + flagId + "/reviews");
    }

    @GetMapping(value = "/exams/{examId}/export/flags.csv", produces = "text/csv")
    public String exportFlagsCsv(@PathVariable UUID examId) {
        throw ApiException.notImplemented("GET /api/exams/" + examId + "/export/flags.csv");
    }
}
