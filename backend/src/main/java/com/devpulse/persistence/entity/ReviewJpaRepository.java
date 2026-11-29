package com.devpulse.persistence.entity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ReviewJpaRepository extends JpaRepository<ReviewEntity, Long> {

    /** One query for a whole batch of reviews, instead of one query per review (no N+1). */
    List<ReviewEntity> findByGithubIdIn(Collection<Long> githubIds);

    List<ReviewEntity> findByPullRequestIdOrderBySubmittedAtAscIdAsc(long pullRequestId);
}
