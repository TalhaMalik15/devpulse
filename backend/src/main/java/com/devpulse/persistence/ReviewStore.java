package com.devpulse.persistence;

import com.devpulse.model.ReviewActivity;
import com.devpulse.persistence.entity.ReviewEntity;
import com.devpulse.persistence.entity.ReviewJpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads and writes the review table. */
@Repository
@Transactional(readOnly = true)
public class ReviewStore {

    private final ReviewJpaRepository reviews;

    public ReviewStore(ReviewJpaRepository reviews) {
        this.reviews = reviews;
    }

    /**
     * Store a pull request's reviews: new ones are inserted, known ones (same GitHub id) updated.
     * Idempotent, so a repeated sync of the same reviews changes nothing.
     *
     * @return how many reviews were stored or refreshed
     */
    @Transactional
    public int saveAll(long pullRequestId, List<ReviewActivity> fromGitHub) {
        if (fromGitHub.isEmpty()) {
            return 0;
        }
        Map<Long, ReviewEntity> known = reviews.findByGithubIdIn(fromGitHub.stream().map(ReviewActivity::githubId).toList())
                .stream()
                .collect(Collectors.toMap(ReviewEntity::getGithubId, Function.identity()));
        List<ReviewEntity> toSave = new ArrayList<>();
        for (ReviewActivity review : fromGitHub) {
            ReviewEntity existing = known.get(review.githubId());
            if (existing == null) {
                toSave.add(new ReviewEntity(pullRequestId, review));
            } else {
                existing.update(review);
                toSave.add(existing);
            }
        }
        reviews.saveAll(toSave);
        return toSave.size();
    }

    /** A pull request's stored reviews, oldest first. */
    public List<ReviewActivity> findByPullRequest(long pullRequestId) {
        return reviews.findByPullRequestIdOrderBySubmittedAtAscIdAsc(pullRequestId).stream()
                .map(ReviewEntity::toActivity)
                .toList();
    }
}
