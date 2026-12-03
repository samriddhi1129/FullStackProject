package com.examguard.admin.service;

import com.examguard.admin.dto.ExamRequest;
import com.examguard.admin.dto.UpdateExamStatusRequest;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.ExamDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.error.ApiError;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.ConflictException;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.event.SessionChangedEvent;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.security.AccessGuard;
import com.examguard.common.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExamServiceImpl implements ExamService {

    private final ExamRepository examRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final AccessGuard accessGuard;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditService auditService;

    public ExamServiceImpl(
        ExamRepository examRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamSessionRepository sessionRepository,
        AccessGuard accessGuard,
        ApplicationEventPublisher eventPublisher,
        AuditService auditService
    ) {
        this.examRepository = examRepository;
        this.assignmentRepository = assignmentRepository;
        this.sessionRepository = sessionRepository;
        this.accessGuard = accessGuard;
        this.eventPublisher = eventPublisher;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public ExamDto createExam(ExamRequest request) {
        validateTimeWindow(request);
        Exam exam = new Exam();
        exam.setTitle(request.title().trim());
        exam.setDescription(request.description());
        exam.setStartsAt(request.startsAt());
        exam.setEndsAt(request.endsAt());
        exam.setDurationMinutes(request.durationMinutes());
        exam.setNoticeText(request.noticeText());
        exam.setNoticeVersion(1);
        exam.setStatus(ExamStatus.DRAFT);
        exam.setCreatedBy(CurrentUser.id());
        exam.setCreatedAt(Instant.now());

        Exam saved = examRepository.save(exam);
        auditService.record(
            "EXAM_CREATED", "EXAM", saved.getId().toString(),
            "Created exam '" + saved.getTitle() + "'");
        return DtoMapper.toExamDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<ExamDto> listExams(ExamStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Exam> result;
        if (CurrentUser.isAdmin()) {
            result = status == null
                ? examRepository.findAll(pageable)
                : examRepository.findByStatus(status, pageable);
        } else {
            List<UUID> assignedExamIds = assignmentRepository.findByUserId(CurrentUser.id()).stream()
                .map(ExamAssignment::getExamId)
                .distinct()
                .toList();
            if (assignedExamIds.isEmpty()) {
                return new PagedResponse<>(List.of(), safePage, safeSize, 0);
            }
            result = status == null
                ? examRepository.findByIdIn(assignedExamIds, pageable)
                : examRepository.findByIdInAndStatus(assignedExamIds, status, pageable);
        }

        return DtoMapper.toPagedResponse(result.map(DtoMapper::toExamDto));
    }

    @Override
    @Transactional(readOnly = true)
    public ExamDto getExam(UUID id) {
        Exam exam = findExamOrThrow(id);
        accessGuard.assertCanViewExam(CurrentUser.id(), id);
        return DtoMapper.toExamDto(exam);
    }

    @Override
    @Transactional
    public ExamDto updateExam(UUID id, ExamRequest request) {
        validateTimeWindow(request);
        Exam exam = findExamOrThrow(id);
        if (exam.getStatus() == ExamStatus.ENDED) {
            throw new ConflictException("Ended exams cannot be updated");
        }

        exam.setTitle(request.title().trim());
        exam.setDescription(request.description());
        exam.setStartsAt(request.startsAt());
        exam.setEndsAt(request.endsAt());
        exam.setDurationMinutes(request.durationMinutes());

        if (!Objects.equals(exam.getNoticeText(), request.noticeText())) {
            exam.setNoticeText(request.noticeText());
            exam.setNoticeVersion(exam.getNoticeVersion() + 1);
        }

        Exam saved = examRepository.save(exam);
        auditService.record(
            "EXAM_UPDATED", "EXAM", saved.getId().toString(),
            "Updated exam '" + saved.getTitle() + "' (noticeVersion=" + saved.getNoticeVersion() + ")");
        return DtoMapper.toExamDto(saved);
    }

    @Override
    @Transactional
    public ExamDto updateExamStatus(UUID id, UpdateExamStatusRequest request) {
        Exam exam = findExamOrThrow(id);
        ExamStatus current = exam.getStatus();
        ExamStatus target = request.status();

        if (current == ExamStatus.DRAFT && target == ExamStatus.ACTIVE) {
            long proctors = assignmentRepository.countByExamIdAndAssignmentRole(id, AssignmentRole.PROCTOR);
            long candidates = assignmentRepository.countByExamIdAndAssignmentRole(id, AssignmentRole.CANDIDATE);
            if (proctors < 1 || candidates < 1) {
                throw new ConflictException(
                    "Exam activation requires at least 1 proctor and 1 candidate assigned");
            }
            exam.setStatus(ExamStatus.ACTIVE);
            Exam saved = examRepository.save(exam);
            auditService.record(
                "EXAM_STATUS_CHANGED", "EXAM", saved.getId().toString(),
                "Status changed DRAFT -> ACTIVE");
            return DtoMapper.toExamDto(saved);
        }

        if (current == ExamStatus.ACTIVE && target == ExamStatus.ENDED) {
            exam.setStatus(ExamStatus.ENDED);
            Exam saved = examRepository.save(exam);

            Instant now = Instant.now();
            List<ExamSession> openSessions = sessionRepository.findByExamIdAndStatusIn(
                id, List.of(SessionStatus.CREATED, SessionStatus.ACTIVE));
            if (!openSessions.isEmpty()) {
                for (ExamSession session : openSessions) {
                    session.setStatus(
                        session.getStatus() == SessionStatus.ACTIVE
                            ? SessionStatus.ENDED
                            : SessionStatus.ABANDONED);
                    if (session.getEndedAt() == null) {
                        session.setEndedAt(now);
                    }
                }
                sessionRepository.saveAll(openSessions);
                for (ExamSession session : openSessions) {
                    eventPublisher.publishEvent(new SessionChangedEvent(session.getId(), id));
                }
            }
            auditService.record(
                "EXAM_STATUS_CHANGED", "EXAM", saved.getId().toString(),
                "Status changed ACTIVE -> ENDED (closed " + openSessions.size() + " open sessions)");
            return DtoMapper.toExamDto(saved);
        }

        throw new ConflictException("Invalid exam status transition from " + current + " to " + target);
    }

    @Override
    @Transactional
    public void deleteExam(UUID id) {
        Exam exam = findExamOrThrow(id);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw new ConflictException("Only DRAFT exams can be deleted");
        }
        if (sessionRepository.existsByExamId(id)) {
            throw new ConflictException("Cannot delete exam that already has sessions");
        }
        assignmentRepository.deleteByExamId(id);
        examRepository.delete(exam);
        auditService.record(
            "EXAM_DELETED", "EXAM", id.toString(),
            "Deleted draft exam '" + exam.getTitle() + "'");
    }

    private Exam findExamOrThrow(UUID id) {
        return examRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + id));
    }

    private void validateTimeWindow(ExamRequest request) {
        if (request.startsAt() != null && request.endsAt() != null
            && !request.endsAt().isAfter(request.startsAt())) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "Validation failed",
                List.of(new ApiError.FieldIssue("endsAt", "endsAt must be after startsAt")));
        }
    }
}
