package com.devpulse.persistence;

import com.devpulse.model.ReviewActivity;
import com.devpulse.model.ReviewState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The review table through JPA, on a real in-memory database with the real schema. */
@DataJpaTest
@Import(ReviewStore.class)
class ReviewStoreTest {

    private static final Instant T = Instant.parse("2026-11-20T10:00:00Z");

    @Autowired
    private ReviewStore reviews;
    @Autowired
    private TestEntityManager entityManager;

    private long pullRequestId;

    @BeforeEach
    void storeAPullRequest() {
        entityManager.getEntityManager().createNativeQuery("""
                        INSERT INTO pull_request (repository_id, pr_number, created_at, draft)
                        SELECT id, 1, TIMESTAMP WITH TIME ZONE '2026-11-20 09:00:00+00', FALSE
                        FROM tracked_repository WHERE full_name_key = 'facebook/react'
                        """)
                .executeUpdate();
        pullRequestId = ((Number) entityManager.getEntityManager()
                .createNativeQuery("SELECT id FROM pull_request WHERE pr_number = 1")
                .getSingleResult()).longValue();
    }

    private static ReviewActivity review(long githubId, String login, ReviewState state, Instant at, boolean bot) {
        return new ReviewActivity(githubId, login, "MEMBER", state, at, bot, false);
    }

    @Test
    void reviewsAreStoredAndReadBackOldestFirst() {
        ReviewActivity later = review(2, "carol", ReviewState.APPROVED, T.plusSeconds(60), false);
        ReviewActivity earlier = review(1, "renovate[bot]", ReviewState.COMMENTED, T, true);

        assertThat(reviews.saveAll(pullRequestId, List.of(later, earlier))).isEqualTo(2);
        entityManager.flush();
        entityManager.clear();

        assertThat(reviews.findByPullRequest(pullRequestId)).containsExactly(earlier, later);
    }

    @Test
    void savingTheSameReviewsAgainUpdatesInsteadOfDuplicating() {
        reviews.saveAll(pullRequestId, List.of(review(1, "carol", ReviewState.APPROVED, T, false)));
        entityManager.flush();

        // Later GitHub reports the same review (same id) as dismissed.
        reviews.saveAll(pullRequestId, List.of(review(1, "carol", ReviewState.DISMISSED, T, false)));
        entityManager.flush();
        entityManager.clear();

        assertThat(reviews.findByPullRequest(pullRequestId))
                .singleElement()
                .extracting(ReviewActivity::state).isEqualTo(ReviewState.DISMISSED);
    }

    @Test
    void nothingToSaveIsANoOp() {
        assertThat(reviews.saveAll(pullRequestId, List.of())).isZero();
    }

    @Test
    void deletingThePullRequestDeletesItsReviews() {
        reviews.saveAll(pullRequestId, List.of(review(1, "carol", ReviewState.APPROVED, T, false)));
        entityManager.flush();

        entityManager.getEntityManager().createNativeQuery("DELETE FROM pull_request WHERE id = :id")
                .setParameter("id", pullRequestId).executeUpdate();
        entityManager.clear();

        assertThat(reviews.findByPullRequest(pullRequestId)).isEmpty();   // ON DELETE CASCADE
    }
}
