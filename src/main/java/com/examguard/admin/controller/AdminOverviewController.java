package com.examguard.admin.controller;

import com.examguard.admin.dto.AuditLogDto;
import com.examguard.admin.dto.ExamOverviewDto;
import com.examguard.admin.service.AdminOverviewService;
import com.examguard.common.dto.PagedResponse;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOverviewController {

    private final AdminOverviewService overviewService;

    public AdminOverviewController(AdminOverviewService overviewService) {
        this.overviewService = overviewService;
    }

    @GetMapping("/exams/{id}/overview")
    public ExamOverviewDto getExamOverview(@PathVariable UUID id) {
        return overviewService.getExamOverview(id);
    }

    @GetMapping("/audit")
    public PagedResponse<AuditLogDto> getAuditLog(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return overviewService.getAuditLog(page, size);
    }
}
