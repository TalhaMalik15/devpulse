package com.devpulse.reviews;

import com.devpulse.config.HistoryProperties;
import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.PullRequestStore.ReviewAggregates;
import com.devpulse.persistence.PullRequestStore.ReviewerCount;
import com.devpulse.persistence.PullRequestStore.WaitingPullRequest;
import com.devpulse.service.InvalidParameterException;
import com.devpulse.service.InvalidRepositoryNameException;
import com.devpulse.service.RepositoryNotTrackedException;
import com.devpulse.testsupport.InMemoryTrackedRepositoryStore;
import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReviewAnalyticsServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    private InMemoryTrackedRepositoryStore tracked;
    private PullRequestStore pullRequests;
    private ReviewAnalyticsService service;

    @BeforeEach
    void setUp() {
        tracked = InMemoryTrackedRepositoryStore.with("facebook/react");
        pullRequests = mock(PullRequestStore.class);
        service = new ReviewAnalyticsService(tracked, pullRequests, new MutableClock(NOW), new HistoryProperties(365, 90));
        when(pullRequests.aggregates(anyLong(), eq(NOW.minus(Duration.ofDays(30)))))
                .thenReturn(new ReviewAggregates(10, 7, 6, 2, 1, 5400.0, 3600.0, 36000.0));
    }

    @Test
    void reportConvertsSecondsToRoundedHours() {
        ReviewReport report = service.report("facebook", "react", 30);

        assertThat(report.repository()).isEqualTo("facebook/react");
        assertThat(report.since()).isEqualTo(NOW.minus(Duration.ofDays(30)));
        assertThat(report.pullRequestsOpened()).isEqualTo(10);
        assertThat(report.pullRequestsReviewed()).isEqualTo(7);
        assertThat(report.awaitingFirstReview()).isEqualTo(2);
        assertThat(report.notYetChecked()).isEqualTo(1);
        assertThat(report.averageHoursToFirstReview()).isEqualTo(1.5);
        assertThat(report.medianHoursToFirstReview()).isEqualTo(1.0);
        assertThat(report.p90HoursToFirstReview()).isEqualTo(10.0);
    }

    @Test
    void reportIncludesReviewersAndWaitingTimes() {
        when(pullRequests.topFirstReviewers(anyLong(), eq(NOW.minus(Duration.ofDays(30))), anyInt()))
                .thenReturn(List.of(new ReviewerCount("bob", 4)));
        when(pullRequests.longestWaiting(anyLong(), eq(NOW.minus(Duration.ofDays(30))), anyInt()))
                .thenReturn(List.of(new WaitingPullRequest(7, "Fix", "alice", NOW.minus(Duration.ofMinutes(90)))));

        ReviewReport report = service.report("facebook", "react", 30);

        assertThat(report.topFirstReviewers()).containsExactly(new ReviewerCount("bob", 4));
        assertThat(report.longestWaiting()).hasSize(1);
        assertThat(report.longestWaiting().get(0).hoursWaiting()).isEqualTo(1.5);
    }

    @Test
    void noReviewedPullRequestsMeansNullHours() {
        when(pullRequests.aggregates(anyLong(), eq(NOW.minus(Duration.ofDays(7)))))
                .thenReturn(new ReviewAggregates(0, 0, 0, 0, 0, null, null, null));

        ReviewReport report = service.report("facebook", "react", 7);

        assertThat(report.medianHoursToFirstReview()).isNull();
        assertThat(report.averageHoursToFirstReview()).isNull();
    }

    @Test
    void untrackedRepositoryIsRejected() {
        assertThrows(RepositoryNotTrackedException.class, () -> service.report("nobody", "nothing", 30));
        verifyNoInteractions(pullRequests);
    }

    @Test
    void daysOutsideTheRangeAreRejected() {
        assertThrows(InvalidParameterException.class, () -> service.report("facebook", "react", 0));
        assertThrows(InvalidParameterException.class, () -> service.report("facebook", "react", 91));
    }

    @Test
    void invalidNameIsRejected() {
        assertThrows(InvalidRepositoryNameException.class, () -> service.report("facebook", "..", 30));
    }

    @Test
    void hoursRoundToOneDecimalAndAreNeverNegative() {
        assertThat(ReviewAnalyticsService.hours(5400)).isEqualTo(1.5);
        assertThat(ReviewAnalyticsService.hours(3599)).isEqualTo(1.0);
        assertThat(ReviewAnalyticsService.hours(-100)).isEqualTo(0.0);
        assertThat(ReviewAnalyticsService.hoursOrNull(null)).isNull();
    }
}
