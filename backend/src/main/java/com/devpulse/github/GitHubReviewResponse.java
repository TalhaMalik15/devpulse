package com.devpulse.github;

import com.devpulse.model.ReviewActivity;
import com.devpulse.model.ReviewState;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.Optional;

/** One review from GitHub's "list reviews for a pull request" endpoint. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubReviewResponse(
        Long id,
        User user,
        String state,
        @JsonProperty("submitted_at") Instant submittedAt,
        @JsonProperty("author_association") String authorAssociation) {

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
        return toActivity(prAuthor).map(ReviewActivity::isHumanReviewOfSomeoneElse).orElse(false);
    }

    /**
     * This review in DevPulse's own shape, or empty if it can't be stored: not submitted yet
     * (PENDING), no id or reviewer, or a state this version doesn't know.
     */
    public Optional<ReviewActivity> toActivity(String prAuthor) {
        if (id == null || submittedAt == null || user == null || user.login() == null) {
            return Optional.empty();
        }
        return ReviewState.fromGitHub(state).map(reviewState -> new ReviewActivity(
                id,
                user.login(),
                authorAssociation,
                reviewState,
                submittedAt,
                isBot(user),
                user.login().equalsIgnoreCase(prAuthor)));
    }

    private static boolean isBot(User user) {
        return "Bot".equalsIgnoreCase(user.type()) || user.login().endsWith("[bot]");
    }
}
