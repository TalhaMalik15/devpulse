package com.devpulse.persistence.entity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data generates the implementation of this interface at startup: each method name is
 * parsed into a query ("findByFullNameKey" becomes WHERE full_name_key = ?).
 */
public interface TrackedRepositoryJpaRepository extends JpaRepository<TrackedRepositoryEntity, Long> {

    List<TrackedRepositoryEntity> findAllByOrderByIdAsc();

    Optional<TrackedRepositoryEntity> findByFullNameKey(String fullNameKey);

    boolean existsByFullNameKey(String fullNameKey);

    boolean existsByFullNameKeyAndIdNot(String fullNameKey, Long id);

    boolean existsByGithubIdAndIdNot(Long githubId, Long id);

    /**
     * One DELETE statement. The database's ON DELETE CASCADE removes the repository's snapshots,
     * pull requests and reviews, and ON DELETE SET NULL unlinks its sync log rows.
     */
    @Modifying
    @Query("DELETE FROM TrackedRepositoryEntity t WHERE t.fullNameKey = :key")
    int deleteByKey(@Param("key") String fullNameKey);
}
