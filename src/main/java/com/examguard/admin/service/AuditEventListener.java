package com.examguard.admin.service;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Review;
import com.examguard.common.event.FlagReviewedEvent;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ReviewRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AuditEventListener {

    private final AuditService auditService;
    private final ReviewRepository reviewRepository;
    private final AppUserRepository userRepository;

    public AuditEventListener(
        AuditService auditService,
        ReviewRepository reviewRepository,
        AppUserRepository userRepository
    ) {
        this.auditService = auditService;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
    }

    @EventListener
    @Transactional
    public void onFlagReviewed(FlagReviewedEvent event) {
        Review review = event.reviewId() == null
            ? null
            : reviewRepository.findById(event.reviewId()).orElse(null);

        String actor = "proctor";
        String detail = "Flag reviewed on exam " + event.examId();
        if (review != null) {
            actor = userRepository.findById(review.getReviewerId())
                .map(AppUser::getUsername)
                .orElse("proctor");
            String notePreview = review.getNote() == null || review.getNote().isBlank()
                ? ""
                : " - " + review.getNote();
            detail = "Status " + review.getStatusSet() + " on exam " + event.examId() + notePreview;
        }

        auditService.recordAs(
            actor,
            "FLAG_REVIEWED",
            "FLAG",
            event.flagId().toString(),
            detail
        );
    }
}
