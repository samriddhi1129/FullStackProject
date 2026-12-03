package com.examguard.common.repo;

import com.examguard.common.domain.Flag;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Severity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlagRepository extends JpaRepository<Flag, UUID> {

    Page<Flag> findByExamId(UUID examId, Pageable pageable);

    Page<Flag> findByExamIdAndStatus(UUID examId, FlagStatus status, Pageable pageable);

    Page<Flag> findByExamIdAndSeverity(UUID examId, Severity severity, Pageable pageable);

    Page<Flag> findByExamIdAndStatusAndSeverity(
        UUID examId, FlagStatus status, Severity severity, Pageable pageable);

    Page<Flag> findByExamIdAndSessionId(UUID examId, UUID sessionId, Pageable pageable);

    @Query("""
        SELECT f FROM Flag f
        WHERE f.examId = :examId
          AND (:status IS NULL OR f.status = :status)
          AND (:severity IS NULL OR f.severity = :severity)
          AND (:sessionId IS NULL OR f.sessionId = :sessionId)
        """)
    Page<Flag> findFiltered(
        @Param("examId") UUID examId,
        @Param("status") FlagStatus status,
        @Param("severity") Severity severity,
        @Param("sessionId") UUID sessionId,
        Pageable pageable);

    List<Flag> findBySessionIdOrderByCreatedAtAsc(UUID sessionId);

    List<Flag> findByExamId(UUID examId);

    List<Flag> findBySessionIdAndRuleIdAndLastSignalAtAfter(
        UUID sessionId, String ruleId, Instant after);

    long countByExamIdAndStatus(UUID examId, FlagStatus status);

    long countByExamIdAndSeverity(UUID examId, Severity severity);

    long countByExamIdAndStatusAndSeverity(UUID examId, FlagStatus status, Severity severity);

    void deleteByExamId(UUID examId);
}
