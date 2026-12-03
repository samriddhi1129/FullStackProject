package com.examguard.admin.controller;

import com.examguard.admin.dto.AssignUserRequest;
import com.examguard.admin.dto.BulkAssignRequest;
import com.examguard.admin.service.AssignmentService;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.dto.AssignmentDto;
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
import org.springframework.web.bind.annotation.RequestParam;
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
    public AssignmentDto assignUser(
        @PathVariable UUID id,
        @Valid @RequestBody AssignUserRequest request
    ) {
        return assignmentService.assignUser(id, request);
    }

    @PostMapping("/bulk")
    public Map<String, Integer> bulkAssign(
        @PathVariable UUID id,
        @Valid @RequestBody BulkAssignRequest request
    ) {
        return assignmentService.bulkAssign(id, request);
    }

    @GetMapping
    public List<AssignmentDto> listAssignments(
        @PathVariable UUID id,
        @RequestParam(required = false) AssignmentRole assignmentRole
    ) {
        return assignmentService.listAssignments(id, assignmentRole);
    }

    @DeleteMapping("/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeAssignment(@PathVariable UUID id, @PathVariable UUID assignmentId) {
        assignmentService.removeAssignment(id, assignmentId);
    }
}
