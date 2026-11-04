package com.devpulse.github;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/** DTO for one element of GET /repos/{owner}/{name}/pulls/{number}/reviews. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubReviewResponse(
        User user,
        String state,
        @JsonProperty("submitted_at") Instant submittedAt) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record User(String login, String type) {
    }

    /**
     * True if this counts as a real review of someone else's work:
     *  - actually submitted (PENDING reviews are unsent drafts and have no submission time),
     *  - written by a human, since bots like Copilot or Dependabot "review" within seconds and
     *    would make every team look instantly responsive,
     *  - not written by the PR's author (an author replying on their own PR isn't a review).
     */
    public boolean isHumanReviewNotBy(String prAuthor) {
        if (submittedAt == null || "PENDING".equalsIgnoreCase(state) || user == null || user.login() == null) {
            return false;
        }
        boolean bot = "Bot".equalsIgnoreCase(user.type()) || user.login().endsWith("[bot]");
        return !bot && !user.login().equalsIgnoreCase(prAuthor);
    }
}
