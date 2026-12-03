package com.examguard.common.repo;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Role;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    Page<AppUser> findByRole(Role role, Pageable pageable);

    @Query("""
        SELECT u FROM AppUser u
        WHERE (:role IS NULL OR u.role = :role)
          AND (:q IS NULL OR :q = ''
               OR LOWER(u.username) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(u.displayName) LIKE LOWER(CONCAT('%', :q, '%')))
        """)
    Page<AppUser> findFiltered(@Param("role") Role role, @Param("q") String q, Pageable pageable);

    List<AppUser> findAllByIdIn(Collection<UUID> ids);

    List<AppUser> findByUsernameStartingWith(String prefix);
}
