package com.devpulse.github;

import com.devpulse.config.GitHubProperties;
import com.devpulse.model.FirstReview;
import com.devpulse.model.GitRepository;
import com.devpulse.model.Issue;
import com.devpulse.model.PullRequest;
import com.devpulse.model.PullRequestActivity;
import com.devpulse.model.ReviewActivity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /** GitHub's maximum page size for list endpoints. */
    static final int PER_PAGE = 100;

    /** Oldest first: if we hit the page limit, we keep the items that have waited longest. */
    private static final String ISSUES_URI =
            "/repos/{owner}/{name}/issues?state=open&sort=created&direction=asc&per_page={perPage}";
    private static final String PULLS_URI =
            "/repos/{owner}/{name}/pulls?state=open&sort=created&direction=asc&per_page={perPage}";
    /** All states, most recently updated first: new, changed, closed and merged PRs all surface here. */
    private static final String RECENT_PULLS_URI =
            "/repos/{owner}/{name}/pulls?state=all&sort=updated&direction=desc&per_page={perPage}";
    /** Reviews come back oldest first. */
    private static final String REVIEWS_URI =
            "/repos/{owner}/{name}/pulls/{number}/reviews?per_page={perPage}";

    /** Matches the next-page entry of a Link header, e.g. {@code <https://...&page=2>; rel="next"}. */
    private static final Pattern NEXT_LINK = Pattern.compile("<([^>]+)>\\s*;\\s*rel=\"next\"");

    private static final ParameterizedTypeReference<List<GitHubIssueResponse>> ISSUE_LIST =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<GitHubPullResponse>> PULL_LIST =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<GitHubReviewResponse>> REVIEW_LIST =
            new ParameterizedTypeReference<>() { };

    private final RestClient restClient;
    private final URI baseUri;
    private final int maxPages;
    private final Clock clock;

    /**
     * @param builder  Spring's pre-configured HTTP client builder (knows JSON, has our timeouts)
     * @param settings the github.* settings: API address, optional token, page limit. The token
     *                 raises the rate limit from 60 to 5,000 requests/hour; it is only ever sent to
     *                 the API address and is never logged.
     * @param clock    for turning a Retry-After delay into a time
     */
    public GitHubClient(RestClient.Builder builder, GitHubProperties settings, Clock clock) {
        if (settings.maxPages() < 1) {
            throw new IllegalArgumentException("github.max-pages must be at least 1");
        }
        String baseUrl = settings.apiBaseUrl();
        String token = settings.token();
        this.baseUri = URI.create(baseUrl);
        this.maxPages = settings.maxPages();
        this.clock = clock;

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

    // ================================================================ public API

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
            throw new GitHubApiException("Could not reach GitHub: " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw unreadable(e);
        }
        if (body == null) {
            throw new GitHubApiException("GitHub returned an empty response for " + owner + "/" + name);
        }
        return body.toModel();
    }

    /**
     * Open issues, oldest first, excluding pull requests. A repository with issues
     * disabled has no issues, so it returns an empty result rather than an error.
     */
    public PagedResult<Issue> fetchOpenIssues(String owner, String name) {
        PagedResult<GitHubIssueResponse> raw;
        try {
            raw = fetchPages(ISSUES_URI, owner, name, ISSUE_LIST);
        } catch (ResourceGoneException e) {
            return new PagedResult<>(List.of(), false);
        }
        List<Issue> issues = raw.items().stream()
                .filter(item -> !item.representsPullRequest())   // the issues endpoint mixes in PRs
                .map(GitHubIssueResponse::toModel)
                .toList();
        return new PagedResult<>(issues, raw.truncated());
    }

    /** Open pull requests, oldest first. */
    public PagedResult<PullRequest> fetchOpenPullRequests(String owner, String name) {
        PagedResult<GitHubPullResponse> raw = fetchPages(PULLS_URI, owner, name, PULL_LIST);
        return new PagedResult<>(raw.items().stream().map(GitHubPullResponse::toModel).toList(), raw.truncated());
    }

    /**
     * The 100 most recently updated pull requests in any state: one request. Run every sync, this
     * picks up every new PR and every PR that changed (marked ready, closed, merged) since last time.
     */
    public List<PullRequestActivity> fetchRecentPullRequests(String owner, String name) {
        List<GitHubPullResponse> body =
                send(restClient.get().uri(RECENT_PULLS_URI, owner, name, PER_PAGE), owner, name, PULL_LIST).getBody();
        if (body == null) {
            return List.of();
        }
        return body.stream()
                .filter(Objects::nonNull)
                .filter(pr -> pr.createdAt() != null)        // can't measure anything without a start time
                .map(GitHubPullResponse::toActivity)
                .toList();
    }

    /**
     * Every submitted review of a pull request, oldest first, in DevPulse's own shape. Pending reviews,
     * reviews without an id and states this version doesn't know are left out.
     * Reads the first 100 reviews (one request); pagination of reviews arrives in Milestone 8.
     *
     * @param author the pull request's author, to flag reviews they wrote on their own PR
     * @throws RepositoryNotFoundException if the repository or the pull request no longer exists
     */
    public List<ReviewActivity> fetchReviews(String owner, String name, int number, String author) {
        List<GitHubReviewResponse> body = send(restClient.get().uri(REVIEWS_URI, owner, name, number, PER_PAGE),
                owner, name, REVIEW_LIST).getBody();
        if (body == null) {
            return List.of();
        }
        return body.stream()
                .filter(Objects::nonNull)
                .map(review -> review.toActivity(author))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * The earliest submitted review by a human other than {@code author}, or empty if there's none yet.
     *
     * @throws RepositoryNotFoundException if the repository or the pull request no longer exists
     */
    public Optional<FirstReview> fetchFirstReview(String owner, String name, int number, String author) {
        return ReviewActivity.firstHumanReview(fetchReviews(owner, name, number, author));
    }

    // ================================================================ pagination

    /**
     * Fetch up to maxPages pages, following GitHub's Link header from one page to the next.
     *
     * We follow the link GitHub gives us instead of building "?page=2" ourselves, because that is
     * what GitHub documents and it keeps working if their URL format changes.
     */
    private <T> PagedResult<T> fetchPages(String uriTemplate, String owner, String name,
                                          ParameterizedTypeReference<List<T>> type) {
        List<T> items = new ArrayList<>();
        URI next = null;
        for (int page = 1; page <= maxPages; page++) {
            RestClient.RequestHeadersSpec<?> request = (page == 1)
                    ? restClient.get().uri(uriTemplate, owner, name, PER_PAGE)
                    : restClient.get().uri(next);
            ResponseEntity<List<T>> response = send(request, owner, name, type);

            List<T> body = response.getBody();
            if (body != null) {
                body.stream().filter(Objects::nonNull).forEach(items::add);
            }
            next = nextPageLink(response.getHeaders());
            if (next == null) {
                return new PagedResult<>(items, false);      // that was the last page
            }
        }
        log.info("Stopped after {} pages for {}/{}; results are truncated", maxPages, owner, name);
        return new PagedResult<>(items, true);
    }

    private <T> ResponseEntity<List<T>> send(RestClient.RequestHeadersSpec<?> request, String owner, String name,
                                             ParameterizedTypeReference<List<T>> type) {
        try {
            return request.retrieve()
                    .onStatus(HttpStatusCode::isError, (req, response) -> handleError(response, owner, name))
                    .toEntity(type);
        } catch (ResourceAccessException e) {
            throw new GitHubApiException("Could not reach GitHub: " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw unreadable(e);
        }
    }

    /**
     * GitHub answered successfully, but with a body that isn't the JSON we expect (a proxy's HTML
     * error page, a truncated response, an API change). Reported like any other GitHub failure
     * (502 to our clients) instead of escaping as an unexplained 500.
     */
    private static GitHubApiException unreadable(RestClientException e) {
        log.warn("Unreadable response from GitHub: {}", e.getMessage());
        return new GitHubApiException("GitHub returned a response DevPulse could not read", e);
    }

    /**
     * The next page's URL from the Link header, or null on the last page.
     *
     * SECURITY: every request carries our token, so we only follow links that point back to the
     * same scheme, host and port as the configured GitHub API. A link anywhere else is refused,
     * which stops a bad or tampered response from sending our token to another server.
     */
    private URI nextPageLink(HttpHeaders headers) {
        List<String> values = headers.getOrEmpty(HttpHeaders.LINK);
        if (values.isEmpty()) {
            return null;
        }
        Matcher matcher = NEXT_LINK.matcher(String.join(",", values));
        if (!matcher.find()) {
            return null;
        }

        URI next;
        try {
            next = URI.create(matcher.group(1));
        } catch (IllegalArgumentException e) {
            throw new GitHubApiException("GitHub sent a malformed pagination link");
        }
        if (!sameOrigin(next, baseUri)) {
            throw new GitHubApiException("Refusing to follow a pagination link to another host: " + next.getHost());
        }
        return next;
    }

    private static boolean sameOrigin(URI a, URI b) {
        return a.getScheme() != null && a.getScheme().equalsIgnoreCase(b.getScheme())
                && a.getHost() != null && a.getHost().equalsIgnoreCase(b.getHost())
                && effectivePort(a) == effectivePort(b);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "http".equalsIgnoreCase(uri.getScheme()) ? 80 : 443;
    }

    // ================================================================ errors

    /** Turn GitHub's HTTP error codes into exceptions that mean something to our app. */
    private void handleError(ClientHttpResponse response, String owner, String name) throws IOException {
        int status = response.getStatusCode().value();
        HttpHeaders headers = response.getHeaders();

        if (status == 404) {
            throw new RepositoryNotFoundException(owner, name);
        }
        if (status == 410) {
            throw new ResourceGoneException(owner, name);     // e.g. issues are disabled for this repo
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

    /** HTTP 410 Gone. Only meaningful inside this class, so it's private. */
    private static final class ResourceGoneException extends GitHubApiException {
        ResourceGoneException(String owner, String name) {
            super("GitHub returned HTTP 410 (gone) for " + owner + "/" + name);
        }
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
    private Instant parseRetryAfter(String header) {
        try {
            return clock.instant().plusSeconds(Long.parseLong(header.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
