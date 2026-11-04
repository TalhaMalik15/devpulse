package com.devpulse.model;

import java.time.Instant;
import java.util.List;

/**
 * An open GitHub pull request.
 *
 * @param draft              true if marked as a draft (not ready for review yet)
 * @param requestedReviewers logins of people asked to review who haven't reviewed yet; never null.
 *                           (GitHub removes a person from this list once they submit a review.)
 * @param requestedTeams     slugs of teams asked to review; never null
 */
public record PullRequest(
        int number,
        String title,
        String author,
        String url,
        Instant createdAt,
        Instant updatedAt,
        boolean draft,
        List<String> requestedReviewers,
        List<String> requestedTeams) {

    public PullRequest {
        requestedReviewers = (requestedReviewers == null) ? List.of() : List.copyOf(requestedReviewers);
        requestedTeams = (requestedTeams == null) ? List.of() : List.copyOf(requestedTeams);
    }
}
