package com.examguard.admin.controller;

import com.examguard.admin.service.AssignmentService;
import com.examguard.common.dto.AssignmentDto;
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
@RequestMapping("/api/exams/{id}/assignments")
@PreAuthorize("hasRole('ADMIN')")
public class AssignmentController {

    private final AssignmentService assignmentService;

    public AssignmentController(AssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentDto assignUser(@PathVariable UUID id) {
        throw ApiException.notImplemented("POST /api/exams/" + id + "/assignments");
    }

    @PostMapping("/bulk")
    public Map<String, Integer> bulkAssign(@PathVariable UUID id) {
        throw ApiException.notImplemented("POST /api/exams/" + id + "/assignments/bulk");
    }

    @GetMapping
    public List<AssignmentDto> listAssignments(@PathVariable UUID id) {
        throw ApiException.notImplemented("GET /api/exams/" + id + "/assignments");
    }

    @DeleteMapping("/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeAssignment(@PathVariable UUID id, @PathVariable UUID assignmentId) {
        throw ApiException.notImplemented("DELETE /api/exams/" + id + "/assignments/" + assignmentId);
    }
}
