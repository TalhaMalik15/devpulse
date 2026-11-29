package com.devpulse.persistence;

import com.devpulse.model.FirstReview;
import com.devpulse.model.PullRequestActivity;
import com.devpulse.persistence.PullRequestStore.ReviewAggregates;
import com.devpulse.persistence.PullRequestStore.ReviewCandidate;
import com.devpulse.persistence.PullRequestStore.ReviewerCount;
import com.devpulse.testsupport.TrackedRows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The review-turnaround SQL, including the aggregate queries, on a real in-memory database. */
@JdbcTest
@Import(PullRequestStore.class)
class PullRequestStoreTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");
    private static final Instant WINDOW = NOW.minus(Duration.ofDays(30));
    private static final Instant LOOKBACK = NOW.minus(Duration.ofDays(90));

    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PullRequestStore store;

    private long repo;

    @BeforeEach
    void setUp() {
        repo = TrackedRows.idOf(jdbc, "facebook/react");
    }

    private static Instant daysAgo(long days) {
        return NOW.minus(Duration.ofDays(days));
    }

    private void open(int number, Instant createdAt) {
        store.upsert(repo, new PullRequestActivity(number, "PR " + number, "alice", createdAt, null, null, false));
    }

    private long idOf(int number) {
        return store.findReviewCandidates(repo, LOOKBACK, 100).stream()
                .filter(c -> c.number() == number).findFirst().orElseThrow().id();
    }

    private void review(int number, long hours, String reviewer) {
        store.recordFirstReview(idOf(number), new FirstReview(reviewer, NOW), hours * 3600, NOW);
    }

    // ---------------------------------------------------------------- upsert

    @Test
    void upsertUpdatesInsteadOfDuplicating() {
        open(1, daysAgo(5));
        store.upsert(repo, new PullRequestActivity(1, "Renamed", "alice", daysAgo(5), NOW, NOW, false));

        ReviewAggregates a = store.aggregates(repo, WINDOW);
        assertThat(a.opened()).isEqualTo(1);
        assertThat(a.merged()).isEqualTo(1);
    }

    @Test
    void upsertNeverErasesAFoundReview() {
        open(1, daysAgo(5));
        review(1, 3, "bob");
        store.upsert(repo, new PullRequestActivity(1, "Edited title", "alice", daysAgo(5), null, null, false));

        assertThat(store.aggregates(repo, WINDOW).reviewed()).isEqualTo(1);
    }

    @Test
    void overlongTitleIsTruncatedInsteadOfFailing() {
        store.upsert(repo, new PullRequestActivity(1, "x".repeat(5000), "alice", daysAgo(1), null, null, false));

        assertThat(store.aggregates(repo, WINDOW).opened()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- review candidates

    @Test
    void candidatesExcludeDraftsReviewedFinishedAndOldPullRequests() {
        open(1, daysAgo(2));                                                       // candidate
        store.upsert(repo, new PullRequestActivity(2, "Draft", "a", daysAgo(2), null, null, true));
        open(3, daysAgo(2));
        review(3, 1, "bob");                                                       // already reviewed
        open(4, daysAgo(2));
        store.recordNoReviewYet(idOf(4), true, NOW);                               // finished checking
        open(5, daysAgo(200));                                                     // older than lookback

        assertThat(store.findReviewCandidates(repo, LOOKBACK, 100)).extracting(ReviewCandidate::number)
                .containsExactly(1);
    }

    @Test
    void neverCheckedComeFirstNewestFirstThenLeastRecentlyChecked() {
        open(1, daysAgo(10));
        open(2, daysAgo(5));
        open(3, daysAgo(1));
        store.recordNoReviewYet(idOf(3), false, NOW);     // checked once, still open

        assertThat(store.findReviewCandidates(repo, LOOKBACK, 100)).extracting(ReviewCandidate::number)
                .containsExactly(2, 1, 3);
        assertThat(store.findReviewCandidates(repo, LOOKBACK, 2)).hasSize(2);   // the limit is applied
    }

    // ---------------------------------------------------------------- analytics

    @Test
    void aggregatesComputeMedianP90AndAverage() {
        long[] hours = {2, 4, 6, 8, 100};
        for (int i = 0; i < hours.length; i++) {
            open(i + 1, daysAgo(5));
            review(i + 1, hours[i], "bob");
        }

        ReviewAggregates a = store.aggregates(repo, WINDOW);

        assertThat(a.reviewed()).isEqualTo(5);
        assertThat(a.medianSecondsToFirstReview()).isCloseTo(6 * 3600.0, within(1.0));
        assertThat(a.p90SecondsToFirstReview()).isCloseTo(63.2 * 3600, within(1.0));   // 8 + 0.6 * (100 - 8)
        assertThat(a.averageSecondsToFirstReview()).isCloseTo(24 * 3600.0, within(1.0));
    }

    @Test
    void awaitingCountsOnlyCheckedPullRequestsAndUncheckedAreReportedSeparately() {
        open(1, daysAgo(3));
        store.recordNoReviewYet(idOf(1), false, NOW);     // checked: really waiting
        open(2, daysAgo(2));                              // never checked: unknown
        store.upsert(repo, new PullRequestActivity(3, "Draft", "a", daysAgo(2), null, null, true));

        ReviewAggregates a = store.aggregates(repo, WINDOW);

        assertThat(a.opened()).isEqualTo(3);
        assertThat(a.awaitingFirstReview()).isEqualTo(1);
        assertThat(a.notYetChecked()).isEqualTo(1);
    }

    @Test
    void aggregatesRespectTheWindow() {
        open(1, daysAgo(60));
        review(1, 1, "bob");

        ReviewAggregates a = store.aggregates(repo, WINDOW);

        assertThat(a.opened()).isZero();
        assertThat(a.medianSecondsToFirstReview()).isNull();
    }

    @Test
    void emptyRepositoryHasZerosAndNulls() {
        ReviewAggregates a = store.aggregates(repo, WINDOW);

        assertThat(a.opened()).isZero();
        assertThat(a.reviewed()).isZero();
        assertThat(a.averageSecondsToFirstReview()).isNull();
        assertThat(a.p90SecondsToFirstReview()).isNull();
    }

    @Test
    void topFirstReviewersAreRankedByCount() {
        for (int i = 1; i <= 5; i++) {
            open(i, daysAgo(2));
        }
        review(1, 1, "bob");
        review(2, 1, "bob");
        review(3, 1, "bob");
        review(4, 1, "carol");
        review(5, 1, "anna");

        List<ReviewerCount> top = store.topFirstReviewers(repo, WINDOW, 2);

        assertThat(top).containsExactly(new ReviewerCount("bob", 3), new ReviewerCount("anna", 1));   // ties: by name
    }

    @Test
    void longestWaitingListsCheckedUnreviewedOpenPullRequestsOldestFirst() {
        open(1, daysAgo(10));
        open(2, daysAgo(3));
        open(3, daysAgo(5));
        open(4, daysAgo(7));                                                     // never checked: excluded
        for (int n : new int[]{1, 2, 3}) {
            store.recordNoReviewYet(idOf(n), false, NOW);
        }

        assertThat(store.longestWaiting(repo, WINDOW, 10)).extracting(PullRequestStore.WaitingPullRequest::number)
                .containsExactly(1, 3, 2);
    }

    // ---------------------------------------------------------------- integrity and retention

    @Test
    void untrackingDeletesThePullRequests() {
        open(1, daysAgo(1));
        TrackedRows.delete(jdbc, "facebook/react");

        assertThat(store.aggregates(repo, WINDOW).opened()).isZero();
    }

    @Test
    void retentionDeletesOnlyLongClosedPullRequests() {
        store.upsert(repo, new PullRequestActivity(1, "old", "a", daysAgo(500), daysAgo(400), null, false));
        open(2, daysAgo(500));                                                   // ancient but still open: kept

        assertThat(store.deleteClosedBefore(daysAgo(365))).isEqualTo(1);
        assertThat(store.aggregates(repo, Instant.EPOCH).opened()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- state and GitHub details (V4)

    private String column(String column, int number) {
        // Column names come only from the literals in these tests, never from input.
        return jdbc.sql("SELECT " + column + " FROM pull_request WHERE repository_id = :repo AND pr_number = :number")
                .param("repo", repo).param("number", number).query(String.class).single();
    }

    @Test
    void upsertStoresStateAndGitHubDetails() {
        Instant created = daysAgo(3);
        store.upsert(repo, new PullRequestActivity(50, "Merged", "alice", created, daysAgo(1), daysAgo(1), false,
                777L, "https://github.com/facebook/react/pull/50", daysAgo(1)), NOW);
        store.upsert(repo, new PullRequestActivity(51, "Closed", "alice", created, daysAgo(1), null, false));
        store.upsert(repo, new PullRequestActivity(52, "Open", "alice", created, null, null, false));

        assertThat(column("state", 50)).isEqualTo("MERGED");
        assertThat(column("state", 51)).isEqualTo("CLOSED");
        assertThat(column("state", 52)).isEqualTo("OPEN");
        assertThat(column("github_id", 50)).isEqualTo("777");
        assertThat(column("html_url", 50)).isEqualTo("https://github.com/facebook/react/pull/50");
    }

    @Test
    void reopeningUpdatesTheStateAndMissingDetailsNeverEraseStoredOnes() {
        Instant created = daysAgo(3);
        store.upsert(repo, new PullRequestActivity(60, "PR", "alice", created, daysAgo(1), null, false,
                888L, "https://github.com/facebook/react/pull/60", daysAgo(1)), NOW);

        store.upsert(repo, new PullRequestActivity(60, "PR", "alice", created, null, null, false));   // reopened

        assertThat(column("state", 60)).isEqualTo("OPEN");
        assertThat(column("github_id", 60)).isEqualTo("888");
        assertThat(column("html_url", 60)).isEqualTo("https://github.com/facebook/react/pull/60");
    }
}
