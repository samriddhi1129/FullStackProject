package com.examguard.admin.controller;

import com.examguard.admin.service.AdminOverviewService;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.error.ApiException;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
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
    public Map<String, Object> getExamOverview(@PathVariable UUID id) {
        throw ApiException.notImplemented("GET /api/admin/exams/" + id + "/overview");
    }

    @GetMapping("/audit")
    public PagedResponse<Map<String, Object>> getAuditLog() {
        throw ApiException.notImplemented("GET /api/admin/audit");
    }
}
