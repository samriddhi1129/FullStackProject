package com.examguard.admin.controller;

import com.examguard.admin.service.ExamService;
import com.examguard.common.dto.ExamDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.error.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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
    public ExamDto createExam() {
        throw ApiException.notImplemented("POST /api/exams");
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PagedResponse<ExamDto> listExams() {
        throw ApiException.notImplemented("GET /api/exams");
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ExamDto getExam(@PathVariable UUID id) {
        throw ApiException.notImplemented("GET /api/exams/" + id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ExamDto updateExam(@PathVariable UUID id) {
        throw ApiException.notImplemented("PUT /api/exams/" + id);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ExamDto updateExamStatus(@PathVariable UUID id) {
        throw ApiException.notImplemented("PUT /api/exams/" + id + "/status");
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteExam(@PathVariable UUID id) {
        throw ApiException.notImplemented("DELETE /api/exams/" + id);
    }
}
