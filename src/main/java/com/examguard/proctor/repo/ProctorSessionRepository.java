package com.examguard.proctor.repo;

import com.examguard.common.domain.ExamSession;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProctorSessionRepository extends JpaRepository<ExamSession, UUID>, JpaSpecificationExecutor<ExamSession> {

    @Query("""
        SELECT s.examId, s.status, COUNT(s)
        FROM ExamSession s
        WHERE s.examId IN :examIds
        GROUP BY s.examId, s.status
        """)
    List<Object[]> countByExamIdsGroupedByStatus(@Param("examIds") Collection<UUID> examIds);
}
