package com.devpulse.reviews;

import com.devpulse.persistence.PullRequestStore;
import com.devpulse.persistence.PullRequestStore.ReviewAggregates;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.service.InvalidParameterException;
import com.devpulse.service.RepositoryNames;
import com.devpulse.service.RepositoryNotTrackedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Review-turnaround analytics from the stored pull-request data (no GitHub calls). */
@Service
public class ReviewAnalyticsService {

    static final int TOP_REVIEWERS = 5;
    static final int LONGEST_WAITING = 10;

    private final TrackedRepositoryStore trackedStore;
    private final PullRequestStore pullRequests;
    private final Clock clock;
    private final int maxDays;

    public ReviewAnalyticsService(TrackedRepositoryStore trackedStore,
                                  PullRequestStore pullRequests,
                                  Clock clock,
                                  @Value("${devpulse.history.max-days:90}") int maxDays) {
        this.trackedStore = trackedStore;
        this.pullRequests = pullRequests;
        this.clock = clock;
        this.maxDays = maxDays;
    }

    /**
     * @throws com.devpulse.service.InvalidRepositoryNameException if the name can't be a GitHub repository
     * @throws InvalidParameterException     if days is outside 1..maxDays
     * @throws RepositoryNotTrackedException if the repository isn't tracked
     */
    public ReviewReport report(String owner, String name, int days) {
        RepositoryNames.validate(owner, name);
        if (days < 1 || days > maxDays) {
            throw new InvalidParameterException("days must be between 1 and " + maxDays);
        }
        TrackedRepository repo = trackedStore.find(owner, name)
                .orElseThrow(() -> new RepositoryNotTrackedException(owner, name));

        Instant now = clock.instant();
        Instant since = now.minus(Duration.ofDays(days));
        ReviewAggregates a = pullRequests.aggregates(repo.id(), since);
        List<ReviewReport.WaitingPullRequestView> waiting = pullRequests.longestWaiting(repo.id(), since, LONGEST_WAITING)
                .stream()
                .map(w -> new ReviewReport.WaitingPullRequestView(w.number(), w.title(), w.author(), w.createdAt(),
                        hours((double) Duration.between(w.createdAt(), now).toSeconds())))
                .toList();

        return new ReviewReport(
                repo.fullName(), days, since, repo.trackedAt(),
                a.opened(), a.reviewed(), a.merged(), a.awaitingFirstReview(), a.notYetChecked(),
                hoursOrNull(a.averageSecondsToFirstReview()),
                hoursOrNull(a.medianSecondsToFirstReview()),
                hoursOrNull(a.p90SecondsToFirstReview()),
                pullRequests.topFirstReviewers(repo.id(), since, TOP_REVIEWERS),
                waiting);
    }

    /** Seconds to hours, rounded to one decimal place (e.g. 5400 s -> 1.5 h). Never negative. */
    static double hours(double seconds) {
        return Math.max(0, Math.round(seconds / 360.0) / 10.0);
    }

    static Double hoursOrNull(Double seconds) {
        return (seconds == null) ? null : hours(seconds);
    }
}
