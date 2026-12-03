package com.examguard.common.repo;

import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamStatus;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamRepository extends JpaRepository<Exam, UUID> {

    Page<Exam> findByStatus(ExamStatus status, Pageable pageable);

    Page<Exam> findByIdIn(Collection<UUID> ids, Pageable pageable);

    Page<Exam> findByIdInAndStatus(Collection<UUID> ids, ExamStatus status, Pageable pageable);

    Optional<Exam> findByTitle(String title);
}
