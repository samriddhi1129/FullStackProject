package com.examguard.common.security;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Role;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.ForbiddenException;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AccessGuard {

    private final AppUserRepository userRepository;
    private final ExamAssignmentRepository assignmentRepository;

    public AccessGuard(AppUserRepository userRepository, ExamAssignmentRepository assignmentRepository) {
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
    }

    public void assertAssigned(UUID userId, UUID examId, AssignmentRole assignmentRole) {
        if (!isAssigned(userId, examId, assignmentRole)) {
            throw new ForbiddenException(ErrorCode.NOT_ASSIGNED, "User is not assigned to this exam");
        }
    }

    public boolean isAssigned(UUID userId, UUID examId, AssignmentRole assignmentRole) {
        if (userId == null || examId == null || assignmentRole == null) {
            return false;
        }
        AppUser user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return false;
        }
        if (user.getRole() == Role.ADMIN && assignmentRole == AssignmentRole.PROCTOR) {
            return true;
        }
        return assignmentRepository.existsByExamIdAndUserIdAndAssignmentRole(examId, userId, assignmentRole);
    }

    public void assertCanViewExam(UUID userId, UUID examId) {
        AppUser user = userRepository.findById(userId)
            .orElseThrow(() -> new ForbiddenException(ErrorCode.NOT_ASSIGNED, "User is not assigned to this exam"));
        if (user.getRole() == Role.ADMIN) {
            return;
        }
        if (!assignmentRepository.existsByExamIdAndUserId(examId, userId)) {
            throw new ForbiddenException(ErrorCode.NOT_ASSIGNED, "User is not assigned to this exam");
        }
    }
}
