package com.examguard.proctor.repo;

import com.examguard.common.domain.Flag;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProctorFlagRepository extends JpaRepository<Flag, UUID>, JpaSpecificationExecutor<Flag> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Flag f WHERE f.id = :id")
    Optional<Flag> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
        SELECT DISTINCT f.sessionId, f.severity
        FROM Flag f
        WHERE f.sessionId IN :sessionIds
        """)
    List<Object[]> findDistinctSessionSeverities(@Param("sessionIds") Collection<UUID> sessionIds);

    @Query("""
        SELECT f.examId, f.status, f.severity, COUNT(f)
        FROM Flag f
        WHERE f.examId IN :examIds
        GROUP BY f.examId, f.status, f.severity
        """)
    List<Object[]> countByExamIdsGroupedByStatusAndSeverity(@Param("examIds") Collection<UUID> examIds);
}
