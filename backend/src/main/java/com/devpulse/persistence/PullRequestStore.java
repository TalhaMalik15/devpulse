package com.devpulse.persistence;

import com.devpulse.model.FirstReview;
import com.devpulse.model.PullRequestActivity;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;

import static com.devpulse.persistence.DatabaseTimes.fromDb;
import static com.devpulse.persistence.DatabaseTimes.toDb;

/**
 * Reads and writes the pull_request table, including the review-turnaround analytics queries.
 *
 * The analytics are done IN the database with aggregate SQL (COUNT, AVG, PERCENTILE_CONT,
 * GROUP BY), so only a handful of numbers travel to Java instead of every row.
 */
@Repository
public class PullRequestStore {

    static final int MAX_TITLE_LENGTH = 1024;
    static final int MAX_URL_LENGTH = 512;

    private final JdbcClient jdbc;

    public PullRequestStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ================================================================ writing (used by the sync)

    /** Same as {@link #upsert(long, PullRequestActivity, Instant)} without recording a sync time. */
    public void upsert(long repositoryId, PullRequestActivity pr) {
        upsert(repositoryId, pr, null);
    }

    /**
     * Insert a pull request, or refresh its title, state and timestamps if we've seen it before.
     * Review fields are never touched here, so a found first review is never lost. Values GitHub
     * didn't send (a null id, URL or update time) never overwrite ones already stored.
     *
     * Written as "update, else insert" rather than PostgreSQL's ON CONFLICT so the same SQL
     * runs on H2 in tests. Only one sync runs at a time, so there's no race between the two steps;
     * the UNIQUE constraints still guarantee no duplicates if that ever changed.
     *
     * @param syncedAt when this sync saw it; null to leave the stored value
     */
    public void upsert(long repositoryId, PullRequestActivity pr, Instant syncedAt) {
        String title = truncate(pr.title(), MAX_TITLE_LENGTH);
        int updated = jdbc.sql("""
                        UPDATE pull_request
                        SET title = :title, author = :author, draft = :draft,
                            closed_at = :closedAt, merged_at = :mergedAt, state = :state,
                            github_id = COALESCE(:githubId, github_id),
                            html_url = COALESCE(:htmlUrl, html_url),
                            updated_at = COALESCE(:updatedAt, updated_at),
                            last_synced_at = COALESCE(:syncedAt, last_synced_at)
                        WHERE repository_id = :repositoryId AND pr_number = :number
                        """)
                .param("title", title, Types.VARCHAR)
                .param("author", pr.author(), Types.VARCHAR)
                .param("draft", pr.draft())
                .param("closedAt", toDb(pr.closedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("mergedAt", toDb(pr.mergedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("state", pr.state().name())
                .param("githubId", pr.githubId(), Types.BIGINT)
                .param("htmlUrl", truncate(pr.htmlUrl(), MAX_URL_LENGTH), Types.VARCHAR)
                .param("updatedAt", toDb(pr.updatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("syncedAt", toDb(syncedAt), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("repositoryId", repositoryId)
                .param("number", pr.number())
                .update();
        if (updated > 0) {
            return;
        }
        try {
            jdbc.sql("""
                            INSERT INTO pull_request
                                (repository_id, pr_number, title, author, created_at, closed_at, merged_at, draft,
                                 state, github_id, html_url, updated_at, last_synced_at)
                            VALUES (:repositoryId, :number, :title, :author, :createdAt, :closedAt, :mergedAt, :draft,
                                    :state, :githubId, :htmlUrl, :updatedAt, :syncedAt)
                            """)
                    .param("repositoryId", repositoryId)
                    .param("number", pr.number())
                    .param("title", title, Types.VARCHAR)
                    .param("author", pr.author(), Types.VARCHAR)
                    .param("createdAt", toDb(pr.createdAt()))
                    .param("closedAt", toDb(pr.closedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                    .param("mergedAt", toDb(pr.mergedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                    .param("draft", pr.draft())
                    .param("state", pr.state().name())
                    .param("githubId", pr.githubId(), Types.BIGINT)
                    .param("htmlUrl", truncate(pr.htmlUrl(), MAX_URL_LENGTH), Types.VARCHAR)
                    .param("updatedAt", toDb(pr.updatedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                    .param("syncedAt", toDb(syncedAt), Types.TIMESTAMP_WITH_TIMEZONE)
                    .update();
        } catch (DuplicateKeyException e) {
            upsert(repositoryId, pr, syncedAt);   // inserted by someone else in between: update instead
        }
    }

    /** A pull request whose first review we still need to look up. */
    public record ReviewCandidate(long id, int number, String author, Instant createdAt, Instant closedAt) {
    }

    /**
     * Pull requests to check for a first review: not drafts, no review found yet, not finished
     * checking, created since {@code createdSince}. Never-checked ones come first (newest first),
     * then the ones checked longest ago, so every PR gets its turn across syncs.
     */
    public List<ReviewCandidate> findReviewCandidates(long repositoryId, Instant createdSince, int limit) {
        return jdbc.sql("""
                        SELECT id, pr_number, author, created_at, closed_at
                        FROM pull_request
                        WHERE repository_id = :repositoryId
                          AND created_at >= :since
                          AND draft = FALSE
                          AND first_review_at IS NULL
                          AND review_check_complete = FALSE
                        ORDER BY reviews_checked_at NULLS FIRST, created_at DESC
                        LIMIT :limit
                        """)
                .param("repositoryId", repositoryId)
                .param("since", toDb(createdSince))
                .param("limit", limit)
                .query((rs, n) -> new ReviewCandidate(rs.getLong("id"), rs.getInt("pr_number"),
                        rs.getString("author"), fromDb(rs, "created_at"), fromDb(rs, "closed_at")))
                .list();
    }

    /** Store the first review. It never changes afterwards, so the PR is never checked again. */
    public void recordFirstReview(long pullRequestId, FirstReview review, long secondsToFirstReview, Instant checkedAt) {
        jdbc.sql("""
                        UPDATE pull_request
                        SET first_review_at = :reviewedAt, first_reviewer = :reviewer,
                            seconds_to_first_review = :seconds,
                            reviews_checked_at = :checkedAt, review_check_complete = TRUE
                        WHERE id = :id
                        """)
                .param("reviewedAt", toDb(review.submittedAt()))
                .param("reviewer", review.reviewer())
                .param("seconds", secondsToFirstReview)
                .param("checkedAt", toDb(checkedAt))
                .param("id", pullRequestId)
                .update();
    }

    /** No review yet. {@code complete} = stop checking (e.g. the PR closed without one). */
    public void recordNoReviewYet(long pullRequestId, boolean complete, Instant checkedAt) {
        jdbc.sql("""
                        UPDATE pull_request
                        SET reviews_checked_at = :checkedAt, review_check_complete = :complete
                        WHERE id = :id
                        """)
                .param("checkedAt", toDb(checkedAt))
                .param("complete", complete)
                .param("id", pullRequestId)
                .update();
    }

    /** Retention: delete PRs that closed before {@code cutoff}. Open PRs are always kept. */
    public int deleteClosedBefore(Instant cutoff) {
        return jdbc.sql("DELETE FROM pull_request WHERE closed_at < :cutoff")
                .param("cutoff", toDb(cutoff))
                .update();
    }

    // ================================================================ analytics

    /**
     * Aggregates for PRs created since {@code since}. Seconds fields are null when no PR in the
     * window has been reviewed yet.
     */
    public record ReviewAggregates(
            int opened,
            int reviewed,
            int merged,
            int awaitingFirstReview,
            int notYetChecked,
            Double averageSecondsToFirstReview,
            Double medianSecondsToFirstReview,
            Double p90SecondsToFirstReview) {
    }

    public ReviewAggregates aggregates(long repositoryId, Instant since) {
        // SUM(CASE ...) counts rows matching a condition and is standard SQL on every database.
        // PERCENTILE_CONT ignores NULLs, so unreviewed PRs don't drag the median down to zero.
        return jdbc.sql("""
                        SELECT COUNT(*) AS opened,
                               SUM(CASE WHEN first_review_at IS NOT NULL THEN 1 ELSE 0 END) AS reviewed,
                               SUM(CASE WHEN merged_at IS NOT NULL THEN 1 ELSE 0 END) AS merged,
                               SUM(CASE WHEN closed_at IS NULL AND draft = FALSE AND first_review_at IS NULL
                                         AND reviews_checked_at IS NOT NULL THEN 1 ELSE 0 END) AS awaiting,
                               SUM(CASE WHEN draft = FALSE AND first_review_at IS NULL
                                         AND reviews_checked_at IS NULL THEN 1 ELSE 0 END) AS not_checked,
                               AVG(seconds_to_first_review) AS avg_seconds,
                               PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY seconds_to_first_review) AS median_seconds,
                               PERCENTILE_CONT(0.9) WITHIN GROUP (ORDER BY seconds_to_first_review) AS p90_seconds
                        FROM pull_request
                        WHERE repository_id = :repositoryId
                          AND created_at >= :since
                        """)
                .param("repositoryId", repositoryId)
                .param("since", toDb(since))
                .query((rs, n) -> new ReviewAggregates(
                        rs.getInt("opened"),
                        rs.getInt("reviewed"),        // SUM over zero rows is NULL; getInt turns it into 0
                        rs.getInt("merged"),
                        rs.getInt("awaiting"),
                        rs.getInt("not_checked"),
                        nullableDouble(rs, "avg_seconds"),
                        nullableDouble(rs, "median_seconds"),
                        nullableDouble(rs, "p90_seconds")))
                .single();
    }

    public record ReviewerCount(String reviewer, int firstReviews) {
    }

    /** Who does the first reviews: the people unblocking everyone else. */
    public List<ReviewerCount> topFirstReviewers(long repositoryId, Instant since, int limit) {
        return jdbc.sql("""
                        SELECT first_reviewer, COUNT(*) AS first_reviews
                        FROM pull_request
                        WHERE repository_id = :repositoryId
                          AND created_at >= :since
                          AND first_reviewer IS NOT NULL
                        GROUP BY first_reviewer
                        ORDER BY first_reviews DESC, first_reviewer
                        LIMIT :limit
                        """)
                .param("repositoryId", repositoryId)
                .param("since", toDb(since))
                .param("limit", limit)
                .query((rs, n) -> new ReviewerCount(rs.getString("first_reviewer"), rs.getInt("first_reviews")))
                .list();
    }

    public record WaitingPullRequest(int number, String title, String author, Instant createdAt) {
    }

    /** Open, ready PRs that were checked and still have no review: the ones waiting longest first. */
    public List<WaitingPullRequest> longestWaiting(long repositoryId, Instant since, int limit) {
        return jdbc.sql("""
                        SELECT pr_number, title, author, created_at
                        FROM pull_request
                        WHERE repository_id = :repositoryId
                          AND created_at >= :since
                          AND closed_at IS NULL
                          AND draft = FALSE
                          AND first_review_at IS NULL
                          AND reviews_checked_at IS NOT NULL
                        ORDER BY created_at
                        LIMIT :limit
                        """)
                .param("repositoryId", repositoryId)
                .param("since", toDb(since))
                .param("limit", limit)
                .query((rs, n) -> new WaitingPullRequest(rs.getInt("pr_number"), rs.getString("title"),
                        rs.getString("author"), fromDb(rs, "created_at")))
                .list();
    }

    // ================================================================ helpers

    private static String truncate(String value, int max) {
        return (value != null && value.length() > max) ? value.substring(0, max) : value;
    }

    private static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);
        return rs.wasNull() ? null : value;
    }
}
