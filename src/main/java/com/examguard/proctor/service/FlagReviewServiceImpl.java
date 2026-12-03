package com.examguard.proctor.service;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Review;
import com.examguard.common.domain.Signal;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.ReviewDto;
import com.examguard.common.dto.SignalDto;
import com.examguard.common.error.ApiError;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.ConflictException;
import com.examguard.common.error.ErrorCode;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.event.FlagReviewedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.repo.SignalRepository;
import com.examguard.common.security.AccessGuard;
import com.examguard.common.security.CurrentUser;
import com.examguard.proctor.dto.AddFlagNoteRequest;
import com.examguard.proctor.dto.FlagDetailDto;
import com.examguard.proctor.dto.FlagReviewResponseDto;
import com.examguard.proctor.dto.ReviewFlagRequest;
import com.examguard.proctor.repo.ProctorFlagRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlagReviewServiceImpl implements FlagReviewService {

    private final FlagRepository flagRepository;
    private final ProctorFlagRepository proctorFlagRepository;
    private final ExamSessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final ReviewRepository reviewRepository;
    private final AppUserRepository userRepository;
    private final AccessGuard accessGuard;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public FlagReviewServiceImpl(
        FlagRepository flagRepository,
        ProctorFlagRepository proctorFlagRepository,
        ExamSessionRepository sessionRepository,
        SignalRepository signalRepository,
        ReviewRepository reviewRepository,
        AppUserRepository userRepository,
        AccessGuard accessGuard,
        ObjectMapper objectMapper,
        ApplicationEventPublisher eventPublisher
    ) {
        this.flagRepository = flagRepository;
        this.proctorFlagRepository = proctorFlagRepository;
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public FlagDetailDto getFlagDetail(UUID flagId) {
        Flag flag = flagRepository.findById(flagId)
            .orElseThrow(() -> new NotFoundException("Flag not found: " + flagId));
        accessGuard.assertAssigned(CurrentUser.id(), flag.getExamId(), AssignmentRole.PROCTOR);

        AppUser candidate = loadCandidateForSession(flag.getSessionId());
        FlagDto flagDto = DtoMapper.toFlagDto(flag, candidate);

        List<Signal> evidenceSignals = signalRepository.findByFlagIdOrderByServerTimeAsc(flagId);
        Set<UUID> evidenceIds = new HashSet<>();
        for (Signal s : evidenceSignals) {
            evidenceIds.add(s.getId());
        }

        Instant firstBound = evidenceSignals.isEmpty()
            ? flag.getFirstSignalAt()
            : evidenceSignals.get(0).getServerTime();
        Instant lastBound = evidenceSignals.isEmpty()
            ? flag.getLastSignalAt()
            : evidenceSignals.get(evidenceSignals.size() - 1).getServerTime();

        List<Signal> before = new ArrayList<>(
            signalRepository.findTop10BySessionIdAndServerTimeBeforeOrderByServerTimeDesc(
                flag.getSessionId(), firstBound)
        );
        Collections.reverse(before);
        List<Signal> after = signalRepository.findTop10BySessionIdAndServerTimeAfterOrderByServerTimeAsc(
            flag.getSessionId(), lastBound);

        List<SignalDto> contextDtos = new ArrayList<>(before.size() + after.size());
        for (Signal s : before) {
            if (!evidenceIds.contains(s.getId())) {
                contextDtos.add(DtoMapper.toSignalDto(s, objectMapper));
            }
        }
        for (Signal s : after) {
            if (!evidenceIds.contains(s.getId())) {
                contextDtos.add(DtoMapper.toSignalDto(s, objectMapper));
            }
        }

        List<SignalDto> evidenceDtos = evidenceSignals.stream()
            .map(s -> DtoMapper.toSignalDto(s, objectMapper))
            .toList();

        List<ReviewDto> reviewDtos = loadReviewsForFlag(flagId);
        return new FlagDetailDto(flagDto, evidenceDtos, contextDtos, reviewDtos);
    }

    @Override
    @Transactional
    public FlagReviewResponseDto reviewFlag(UUID flagId, ReviewFlagRequest request) {
        Flag flag = proctorFlagRepository.findByIdForUpdate(flagId)
            .orElseThrow(() -> new NotFoundException("Flag not found: " + flagId));
        accessGuard.assertAssigned(CurrentUser.id(), flag.getExamId(), AssignmentRole.PROCTOR);

        FlagStatus targetStatus = request.status();
        String trimmedNote = request.note() == null ? null : request.note().trim();
        if (trimmedNote != null && trimmedNote.isEmpty()) {
            trimmedNote = null;
        }

        validateNoteForReview(targetStatus, trimmedNote);
        validateTransition(flag.getStatus(), targetStatus);

        Instant now = Instant.now();
        flag.setStatus(targetStatus);
        flag.setUpdatedAt(now);
        Flag savedFlag = flagRepository.save(flag);

        UUID reviewerId = CurrentUser.id();
        Review review = new Review();
        review.setFlagId(savedFlag.getId());
        review.setReviewerId(reviewerId);
        review.setStatusSet(targetStatus);
        review.setNote(trimmedNote);
        review.setCreatedAt(now);
        Review savedReview = reviewRepository.save(review);

        eventPublisher.publishEvent(new FlagReviewedEvent(savedFlag.getId(), savedFlag.getExamId(), savedReview.getId()));

        AppUser candidate = loadCandidateForSession(savedFlag.getSessionId());
        AppUser reviewer = userRepository.findById(reviewerId).orElse(null);

        return new FlagReviewResponseDto(
            DtoMapper.toFlagDto(savedFlag, candidate),
            DtoMapper.toReviewDto(savedReview, reviewer)
        );
    }

    @Override
    @Transactional
    public ReviewDto addNote(UUID flagId, AddFlagNoteRequest request) {
        Flag flag = flagRepository.findById(flagId)
            .orElseThrow(() -> new NotFoundException("Flag not found: " + flagId));
        accessGuard.assertAssigned(CurrentUser.id(), flag.getExamId(), AssignmentRole.PROCTOR);

        String trimmedNote = request.note() == null ? "" : request.note().trim();
        if (trimmedNote.isEmpty() || trimmedNote.length() > 2000) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "Note must be between 1 and 2000 characters",
                List.of(new ApiError.FieldIssue("note", "must be 1-2000 characters"))
            );
        }

        UUID reviewerId = CurrentUser.id();
        Review review = new Review();
        review.setFlagId(flag.getId());
        review.setReviewerId(reviewerId);
        review.setStatusSet(flag.getStatus());
        review.setNote(trimmedNote);
        review.setCreatedAt(Instant.now());
        Review saved = reviewRepository.save(review);

        AppUser reviewer = userRepository.findById(reviewerId).orElse(null);
        return DtoMapper.toReviewDto(saved, reviewer);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewDto> listReviews(UUID flagId) {
        Flag flag = flagRepository.findById(flagId)
            .orElseThrow(() -> new NotFoundException("Flag not found: " + flagId));
        accessGuard.assertAssigned(CurrentUser.id(), flag.getExamId(), AssignmentRole.PROCTOR);
        return loadReviewsForFlag(flagId);
    }

    private AppUser loadCandidateForSession(UUID sessionId) {
        ExamSession session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            return null;
        }
        return userRepository.findById(session.getCandidateId()).orElse(null);
    }

    private List<ReviewDto> loadReviewsForFlag(UUID flagId) {
        List<Review> reviews = reviewRepository.findByFlagIdOrderByCreatedAtAsc(flagId);
        if (reviews.isEmpty()) {
            return List.of();
        }
        Set<UUID> reviewerIds = reviews.stream().map(Review::getReviewerId).collect(Collectors.toSet());
        Map<UUID, AppUser> reviewersById = userRepository.findAllByIdIn(reviewerIds).stream()
            .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        return reviews.stream()
            .map(r -> DtoMapper.toReviewDto(r, reviewersById.get(r.getReviewerId())))
            .toList();
    }

    private static void validateNoteForReview(FlagStatus targetStatus, String trimmedNote) {
        boolean noteRequired = targetStatus == FlagStatus.CONFIRMED || targetStatus == FlagStatus.DISMISSED;
        if (noteRequired && trimmedNote == null) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "Review note is required when setting status to " + targetStatus,
                List.of(new ApiError.FieldIssue("note", "must not be blank"))
            );
        }
        if (trimmedNote != null && trimmedNote.length() > 2000) {
            throw new ApiException(
                ErrorCode.VALIDATION_FAILED,
                HttpStatus.BAD_REQUEST,
                "Review note must not exceed 2000 characters",
                List.of(new ApiError.FieldIssue("note", "length must be <= 2000"))
            );
        }
    }

    private static void validateTransition(FlagStatus current, FlagStatus target) {
        boolean allowed = switch (current) {
            case OPEN -> target == FlagStatus.IN_REVIEW
                || target == FlagStatus.CONFIRMED
                || target == FlagStatus.DISMISSED;
            case IN_REVIEW -> target == FlagStatus.CONFIRMED
                || target == FlagStatus.DISMISSED;
            case CONFIRMED -> target == FlagStatus.DISMISSED;
            case DISMISSED -> target == FlagStatus.CONFIRMED;
        };
        if (!allowed) {
            throw new ConflictException("Invalid flag status transition from " + current + " to " + target);
        }
    }
}
