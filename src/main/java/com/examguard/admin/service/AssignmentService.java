package com.examguard.admin.service;

import com.examguard.admin.dto.AssignUserRequest;
import com.examguard.admin.dto.BulkAssignRequest;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.dto.AssignmentDto;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AssignmentService {

    AssignmentDto assignUser(UUID examId, AssignUserRequest request);

    Map<String, Integer> bulkAssign(UUID examId, BulkAssignRequest request);

    List<AssignmentDto> listAssignments(UUID examId, AssignmentRole assignmentRole);

    void removeAssignment(UUID examId, UUID assignmentId);
}
