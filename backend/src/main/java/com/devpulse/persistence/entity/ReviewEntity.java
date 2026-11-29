package com.devpulse.persistence.entity;

import com.devpulse.model.ReviewActivity;
import com.devpulse.model.ReviewState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * A row of the review table (created by Flyway V4): one submitted review of a stored pull request.
 *
 * The pull request is referenced by its id rather than as a JPA relationship, because pull requests
 * are written with plain SQL (ADR 007). The database still enforces the relationship with a foreign
 * key, and deletes a pull request's reviews with it.
 */
@Entity
@Table(name = "review")
public class ReviewEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "github_id", nullable = false, unique = true)
    private long githubId;

    @Column(name = "pull_request_id", nullable = false)
    private long pullRequestId;

    @Column(name = "reviewer_login", nullable = false, length = 100)
    private String reviewerLogin;

    @Column(name = "reviewer_association", length = 32)
    private String reviewerAssociation;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 24)
    private ReviewState state;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "reviewer_is_bot", nullable = false)
    private boolean reviewerIsBot;

    @Column(name = "reviewer_is_author", nullable = false)
    private boolean reviewerIsAuthor;

    protected ReviewEntity() {
        // for JPA
    }

    public ReviewEntity(long pullRequestId, ReviewActivity review) {
        this.githubId = review.githubId();
        this.pullRequestId = pullRequestId;
        update(review);
    }

    /** GitHub can change a review later (most often: it gets dismissed); keep the latest version. */
    public void update(ReviewActivity review) {
        this.reviewerLogin = truncate(review.reviewerLogin(), 100);
        this.reviewerAssociation = truncate(review.reviewerAssociation(), 32);
        this.state = review.state();
        this.submittedAt = review.submittedAt();
        this.reviewerIsBot = review.reviewerIsBot();
        this.reviewerIsAuthor = review.reviewerIsAuthor();
    }

    public ReviewActivity toActivity() {
        return new ReviewActivity(githubId, reviewerLogin, reviewerAssociation, state, submittedAt,
                reviewerIsBot, reviewerIsAuthor);
    }

    public Long getId() {
        return id;
    }

    public long getGithubId() {
        return githubId;
    }

    public long getPullRequestId() {
        return pullRequestId;
    }

    private static String truncate(String value, int max) {
        return (value != null && value.length() > max) ? value.substring(0, max) : value;
    }
}
