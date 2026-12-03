package com.examguard.proctor.controller;

import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.ReviewDto;
import com.examguard.proctor.dto.AddFlagNoteRequest;
import com.examguard.proctor.dto.FlagDetailDto;
import com.examguard.proctor.dto.FlagReviewResponseDto;
import com.examguard.proctor.dto.ReviewFlagRequest;
import com.examguard.proctor.service.FlagReviewService;
import com.examguard.proctor.service.ProctorQueryService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    public FlagDetailDto getFlagDetail(@PathVariable UUID flagId) {
        return flagReviewService.getFlagDetail(flagId);
    }

    @PatchMapping("/flags/{flagId}/review")
    public FlagReviewResponseDto reviewFlag(
        @PathVariable UUID flagId,
        @Valid @RequestBody ReviewFlagRequest request
    ) {
        return flagReviewService.reviewFlag(flagId, request);
    }

    @PostMapping("/flags/{flagId}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto addNote(
        @PathVariable UUID flagId,
        @Valid @RequestBody AddFlagNoteRequest request
    ) {
        return flagReviewService.addNote(flagId, request);
    }

    @GetMapping("/flags/{flagId}/reviews")
    public List<ReviewDto> listReviews(@PathVariable UUID flagId) {
        return flagReviewService.listReviews(flagId);
    }

    @GetMapping(value = "/exams/{examId}/export/flags.csv", produces = "text/csv")
    public ResponseEntity<String> exportFlagsCsv(@PathVariable UUID examId) {
        String csv = proctorQueryService.exportFlagsCsv(examId);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flags-" + examId + ".csv\"")
            .body(csv);
    }
}
