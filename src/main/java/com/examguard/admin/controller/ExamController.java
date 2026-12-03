package com.examguard.admin.controller;

import com.examguard.admin.dto.ExamRequest;
import com.examguard.admin.dto.UpdateExamStatusRequest;
import com.examguard.admin.service.ExamService;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.dto.ExamDto;
import com.examguard.common.dto.PagedResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/exams")
public class ExamController {

    private final ExamService examService;

    public ExamController(ExamService examService) {
        this.examService = examService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ExamDto createExam(@Valid @RequestBody ExamRequest request) {
        return examService.createExam(request);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PagedResponse<ExamDto> listExams(
        @RequestParam(required = false) ExamStatus status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return examService.listExams(status, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ExamDto getExam(@PathVariable UUID id) {
        return examService.getExam(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ExamDto updateExam(@PathVariable UUID id, @Valid @RequestBody ExamRequest request) {
        return examService.updateExam(id, request);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ExamDto updateExamStatus(
        @PathVariable UUID id,
        @Valid @RequestBody UpdateExamStatusRequest request
    ) {
        return examService.updateExamStatus(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteExam(@PathVariable UUID id) {
        examService.deleteExam(id);
    }
}
