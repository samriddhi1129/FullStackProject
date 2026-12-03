package com.examguard.common.repo;

import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.ExamAssignment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamAssignmentRepository extends JpaRepository<ExamAssignment, UUID> {

    Optional<ExamAssignment> findByExamIdAndUserId(UUID examId, UUID userId);

    boolean existsByExamIdAndUserId(UUID examId, UUID userId);

    boolean existsByExamIdAndUserIdAndAssignmentRole(UUID examId, UUID userId, AssignmentRole assignmentRole);

    List<ExamAssignment> findByExamId(UUID examId);

    List<ExamAssignment> findByExamIdAndAssignmentRole(UUID examId, AssignmentRole assignmentRole);

    List<ExamAssignment> findByUserId(UUID userId);

    List<ExamAssignment> findByUserIdAndAssignmentRole(UUID userId, AssignmentRole assignmentRole);

    long countByExamIdAndAssignmentRole(UUID examId, AssignmentRole assignmentRole);

    void deleteByExamId(UUID examId);
}
