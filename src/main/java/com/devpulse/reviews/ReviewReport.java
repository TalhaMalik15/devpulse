package com.devpulse.reviews;

import com.devpulse.persistence.PullRequestStore.ReviewerCount;

import java.time.Instant;
import java.util.List;

/**
 * Review-turnaround analytics for PRs created in the last {@code days} days.
 *
 * "First review" = the earliest submitted review by a human other than the PR's author.
 * Hours are rounded to one decimal place; they're null when no PR in the window has a review yet.
 *
 * @param trackedSince                 data only exists from when tracking began; a window reaching
 *                                     further back is incomplete
 * @param awaitingFirstReview          open, ready PRs that we checked and found no review on
 * @param notYetChecked                ready PRs whose reviews haven't been looked up yet (lookups are
 *                                     capped per sync), so they're counted in neither number above
 * @param p90HoursToFirstReview        90% of reviewed PRs got their first review within this many hours
 */
public record ReviewReport(
        String repository,
        int days,
        Instant since,
        Instant trackedSince,
        int pullRequestsOpened,
        int pullRequestsReviewed,
        int pullRequestsMerged,
        int awaitingFirstReview,
        int notYetChecked,
        Double averageHoursToFirstReview,
        Double medianHoursToFirstReview,
        Double p90HoursToFirstReview,
        List<ReviewerCount> topFirstReviewers,
        List<WaitingPullRequestView> longestWaiting) {

    /** An open PR still waiting for its first review. */
    public record WaitingPullRequestView(int number, String title, String author, Instant createdAt, double hoursWaiting) {
    }
}
