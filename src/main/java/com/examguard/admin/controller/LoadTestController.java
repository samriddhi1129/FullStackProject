package com.examguard.admin.controller;

import com.examguard.admin.dto.LoadTestSeedRequest;
import com.examguard.admin.dto.LoadTestSeedResponse;
import com.examguard.admin.service.LoadTestService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    public LoadTestSeedResponse seedLoadTest(@Valid @RequestBody(required = false) LoadTestSeedRequest request) {
        LoadTestSeedRequest effective = request == null ? new LoadTestSeedRequest(null, null, null) : request;
        return loadTestService.seedLoadTest(effective);
    }

    @DeleteMapping("/{examId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cleanupLoadTest(@PathVariable UUID examId) {
        loadTestService.cleanupLoadTest(examId);
    }

    @GetMapping("/results")
    public List<Map<String, Object>> listResults() {
        return loadTestService.listResults();
    }

    @GetMapping("/results/{id}")
    public Map<String, Object> getResult(@PathVariable String id) {
        return loadTestService.getResult(id);
    }
}
