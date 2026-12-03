package com.examguard.admin.service;

import com.examguard.admin.dto.AssignUserRequest;
import com.examguard.admin.dto.BulkAssignRequest;
import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.Role;
import com.examguard.common.dto.AssignmentDto;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.error.ConflictException;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssignmentServiceImpl implements AssignmentService {

    private final ExamRepository examRepository;
    private final AppUserRepository userRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final AuditService auditService;

    public AssignmentServiceImpl(
        ExamRepository examRepository,
        AppUserRepository userRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamSessionRepository sessionRepository,
        AuditService auditService
    ) {
        this.examRepository = examRepository;
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
        this.sessionRepository = sessionRepository;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public AssignmentDto assignUser(UUID examId, AssignUserRequest request) {
        Exam exam = findExamOrThrow(examId);
        assertExamEditable(exam);

        AppUser user = userRepository.findById(request.userId())
            .orElseThrow(() -> new NotFoundException("User not found: " + request.userId()));

        if (!roleMatches(user.getRole(), request.assignmentRole())) {
            throw new ConflictException(
                "User role " + user.getRole() + " does not match assignmentRole " + request.assignmentRole());
        }

        if (assignmentRepository.existsByExamIdAndUserId(examId, user.getId())) {
            throw new ConflictException("User is already assigned to this exam");
        }

        ExamAssignment assignment = new ExamAssignment(
            examId, user.getId(), request.assignmentRole(), Instant.now());
        ExamAssignment saved = assignmentRepository.save(assignment);
        auditService.record(
            "ASSIGNMENT_ADDED", "ASSIGNMENT", saved.getId().toString(),
            "Assigned " + user.getUsername() + " as " + request.assignmentRole() + " to exam " + examId);
        return DtoMapper.toAssignmentDto(saved, user);
    }

    @Override
    @Transactional
    public Map<String, Integer> bulkAssign(UUID examId, BulkAssignRequest request) {
        Exam exam = findExamOrThrow(examId);
        assertExamEditable(exam);

        if (request.userIds().isEmpty()) {
            return Map.of("created", 0, "skipped", 0);
        }

        Map<UUID, AppUser> usersById = userRepository.findAllByIdIn(request.userIds()).stream()
            .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        Set<UUID> existingUserIds = new HashSet<>();
        for (ExamAssignment existing : assignmentRepository.findByExamId(examId)) {
            existingUserIds.add(existing.getUserId());
        }

        List<ExamAssignment> toSave = new ArrayList<>();
        Instant now = Instant.now();
        int created = 0;
        int skipped = 0;

        for (UUID userId : request.userIds()) {
            if (userId == null) {
                skipped++;
                continue;
            }
            AppUser user = usersById.get(userId);
            if (user == null
                || !roleMatches(user.getRole(), request.assignmentRole())
                || existingUserIds.contains(userId)) {
                skipped++;
                continue;
            }
            existingUserIds.add(userId);
            toSave.add(new ExamAssignment(examId, userId, request.assignmentRole(), now));
            created++;
        }

        if (!toSave.isEmpty()) {
            assignmentRepository.saveAll(toSave);
        }
        auditService.record(
            "ASSIGNMENT_BULK_ADDED", "EXAM", examId.toString(),
            "Bulk assigned " + created + " users as " + request.assignmentRole() + " (skipped " + skipped + ")");
        return Map.of("created", created, "skipped", skipped);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssignmentDto> listAssignments(UUID examId, AssignmentRole assignmentRole) {
        findExamOrThrow(examId);

        List<ExamAssignment> assignments = assignmentRole == null
            ? assignmentRepository.findByExamId(examId)
            : assignmentRepository.findByExamIdAndAssignmentRole(examId, assignmentRole);

        if (assignments.isEmpty()) {
            return List.of();
        }

        List<UUID> userIds = assignments.stream().map(ExamAssignment::getUserId).distinct().toList();
        Map<UUID, AppUser> usersById = userRepository.findAllByIdIn(userIds).stream()
            .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        return assignments.stream()
            .sorted(Comparator.comparing(ExamAssignment::getCreatedAt))
            .map(a -> DtoMapper.toAssignmentDto(a, usersById.get(a.getUserId())))
            .toList();
    }

    @Override
    @Transactional
    public void removeAssignment(UUID examId, UUID assignmentId) {
        Exam exam = findExamOrThrow(examId);
        assertExamEditable(exam);

        ExamAssignment assignment = assignmentRepository.findById(assignmentId)
            .filter(a -> a.getExamId().equals(examId))
            .orElseThrow(() -> new NotFoundException("Assignment not found: " + assignmentId));

        if (assignment.getAssignmentRole() == AssignmentRole.CANDIDATE
            && sessionRepository.existsByExamIdAndCandidateId(examId, assignment.getUserId())) {
            throw new ConflictException("Cannot remove assignment: candidate already has a session");
        }

        assignmentRepository.delete(assignment);
        auditService.record(
            "ASSIGNMENT_REMOVED", "ASSIGNMENT", assignmentId.toString(),
            "Removed " + assignment.getAssignmentRole() + " assignment for user "
                + assignment.getUserId() + " on exam " + examId);
    }

    private Exam findExamOrThrow(UUID examId) {
        return examRepository.findById(examId)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + examId));
    }

    private static void assertExamEditable(Exam exam) {
        if (exam.getStatus() == ExamStatus.ENDED) {
            throw new ConflictException("Cannot modify assignments for an ended exam");
        }
    }

    private static boolean roleMatches(Role userRole, AssignmentRole assignmentRole) {
        return (userRole == Role.PROCTOR && assignmentRole == AssignmentRole.PROCTOR)
            || (userRole == Role.CANDIDATE && assignmentRole == AssignmentRole.CANDIDATE);
    }
}
