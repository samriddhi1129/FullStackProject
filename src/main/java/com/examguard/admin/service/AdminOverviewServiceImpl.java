package com.examguard.admin.service;

import com.examguard.admin.domain.AuditLog;
import com.examguard.admin.dto.AuditLogDto;
import com.examguard.admin.dto.ExamOverviewDto;
import com.examguard.admin.repo.AuditLogRepository;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOverviewServiceImpl implements AdminOverviewService {

    private final ExamRepository examRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final FlagRepository flagRepository;
    private final AuditLogRepository auditLogRepository;

    public AdminOverviewServiceImpl(
        ExamRepository examRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamSessionRepository sessionRepository,
        FlagRepository flagRepository,
        AuditLogRepository auditLogRepository
    ) {
        this.examRepository = examRepository;
        this.assignmentRepository = assignmentRepository;
        this.sessionRepository = sessionRepository;
        this.flagRepository = flagRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public ExamOverviewDto getExamOverview(UUID examId) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + examId));

        long proctorCount = assignmentRepository.countByExamIdAndAssignmentRole(examId, AssignmentRole.PROCTOR);
        long candidateCount = assignmentRepository.countByExamIdAndAssignmentRole(examId, AssignmentRole.CANDIDATE);
        long sessionCount = sessionRepository.countByExamId(examId);
        long activeSessionCount = sessionRepository.countByExamIdAndStatus(examId, SessionStatus.ACTIVE);

        Map<String, Long> flagCounts = new LinkedHashMap<>();
        flagCounts.put(FlagStatus.OPEN.name(), flagRepository.countByExamIdAndStatus(examId, FlagStatus.OPEN));
        flagCounts.put(FlagStatus.IN_REVIEW.name(), flagRepository.countByExamIdAndStatus(examId, FlagStatus.IN_REVIEW));
        flagCounts.put(FlagStatus.CONFIRMED.name(), flagRepository.countByExamIdAndStatus(examId, FlagStatus.CONFIRMED));
        flagCounts.put(FlagStatus.DISMISSED.name(), flagRepository.countByExamIdAndStatus(examId, FlagStatus.DISMISSED));

        Map<String, Long> severityCounts = new LinkedHashMap<>();
        severityCounts.put(Severity.LOW.name(), flagRepository.countByExamIdAndSeverity(examId, Severity.LOW));
        severityCounts.put(Severity.MEDIUM.name(), flagRepository.countByExamIdAndSeverity(examId, Severity.MEDIUM));
        severityCounts.put(Severity.HIGH.name(), flagRepository.countByExamIdAndSeverity(examId, Severity.HIGH));

        return new ExamOverviewDto(
            DtoMapper.toExamDto(exam),
            proctorCount,
            candidateCount,
            sessionCount,
            activeSessionCount,
            flagCounts,
            severityCounts
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<AuditLogDto> getAuditLog(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        Page<AuditLog> logs = auditLogRepository.findAllByOrderByAtDesc(pageable);
        return DtoMapper.toPagedResponse(logs.map(entry -> new AuditLogDto(
            entry.getAt(),
            entry.getActor(),
            entry.getAction(),
            entry.getTargetType(),
            entry.getTargetId(),
            entry.getDetail()
        )));
    }
}
