package com.devpulse.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The first-human-review rule from docs/metrics.md, on its own. */
class ReviewActivityTest {

    private static final Instant T = Instant.parse("2026-11-20T10:00:00Z");

    private static ReviewActivity review(long id, String login, ReviewState state, Instant at, boolean bot, boolean author) {
        return new ReviewActivity(id, login, null, state, at, bot, author);
    }

    @Test
    void earliestHumanReviewBySomeoneElseWins() {
        List<ReviewActivity> reviews = List.of(
                review(1, "renovate[bot]", ReviewState.APPROVED, T, true, false),            // bot: ignored
                review(2, "alice", ReviewState.COMMENTED, T.plusSeconds(10), false, true),    // the author: ignored
                review(3, "carol", ReviewState.APPROVED, T.plusSeconds(300), false, false),
                review(4, "bob", ReviewState.CHANGES_REQUESTED, T.plusSeconds(60), false, false));

        assertThat(ReviewActivity.firstHumanReview(reviews)).contains(new FirstReview("bob", T.plusSeconds(60)));
    }

    @Test
    void dismissedReviewsStillCount() {
        List<ReviewActivity> reviews = List.of(review(1, "dan", ReviewState.DISMISSED, T, false, false));

        assertThat(ReviewActivity.firstHumanReview(reviews)).contains(new FirstReview("dan", T));
    }

    @Test
    void identicalTimesAreBrokenAlphabeticallySoTheResultIsStable() {
        List<ReviewActivity> reviews = List.of(
                review(1, "zoe", ReviewState.APPROVED, T, false, false),
                review(2, "mia", ReviewState.APPROVED, T, false, false));

        assertThat(ReviewActivity.firstHumanReview(reviews)).contains(new FirstReview("mia", T));
    }

    @Test
    void onlyBotsAndTheAuthorMeansNoFirstReview() {
        List<ReviewActivity> reviews = List.of(
                review(1, "copilot[bot]", ReviewState.COMMENTED, T, true, false),
                review(2, "alice", ReviewState.COMMENTED, T, false, true));

        assertThat(ReviewActivity.firstHumanReview(reviews)).isEmpty();
        assertThat(ReviewActivity.firstHumanReview(List.of())).isEmpty();
    }

    @Test
    void unknownAndPendingStatesAreNotReviewStates() {
        assertThat(ReviewState.fromGitHub("PENDING")).isEmpty();
        assertThat(ReviewState.fromGitHub("something_new")).isEmpty();
        assertThat(ReviewState.fromGitHub(null)).isEmpty();
        assertThat(ReviewState.fromGitHub(" approved ")).contains(ReviewState.APPROVED);
    }

    @Test
    void pullRequestStateFollowsItsTimestamps() {
        assertThat(PullRequestState.of(null, null)).isEqualTo(PullRequestState.OPEN);
        assertThat(PullRequestState.of(T, null)).isEqualTo(PullRequestState.CLOSED);
        assertThat(PullRequestState.of(T, T)).isEqualTo(PullRequestState.MERGED);
    }
}
