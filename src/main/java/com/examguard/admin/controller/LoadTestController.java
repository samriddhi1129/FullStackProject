package com.examguard.admin.controller;

import com.examguard.admin.service.LoadTestService;
import com.examguard.common.error.ApiException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/loadtest")
@PreAuthorize("hasRole('ADMIN')")
public class LoadTestController {

    private final LoadTestService loadTestService;

    public LoadTestController(LoadTestService loadTestService) {
        this.loadTestService = loadTestService;
    }

    @PostMapping("/seed")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> seedLoadTest() {
        throw ApiException.notImplemented("POST /api/admin/loadtest/seed");
    }

    @DeleteMapping("/{examId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cleanupLoadTest(@PathVariable UUID examId) {
        throw ApiException.notImplemented("DELETE /api/admin/loadtest/" + examId);
    }

    @GetMapping("/results")
    public List<Map<String, Object>> listResults() {
        throw ApiException.notImplemented("GET /api/admin/loadtest/results");
    }

    @GetMapping("/results/{id}")
    public Map<String, Object> getResult(@PathVariable String id) {
        throw ApiException.notImplemented("GET /api/admin/loadtest/results/" + id);
    }
}
