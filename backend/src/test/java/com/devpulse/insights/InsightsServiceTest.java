package com.devpulse.insights;

import com.devpulse.config.InsightsProperties;
import com.devpulse.config.CacheProperties;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.PagedResult;
import com.devpulse.model.Issue;
import com.devpulse.model.PullRequest;
import com.devpulse.service.InvalidRepositoryNameException;
import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InsightsServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");
    private static final int STALE_DAYS = 30;

    private GitHubClient gitHub;
    private MutableClock clock;
    private InsightsService insights;

    @BeforeEach
    void setUp() {
        gitHub = mock(GitHubClient.class);
        clock = new MutableClock(NOW);
        insights = new InsightsService(gitHub, clock, new CacheProperties(300, 500, 100), new InsightsProperties(STALE_DAYS));
    }

    // ---------------------------------------------------------------- fixtures

    private static Instant daysAgo(long days) {
        return NOW.minus(Duration.ofDays(days));
    }

    private static Issue issue(int number, long createdDaysAgo, long updatedDaysAgo) {
        return new Issue(number, "Issue " + number, "alice", "https://github.com/o/r/issues/" + number,
                daysAgo(createdDaysAgo), daysAgo(updatedDaysAgo), 0, List.of());
    }

    private static PullRequest pr(int number, long createdDaysAgo, long updatedDaysAgo, boolean draft,
                                  List<String> reviewers, List<String> teams) {
        return new PullRequest(number, "PR " + number, "bob", "https://github.com/o/r/pull/" + number,
                daysAgo(createdDaysAgo), daysAgo(updatedDaysAgo), draft, reviewers, teams);
    }

    private void givenIssues(boolean truncated, Issue... issues) {
        when(gitHub.fetchOpenIssues("o", "r")).thenReturn(new PagedResult<>(List.of(issues), truncated));
    }

    private void givenPulls(boolean truncated, PullRequest... pulls) {
        when(gitHub.fetchOpenPullRequests("o", "r")).thenReturn(new PagedResult<>(List.of(pulls), truncated));
    }

    // ---------------------------------------------------------------- issues

    @Test
    void issueAgesAndStalenessAreComputed() {
        givenIssues(false, issue(1, 10, 2), issue(2, 90, 45));

        OpenItems<IssueView> result = insights.openIssues("o", "r", false);

        assertThat(result.count()).isEqualTo(2);
        IssueView fresh = result.items().get(0);
        assertThat(fresh.ageDays()).isEqualTo(10);
        assertThat(fresh.daysSinceUpdate()).isEqualTo(2);
        assertThat(fresh.stale()).isFalse();
        assertThat(result.items().get(1).stale()).isTrue();
    }

    @Test
    void staleThresholdIsInclusive() {
        givenIssues(false, issue(1, 40, STALE_DAYS));

        assertThat(insights.openIssues("o", "r", false).items().get(0).stale()).isTrue();
    }

    @Test
    void staleFilterKeepsOnlyStaleIssues() {
        givenIssues(false, issue(1, 10, 2), issue(2, 90, 45));

        OpenItems<IssueView> result = insights.openIssues("o", "r", true);

        assertThat(result.items()).extracting(IssueView::number).containsExactly(2);
        assertThat(result.count()).isEqualTo(1);
    }

    @Test
    void issueWithMissingDatesDoesNotCrash() {
        givenIssues(false, new Issue(1, "t", null, null, null, null, 0, null));

        IssueView view = insights.openIssues("o", "r", false).items().get(0);

        assertThat(view.ageDays()).isZero();
        assertThat(view.stale()).isFalse();
    }

    @Test
    void truncationIsReported() {
        givenIssues(true, issue(1, 10, 2));

        assertThat(insights.openIssues("o", "r", false).truncated()).isTrue();
    }

    // ---------------------------------------------------------------- pull requests

    @Test
    void waitingForReviewRequiresAnOutstandingRequestAndNoDraft() {
        givenPulls(false,
                pr(1, 5, 1, false, List.of("carol"), List.of()),     // person requested -> waiting
                pr(2, 5, 1, false, List.of(), List.of("core")),      // team requested   -> waiting
                pr(3, 5, 1, true, List.of("carol"), List.of()),      // draft            -> not waiting
                pr(4, 5, 1, false, List.of(), List.of()));           // nobody requested -> not waiting

        List<PullRequestView> views = insights.openPullRequests("o", "r", false, false).items();

        assertThat(views).extracting(PullRequestView::waitingForReview).containsExactly(true, true, false, false);
    }

    @Test
    void pullRequestFiltersCombine() {
        givenPulls(false,
                pr(1, 60, 50, false, List.of("carol"), List.of()),   // waiting + stale
                pr(2, 5, 1, false, List.of("carol"), List.of()),     // waiting, fresh
                pr(3, 60, 50, false, List.of(), List.of()));         // stale, not waiting

        assertThat(insights.openPullRequests("o", "r", true, false).items())
                .extracting(PullRequestView::number).containsExactly(1, 2);
        assertThat(insights.openPullRequests("o", "r", true, true).items())
                .extracting(PullRequestView::number).containsExactly(1);
    }

    // ---------------------------------------------------------------- summary

    @Test
    void summaryAddsUpCorrectly() {
        givenIssues(false, issue(1, 100, 40), issue(2, 10, 1));
        givenPulls(false,
                pr(10, 20, 3, false, List.of("carol"), List.of()),   // ready, waiting
                pr(11, 40, 1, true, List.of(), List.of()),           // draft
                pr(12, 5, 2, false, List.of(), List.of()),           // ready, not waiting
                pr(13, 60, 50, false, List.of(), List.of("core")));  // ready, waiting, stale

        RepositorySummary s = insights.summary("o", "r");

        assertThat(s.repository()).isEqualTo("o/r");
        assertThat(s.generatedAt()).isEqualTo(NOW);
        assertThat(s.openIssues()).isEqualTo(2);
        assertThat(s.staleIssues()).isEqualTo(1);
        assertThat(s.oldestOpenIssueAgeDays()).isEqualTo(100L);
        assertThat(s.openPullRequests()).isEqualTo(4);
        assertThat(s.draftPullRequests()).isEqualTo(1);
        assertThat(s.pullRequestsWaitingForReview()).isEqualTo(2);
        assertThat(s.stalePullRequests()).isEqualTo(1);
        assertThat(s.oldestWaitingPullRequestAgeDays()).isEqualTo(60L);
        assertThat(s.medianOpenPullRequestAgeDays()).isEqualTo(20L);   // ready PRs: 5, 20, 60
        assertThat(s.staleThresholdDays()).isEqualTo(STALE_DAYS);
        assertThat(s.truncated()).isFalse();
    }

    @Test
    void summaryOfEmptyRepoHasZerosAndNulls() {
        givenIssues(false);
        givenPulls(false);

        RepositorySummary s = insights.summary("o", "r");

        assertThat(s.openIssues()).isZero();
        assertThat(s.openPullRequests()).isZero();
        assertThat(s.oldestOpenIssueAgeDays()).isNull();
        assertThat(s.oldestWaitingPullRequestAgeDays()).isNull();
        assertThat(s.medianOpenPullRequestAgeDays()).isNull();
    }

    @Test
    void summaryIsTruncatedIfEitherListIs() {
        givenIssues(false);
        givenPulls(true);

        assertThat(insights.summary("o", "r").truncated()).isTrue();
    }

    // ---------------------------------------------------------------- caching and validation

    @Test
    void listsAreCachedAndSharedBetweenEndpoints() {
        givenIssues(false, issue(1, 10, 2));
        givenPulls(false);

        insights.openIssues("o", "r", false);
        insights.summary("o", "r");
        insights.openPullRequests("o", "r", false, false);

        verify(gitHub, times(1)).fetchOpenIssues("o", "r");
        verify(gitHub, times(1)).fetchOpenPullRequests("o", "r");
    }

    @Test
    void agesAreRecomputedEvenWhenListIsCached() {
        long tenDays = Duration.ofDays(10).toSeconds();
        InsightsService longCache = new InsightsService(gitHub, clock, new CacheProperties(tenDays, 500, 100),
                new InsightsProperties(STALE_DAYS));
        givenIssues(false, issue(1, 10, 2));

        longCache.openIssues("o", "r", false);
        clock.advance(Duration.ofDays(1));                   // list is still cached...
        IssueView view = longCache.openIssues("o", "r", false).items().get(0);

        assertThat(view.ageDays()).isEqualTo(11);            // ...but the age moved on
        verify(gitHub, times(1)).fetchOpenIssues("o", "r");
    }

    @Test
    void invalidNamesAreRejectedWithoutCallingGitHub() {
        assertThrows(InvalidRepositoryNameException.class, () -> insights.openIssues("-bad", "r", false));
        assertThrows(InvalidRepositoryNameException.class, () -> insights.openPullRequests("o", "..", false, false));
        assertThrows(InvalidRepositoryNameException.class, () -> insights.summary("o", "a/b"));
        verifyNoInteractions(gitHub);
    }

    @Test
    void staleDaysMustBePositive() {
        assertThrows(IllegalArgumentException.class,
                () -> new InsightsService(gitHub, clock, new CacheProperties(300, 500, 100), new InsightsProperties(0)));
    }

    // ---------------------------------------------------------------- math helpers

    @Test
    void medianHandlesOddEvenAndEmpty() {
        assertThat(InsightsService.median(List.of(7L))).isEqualTo(7L);
        assertThat(InsightsService.median(List.of(9L, 1L, 5L))).isEqualTo(5L);
        assertThat(InsightsService.median(List.of(4L, 1L, 3L, 2L))).isEqualTo(2L);   // (2 + 3) / 2, rounded down
        assertThat(InsightsService.median(List.of())).isNull();
    }

    @Test
    void daysBetweenIsNeverNegative() {
        assertThat(InsightsService.daysBetween(NOW.plus(Duration.ofDays(3)), NOW)).isZero();
        assertThat(InsightsService.daysBetween(null, NOW)).isZero();
        assertThat(InsightsService.daysBetween(daysAgo(5).minusSeconds(1), NOW)).isEqualTo(5);
    }
}
