package com.devpulse.insights;

import java.time.Instant;
import java.util.List;

/**
 * An open pull request as our API returns it: the GitHub data plus figures computed at request time.
 *
 * @param waitingForReview true if it isn't a draft and someone (a person or team) has been asked to
 *                         review it but hasn't yet. GitHub drops reviewers from the request list once
 *                         they review, so this means "a requested review is still outstanding".
 * @param stale            true if nothing has happened for at least the stale threshold
 */
public record PullRequestView(
        int number,
        String title,
        String author,
        String url,
        Instant createdAt,
        Instant updatedAt,
        boolean draft,
        List<String> requestedReviewers,
        List<String> requestedTeams,
        long ageDays,
        long daysSinceUpdate,
        boolean waitingForReview,
        boolean stale) {
}
