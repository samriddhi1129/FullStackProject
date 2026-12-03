package com.examguard.common.repo;

import com.examguard.common.domain.Review;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    List<Review> findByFlagIdOrderByCreatedAtAsc(UUID flagId);

    List<Review> findByFlagIdInOrderByCreatedAtAsc(Collection<UUID> flagIds);

    void deleteByFlagIdIn(Collection<UUID> flagIds);
}
