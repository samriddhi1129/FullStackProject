package com.examguard.proctor.service;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Review;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.security.AccessGuard;
import com.examguard.common.security.CurrentUser;
import com.examguard.proctor.dto.ProctorExamSummaryDto;
import com.examguard.proctor.repo.ProctorFlagRepository;
import com.examguard.proctor.repo.ProctorSessionRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProctorQueryServiceImpl implements ProctorQueryService {

    private static final int MAX_PAGE_SIZE = 200;

    private static final Map<String, String> SESSION_SORT_FIELDS = Map.of(
        "risk", "riskScore",
        "riskScore", "riskScore",
        "startedAt", "startedAt",
        "lastSignalAt", "lastSignalAt",
        "endedAt", "endedAt",
        "signalCount", "signalCount",
        "flagCount", "flagCount"
    );

    private static final Map<String, String> FLAG_SORT_FIELDS = Map.of(
        "createdAt", "createdAt",
        "score", "score",
        "lastSignalAt", "lastSignalAt",
        "updatedAt", "updatedAt",
        "firstSignalAt", "firstSignalAt"
    );

    private final ExamRepository examRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final FlagRepository flagRepository;
    private final ReviewRepository reviewRepository;
    private final AppUserRepository userRepository;
    private final ProctorSessionRepository proctorSessionRepository;
    private final ProctorFlagRepository proctorFlagRepository;
    private final AccessGuard accessGuard;

    public ProctorQueryServiceImpl(
        ExamRepository examRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamSessionRepository sessionRepository,
        FlagRepository flagRepository,
        ReviewRepository reviewRepository,
        AppUserRepository userRepository,
        ProctorSessionRepository proctorSessionRepository,
        ProctorFlagRepository proctorFlagRepository,
        AccessGuard accessGuard
    ) {
        this.examRepository = examRepository;
        this.assignmentRepository = assignmentRepository;
        this.sessionRepository = sessionRepository;
        this.flagRepository = flagRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.proctorSessionRepository = proctorSessionRepository;
        this.proctorFlagRepository = proctorFlagRepository;
        this.accessGuard = accessGuard;
    }

    @Override
    public List<ProctorExamSummaryDto> listProctorExams() {
        List<Exam> exams;
        if (CurrentUser.isAdmin()) {
            exams = examRepository.findAll(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
        } else {
            List<UUID> examIds = assignmentRepository
                .findByUserIdAndAssignmentRole(CurrentUser.id(), AssignmentRole.PROCTOR)
                .stream()
                .map(ExamAssignment::getExamId)
                .toList();
            if (examIds.isEmpty()) {
                return List.of();
            }
            exams = new ArrayList<>(examRepository.findAllById(examIds));
            exams.sort(Comparator.comparing(Exam::getCreatedAt).reversed().thenComparing(Exam::getId));
        }

        if (exams.isEmpty()) {
            return List.of();
        }

        List<UUID> examIds = exams.stream().map(Exam::getId).toList();
        Map<UUID, long[]> sessionCounts = aggregateSessionCounts(examIds);
        Map<UUID, long[]> flagCounts = aggregateFlagCounts(examIds);

        List<ProctorExamSummaryDto> result = new ArrayList<>(exams.size());
        for (Exam exam : exams) {
            long[] sc = sessionCounts.getOrDefault(exam.getId(), new long[2]);
            long[] fc = flagCounts.getOrDefault(exam.getId(), new long[2]);
            result.add(new ProctorExamSummaryDto(
                DtoMapper.toExamDto(exam),
                sc[0],
                sc[1],
                fc[0],
                fc[1]
            ));
        }
        return result;
    }

    @Override
    public PagedResponse<SessionSummaryDto> listExamSessions(
        UUID examId,
        SessionStatus status,
        Integer minRisk,
        String q,
        String sort,
        int page,
        int size
    ) {
        if (!examRepository.existsById(examId)) {
            throw new NotFoundException("Exam not found: " + examId);
        }
        accessGuard.assertAssigned(CurrentUser.id(), examId, AssignmentRole.PROCTOR);

        Pageable pageable = buildPageable(page, size, sort, "risk,desc", SESSION_SORT_FIELDS);

        Specification<ExamSession> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("examId"), examId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (minRisk != null) {
                predicates.add(cb.ge(root.get("riskScore"), minRisk));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                Subquery<UUID> userSub = query.subquery(UUID.class);
                Root<AppUser> userRoot = userSub.from(AppUser.class);
                userSub.select(userRoot.get("id")).where(
                    cb.or(
                        cb.like(cb.lower(userRoot.get("username")), pattern),
                        cb.like(cb.lower(userRoot.get("displayName")), pattern)
                    )
                );
                predicates.add(root.get("candidateId").in(userSub));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<ExamSession> sessionPage = proctorSessionRepository.findAll(spec, pageable);
        List<ExamSession> sessions = sessionPage.getContent();
        if (sessions.isEmpty()) {
            return new PagedResponse<>(List.of(), sessionPage.getNumber(), sessionPage.getSize(), sessionPage.getTotalElements());
        }

        Set<UUID> candidateIds = sessions.stream().map(ExamSession::getCandidateId).collect(Collectors.toSet());
        Map<UUID, AppUser> usersById = userRepository.findAllByIdIn(candidateIds).stream()
            .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        List<UUID> sessionIds = sessions.stream().map(ExamSession::getId).toList();
        Map<UUID, Severity> maxSeverityBySession = computeMaxSeverities(sessionIds);

        List<SessionSummaryDto> items = sessions.stream()
            .map(s -> DtoMapper.toSessionSummaryDto(
                s,
                usersById.get(s.getCandidateId()),
                maxSeverityBySession.getOrDefault(s.getId(), Severity.NONE),
                false
            ))
            .toList();

        return new PagedResponse<>(items, sessionPage.getNumber(), sessionPage.getSize(), sessionPage.getTotalElements());
    }

    @Override
    public SessionSummaryDto getProctorSession(UUID sessionId) {
        ExamSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
        accessGuard.assertAssigned(CurrentUser.id(), session.getExamId(), AssignmentRole.PROCTOR);

        AppUser candidate = userRepository.findById(session.getCandidateId()).orElse(null);
        Severity maxSeverity = computeMaxSeverities(List.of(session.getId()))
            .getOrDefault(session.getId(), Severity.NONE);
        return DtoMapper.toSessionSummaryDto(session, candidate, maxSeverity, false);
    }

    @Override
    public PagedResponse<FlagDto> listExamFlags(
        UUID examId,
        FlagStatus status,
        Severity severity,
        UUID sessionId,
        String sort,
        int page,
        int size
    ) {
        if (!examRepository.existsById(examId)) {
            throw new NotFoundException("Exam not found: " + examId);
        }
        accessGuard.assertAssigned(CurrentUser.id(), examId, AssignmentRole.PROCTOR);

        Pageable pageable = buildPageable(page, size, sort, "createdAt,desc", FLAG_SORT_FIELDS);

        Specification<Flag> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("examId"), examId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (severity != null) {
                predicates.add(cb.equal(root.get("severity"), severity));
            }
            if (sessionId != null) {
                predicates.add(cb.equal(root.get("sessionId"), sessionId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Flag> flagPage = proctorFlagRepository.findAll(spec, pageable);
        List<Flag> flags = flagPage.getContent();
        if (flags.isEmpty()) {
            return new PagedResponse<>(List.of(), flagPage.getNumber(), flagPage.getSize(), flagPage.getTotalElements());
        }

        Set<UUID> sessionIds = flags.stream().map(Flag::getSessionId).collect(Collectors.toSet());
        Map<UUID, ExamSession> sessionsById = sessionRepository.findAllById(sessionIds).stream()
            .collect(Collectors.toMap(ExamSession::getId, Function.identity()));

        Set<UUID> candidateIds = sessionsById.values().stream()
            .map(ExamSession::getCandidateId)
            .collect(Collectors.toSet());
        Map<UUID, AppUser> usersById = candidateIds.isEmpty()
            ? Map.of()
            : userRepository.findAllByIdIn(candidateIds).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        List<FlagDto> items = flags.stream()
            .map(flag -> {
                ExamSession session = sessionsById.get(flag.getSessionId());
                AppUser candidate = session == null ? null : usersById.get(session.getCandidateId());
                return DtoMapper.toFlagDto(flag, candidate);
            })
            .toList();

        return new PagedResponse<>(items, flagPage.getNumber(), flagPage.getSize(), flagPage.getTotalElements());
    }

    @Override
    public String exportFlagsCsv(UUID examId) {
        if (!examRepository.existsById(examId)) {
            throw new NotFoundException("Exam not found: " + examId);
        }
        accessGuard.assertAssigned(CurrentUser.id(), examId, AssignmentRole.PROCTOR);

        List<Flag> flags = new ArrayList<>(flagRepository.findByExamId(examId));
        flags.sort(Comparator.comparing(Flag::getFirstSignalAt).thenComparing(Flag::getId));

        StringBuilder csv = new StringBuilder();
        csv.append("flagId,candidate,severity,score,ruleId,status,firstSignalAt,lastSignalAt,reviewNote\n");

        if (flags.isEmpty()) {
            return csv.toString();
        }

        Set<UUID> sessionIds = flags.stream().map(Flag::getSessionId).collect(Collectors.toSet());
        Map<UUID, ExamSession> sessionsById = sessionRepository.findAllById(sessionIds).stream()
            .collect(Collectors.toMap(ExamSession::getId, Function.identity()));

        Set<UUID> candidateIds = sessionsById.values().stream()
            .map(ExamSession::getCandidateId)
            .collect(Collectors.toSet());
        Map<UUID, AppUser> usersById = candidateIds.isEmpty()
            ? Map.of()
            : userRepository.findAllByIdIn(candidateIds).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        List<UUID> flagIds = flags.stream().map(Flag::getId).toList();
        Map<UUID, Review> latestReviewByFlag = new HashMap<>();
        for (Review review : reviewRepository.findByFlagIdInOrderByCreatedAtAsc(flagIds)) {
            latestReviewByFlag.put(review.getFlagId(), review);
        }

        for (Flag flag : flags) {
            ExamSession session = sessionsById.get(flag.getSessionId());
            AppUser candidate = session == null ? null : usersById.get(session.getCandidateId());
            Review latestReview = latestReviewByFlag.get(flag.getId());

            csv.append(escapeCsv(flag.getId().toString())).append(',')
                .append(escapeCsv(candidate != null ? candidate.getUsername() : "")).append(',')
                .append(escapeCsv(flag.getSeverity().name())).append(',')
                .append(flag.getScore()).append(',')
                .append(escapeCsv(flag.getRuleId())).append(',')
                .append(escapeCsv(flag.getStatus().name())).append(',')
                .append(escapeCsv(flag.getFirstSignalAt().toString())).append(',')
                .append(escapeCsv(flag.getLastSignalAt().toString())).append(',')
                .append(escapeCsv(latestReview != null && latestReview.getNote() != null ? latestReview.getNote() : ""))
                .append('\n');
        }
        return csv.toString();
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0
            || value.indexOf('"') >= 0
            || value.indexOf('\n') >= 0
            || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private Map<UUID, long[]> aggregateSessionCounts(Collection<UUID> examIds) {
        Map<UUID, long[]> counts = new HashMap<>();
        for (Object[] row : proctorSessionRepository.countByExamIdsGroupedByStatus(examIds)) {
            UUID examId = (UUID) row[0];
            SessionStatus status = (SessionStatus) row[1];
            long count = ((Number) row[2]).longValue();
            long[] arr = counts.computeIfAbsent(examId, ignored -> new long[2]);
            arr[0] += count;
            if (status == SessionStatus.ACTIVE) {
                arr[1] += count;
            }
        }
        return counts;
    }

    private Map<UUID, long[]> aggregateFlagCounts(Collection<UUID> examIds) {
        Map<UUID, long[]> counts = new HashMap<>();
        for (Object[] row : proctorFlagRepository.countByExamIdsGroupedByStatusAndSeverity(examIds)) {
            UUID examId = (UUID) row[0];
            FlagStatus status = (FlagStatus) row[1];
            Severity severity = (Severity) row[2];
            long count = ((Number) row[3]).longValue();
            if (status == FlagStatus.OPEN) {
                long[] arr = counts.computeIfAbsent(examId, ignored -> new long[2]);
                arr[0] += count;
                if (severity == Severity.HIGH) {
                    arr[1] += count;
                }
            }
        }
        return counts;
    }

    private Map<UUID, Severity> computeMaxSeverities(Collection<UUID> sessionIds) {
        if (sessionIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Severity> maxBySession = new HashMap<>();
        for (Object[] row : proctorFlagRepository.findDistinctSessionSeverities(sessionIds)) {
            UUID sessionId = (UUID) row[0];
            Severity severity = (Severity) row[1];
            if (severity != null) {
                maxBySession.merge(sessionId, severity, (a, b) -> a.ordinal() >= b.ordinal() ? a : b);
            }
        }
        return maxBySession;
    }

    private static Pageable buildPageable(
        int page,
        int size,
        String rawSort,
        String defaultSort,
        Map<String, String> allowedFields
    ) {
        if (page < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "Page index must be >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "Page size must be between 1 and " + MAX_PAGE_SIZE
            );
        }

        String effectiveSort = (rawSort == null || rawSort.isBlank()) ? defaultSort : rawSort.trim();
        String[] parts = effectiveSort.split(",", -1);
        if (parts.length > 2) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "Invalid sort parameter: " + rawSort);
        }
        String field = allowedFields.get(parts[0].trim());
        if (field == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "Invalid sort field: " + parts[0]);
        }

        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2 && !parts[1].isBlank()) {
            String dir = parts[1].trim().toLowerCase(Locale.ROOT);
            if ("asc".equals(dir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equals(dir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    HttpStatus.BAD_REQUEST,
                    "Invalid sort direction: " + parts[1]
                );
            }
        }

        Sort sortSpec = Sort.by(new Sort.Order(direction, field), Sort.Order.asc("id"));
        return PageRequest.of(page, size, sortSpec);
    }
}
