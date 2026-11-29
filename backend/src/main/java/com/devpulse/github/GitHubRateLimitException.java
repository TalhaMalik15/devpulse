package com.devpulse.github;

import java.time.Instant;

/**
 * We've used up GitHub's request quota (60/hour without a token, 5,000/hour with one).
 */
public class GitHubRateLimitException extends GitHubApiException {

    private final Instant resetAt;

    /** @param resetAt when the quota refills, or null if GitHub didn't say */
    public GitHubRateLimitException(Instant resetAt) {
        super(resetAt != null
                ? "GitHub rate limit exceeded; resets at " + resetAt
                : "GitHub rate limit exceeded");
        this.resetAt = resetAt;
    }

    public Instant getResetAt() {
        return resetAt;
    }
}
