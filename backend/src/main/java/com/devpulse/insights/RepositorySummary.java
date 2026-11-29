package com.devpulse.insights;

import java.time.Instant;

/**
 * Health snapshot of one repository's open work: the numbers a dashboard shows at the top.
 *
 * Fields that can't be computed (e.g. "oldest waiting PR" when none are waiting) are null.
 *
 * @param truncated                      true if a page limit was hit, so counts are lower bounds
 * @param medianOpenPullRequestAgeDays   median age of open non-draft PRs (less skewed by one ancient PR than an average)
 * @param staleThresholdDays             the "no activity for N days" cutoff used for the stale counts
 */
public record RepositorySummary(
        String repository,
        Instant generatedAt,
        int openIssues,
        int staleIssues,
        Long oldestOpenIssueAgeDays,
        int openPullRequests,
        int draftPullRequests,
        int pullRequestsWaitingForReview,
        int stalePullRequests,
        Long oldestWaitingPullRequestAgeDays,
        Long medianOpenPullRequestAgeDays,
        int staleThresholdDays,
        boolean truncated) {
}
