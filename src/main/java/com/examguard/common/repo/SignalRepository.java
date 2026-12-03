package com.examguard.common.repo;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SignalRepository extends JpaRepository<Signal, UUID> {

    boolean existsBySessionIdAndBatchId(UUID sessionId, UUID batchId);

    List<Signal> findByIdIn(Collection<UUID> ids);

    List<Signal> findBySessionIdOrderByServerTimeAsc(UUID sessionId);

    List<Signal> findBySessionIdAndServerTimeBetweenOrderByServerTimeAsc(
        UUID sessionId, Instant from, Instant to);

    List<Signal> findByFlagIdOrderByServerTimeAsc(UUID flagId);

    List<Signal> findTop10BySessionIdAndServerTimeBeforeOrderByServerTimeDesc(
        UUID sessionId, Instant before);

    List<Signal> findTop10BySessionIdAndServerTimeAfterOrderByServerTimeAsc(
        UUID sessionId, Instant after);

    long countBySessionIdAndTypeAndServerTimeAfter(
        UUID sessionId, SignalType type, Instant after);

    void deleteBySessionIdIn(Collection<UUID> sessionIds);
}
