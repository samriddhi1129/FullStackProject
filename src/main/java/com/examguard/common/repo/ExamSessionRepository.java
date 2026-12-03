package com.examguard.common.repo;

import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.SessionStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamSessionRepository extends JpaRepository<ExamSession, UUID> {

    List<ExamSession> findByExamId(UUID examId);

    Page<ExamSession> findByExamId(UUID examId, Pageable pageable);

    Page<ExamSession> findByExamIdAndStatus(UUID examId, SessionStatus status, Pageable pageable);

    Optional<ExamSession> findByExamIdAndCandidateIdAndStatusIn(
        UUID examId, UUID candidateId, Collection<SessionStatus> statuses);

    List<ExamSession> findByExamIdAndCandidateId(UUID examId, UUID candidateId);

    boolean existsByExamIdAndCandidateId(UUID examId, UUID candidateId);

    boolean existsByExamId(UUID examId);

    long countByExamId(UUID examId);

    long countByExamIdAndStatus(UUID examId, SessionStatus status);

    List<ExamSession> findByStatusAndLastSignalAtBefore(SessionStatus status, Instant cutoff);

    List<ExamSession> findByExamIdAndStatusIn(UUID examId, Collection<SessionStatus> statuses);

    void deleteByExamId(UUID examId);
}
