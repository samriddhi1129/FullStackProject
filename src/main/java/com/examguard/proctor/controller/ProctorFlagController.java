package com.examguard.proctor.controller;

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
    public PagedResponse<FlagDto> listExamFlags(@PathVariable UUID examId) {
        throw ApiException.notImplemented("GET /api/exams/" + examId + "/flags");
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
