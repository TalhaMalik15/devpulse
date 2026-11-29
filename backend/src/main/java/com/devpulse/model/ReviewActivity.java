package com.devpulse.model;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * One submitted review of a pull request, as stored in the review table.
 *
 * @param githubId            GitHub's permanent numeric id of the review
 * @param reviewerAssociation GitHub's author_association (OWNER, MEMBER, CONTRIBUTOR, ...); may be null
 * @param reviewerIsBot       a bot account (type "Bot", or a login ending in "[bot]")
 * @param reviewerIsAuthor    written by the pull request's own author
 */
public record ReviewActivity(
        long githubId,
        String reviewerLogin,
        String reviewerAssociation,
        ReviewState state,
        Instant submittedAt,
        boolean reviewerIsBot,
        boolean reviewerIsAuthor) {

    /** Earliest first, then by login, so the same reviews always give the same answer. */
    private static final Comparator<ReviewActivity> EARLIEST_FIRST =
            Comparator.comparing(ReviewActivity::submittedAt).thenComparing(ReviewActivity::reviewerLogin);

    /** A review by a person other than the PR's author: the kind that counts for review latency. */
    public boolean isHumanReviewOfSomeoneElse() {
        return !reviewerIsBot && !reviewerIsAuthor;
    }

    /**
     * The first human review among {@code reviews} (see docs/metrics.md): the earliest submission by a
     * human other than the author. Dismissed reviews count, because a person did review the code.
     */
    public static Optional<FirstReview> firstHumanReview(List<ReviewActivity> reviews) {
        return reviews.stream()
                .filter(ReviewActivity::isHumanReviewOfSomeoneElse)
                .min(EARLIEST_FIRST)
                .map(review -> new FirstReview(review.reviewerLogin(), review.submittedAt()));
    }
}
