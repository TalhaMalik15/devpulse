package com.devpulse.github;

import com.devpulse.model.GitRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;

/**
 * The only class in DevPulse that talks to GitHub over HTTP.
 *
 * Keeping all GitHub calls here means:
 *  - the rest of the app never sees GitHub's JSON or HTTP errors, only our model and exceptions;
 *  - tests can replace this one class with a fake, so they never need the internet.
 *
 * Timeouts are set globally in application.properties (spring.http.client.*), so a slow
 * GitHub can never hang our server indefinitely.
 */
@Component
public class GitHubClient {

    private static final Logger log = LoggerFactory.getLogger(GitHubClient.class);

    private final RestClient restClient;

    /**
     * @param builder Spring's pre-configured HTTP client builder (knows JSON, has our timeouts)
     * @param baseUrl from application.properties: github.api-base-url
     * @param token   optional personal access token; raises the rate limit from 60 to 5,000 requests/hour.
     *                It is only ever sent to baseUrl and is never logged.
     */
    public GitHubClient(RestClient.Builder builder,
                        @Value("${github.api-base-url}") String baseUrl,
                        @Value("${github.token:}") String token) {
        builder.baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader(HttpHeaders.USER_AGENT, "DevPulse")   // GitHub asks every client to identify itself
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        if (token != null && !token.isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token.trim());
            log.info("GitHub token configured: rate limit is 5,000 requests/hour");
        } else {
            log.info("No GITHUB_TOKEN set: GitHub limits us to 60 requests/hour (see README)");
        }
        this.restClient = builder.build();
    }

    /**
     * Fetch one repository's metadata.
     *
     * @throws RepositoryNotFoundException if GitHub says 404
     * @throws GitHubRateLimitException    if we've used up our request quota
     * @throws GitHubApiException          for any other failure (GitHub down, bad token, no internet, ...)
     */
    public GitRepository fetchRepository(String owner, String name) {
        GitHubRepoResponse body;
        try {
            body = restClient.get()
                    .uri("/repos/{owner}/{name}", owner, name)   // values are URL-encoded, never pasted in raw
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> handleError(response, owner, name))
                    .body(GitHubRepoResponse.class);             // JSON -> Java record
        } catch (ResourceAccessException e) {
            // Network-level failure: DNS, timeout, no internet.
            throw new GitHubApiException("Could not reach GitHub: " + e.getMessage(), e);
        }
        if (body == null) {
            throw new GitHubApiException("GitHub returned an empty response for " + owner + "/" + name);
        }
        return body.toModel();
    }

    /** Turn GitHub's HTTP error codes into exceptions that mean something to our app. */
    private void handleError(ClientHttpResponse response, String owner, String name) throws IOException {
        int status = response.getStatusCode().value();
        HttpHeaders headers = response.getHeaders();

        if (status == 404) {
            throw new RepositoryNotFoundException(owner, name);
        }
        if (status == 401) {
            throw new GitHubApiException("GitHub rejected the access token (HTTP 401); check GITHUB_TOKEN");
        }

        // GitHub has two kinds of rate limit:
        //  - primary:   403 or 429 with x-ratelimit-remaining: 0 and x-ratelimit-reset: <unix time>
        //  - secondary: 403 or 429 with retry-after: <seconds>
        String retryAfter = headers.getFirst(HttpHeaders.RETRY_AFTER);
        boolean rateLimited = status == 429
                || (status == 403 && ("0".equals(headers.getFirst("x-ratelimit-remaining")) || retryAfter != null));
        if (rateLimited) {
            Instant resetAt = (retryAfter != null)
                    ? parseRetryAfter(retryAfter)
                    : parseEpochSeconds(headers.getFirst("x-ratelimit-reset"));
            throw new GitHubRateLimitException(resetAt);
        }

        throw new GitHubApiException("GitHub returned HTTP " + status + " for " + owner + "/" + name);
    }

    /** x-ratelimit-reset is seconds since 1970 (a Unix timestamp). Returns null if absent or malformed. */
    private static Instant parseEpochSeconds(String header) {
        if (header == null) {
            return null;
        }
        try {
            return Instant.ofEpochSecond(Long.parseLong(header.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** retry-after is a number of seconds to wait. Returns null if malformed. */
    private static Instant parseRetryAfter(String header) {
        try {
            return Instant.now().plusSeconds(Long.parseLong(header.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
