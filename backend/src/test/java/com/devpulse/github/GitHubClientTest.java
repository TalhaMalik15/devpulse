package com.devpulse.github;

import com.devpulse.config.GitHubProperties;
import com.devpulse.model.FirstReview;
import com.devpulse.model.GitRepository;
import com.devpulse.model.Issue;
import com.devpulse.model.PullRequest;
import com.devpulse.model.PullRequestActivity;
import com.devpulse.model.ReviewActivity;
import com.devpulse.model.ReviewState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Tests GitHubClient against a FAKE GitHub: MockRestServiceServer intercepts every HTTP
 * request, checks it, and returns whatever response we script. No internet needed.
 */
class GitHubClientTest {

    private static final String BASE_URL = "https://api.github.com";
    private static final String REACT_URL = BASE_URL + "/repos/facebook/react";

    /** Trimmed-down copy of what GitHub really returns, including fields we ignore. */
    private static final String REACT_JSON = """
            {
              "id": 10270250,
              "name": "react",
              "owner": { "login": "facebook", "id": 69631, "type": "Organization" },
              "private": false,
              "html_url": "https://github.com/facebook/react",
              "stargazers_count": 235000,
              "open_issues_count": 812,
              "pushed_at": "2026-10-16T09:12:00Z",
              "language": "JavaScript"
            }
            """;

    /** A fixed clock, so times computed from headers can be checked exactly. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);

    private MockRestServiceServer server;
    private GitHubClient client;

    @BeforeEach
    void setUp() {
        client = clientWithToken("");
    }

    /** Builds a client whose HTTP requests go to the fake server instead of the network. */
    private GitHubClient clientWithToken(String token) {
        return newClient(token, 3);
    }

    private GitHubClient newClient(String token, int maxPages) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new GitHubClient(builder, new GitHubProperties(BASE_URL, token, maxPages), CLOCK);
    }

    // ---------------------------------------------------------------- success

    @Test
    void parsesRepositoryIntoOurModel() {
        server.expect(requestTo(REACT_URL))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.USER_AGENT, "DevPulse"))
                .andExpect(header("X-GitHub-Api-Version", "2022-11-28"))
                .andRespond(withSuccess(REACT_JSON, MediaType.APPLICATION_JSON));

        GitRepository repo = client.fetchRepository("facebook", "react");

        assertThat(repo).isEqualTo(new GitRepository(
                "facebook", "react", "https://github.com/facebook/react",
                235000, 812, Instant.parse("2026-10-16T09:12:00Z"),
                10270250L, null, null));          // GitHub's permanent id; this sample has no branch or visibility
        server.verify();
    }

    @Test
    void handlesMissingOptionalFields() {
        server.expect(requestTo(BASE_URL + "/repos/someone/empty-repo"))
                .andRespond(withSuccess("""
                        { "name": "empty-repo", "owner": { "login": "someone" } }
                        """, MediaType.APPLICATION_JSON));

        GitRepository repo = client.fetchRepository("someone", "empty-repo");

        assertThat(repo.name()).isEqualTo("empty-repo");
        assertThat(repo.stars()).isZero();
        assertThat(repo.openIssuesCount()).isZero();
        assertThat(repo.lastUpdatedAt()).isNull();
    }

    @Test
    void emptyResponseBodyIsAnError() {
        server.expect(requestTo(REACT_URL)).andRespond(withSuccess());

        assertThrows(GitHubApiException.class, () -> client.fetchRepository("facebook", "react"));
    }

    // ---------------------------------------------------------------- token handling

    @Test
    void sendsNoAuthorizationHeaderWithoutToken() {
        server.expect(requestTo(REACT_URL))
                .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andRespond(withSuccess(REACT_JSON, MediaType.APPLICATION_JSON));

        client.fetchRepository("facebook", "react");
        server.verify();
    }

    @Test
    void sendsBearerTokenWhenConfigured() {
        GitHubClient withToken = clientWithToken("test-token");
        server.expect(requestTo(REACT_URL))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-token"))
                .andRespond(withSuccess(REACT_JSON, MediaType.APPLICATION_JSON));

        withToken.fetchRepository("facebook", "react");
        server.verify();
    }

    @Test
    void rejectedTokenIsReportedClearly() {
        server.expect(requestTo(REACT_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        GitHubApiException e = assertThrows(GitHubApiException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e.getMessage()).contains("GITHUB_TOKEN");
    }

    // ---------------------------------------------------------------- errors

    @Test
    void notFoundBecomesRepositoryNotFoundException() {
        server.expect(requestTo(BASE_URL + "/repos/nobody/nothing")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(RepositoryNotFoundException.class, () -> client.fetchRepository("nobody", "nothing"));
    }

    @Test
    void primaryRateLimitIsDetectedWithResetTime() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("x-ratelimit-remaining", "0");
        headers.add("x-ratelimit-reset", "1798761600");
        server.expect(requestTo(REACT_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN).headers(headers));

        GitHubRateLimitException e = assertThrows(GitHubRateLimitException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e.getResetAt()).isEqualTo(Instant.ofEpochSecond(1798761600));
    }

    @Test
    void secondaryRateLimitUsesRetryAfter() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.RETRY_AFTER, "60");
        server.expect(requestTo(REACT_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN).headers(headers));

        GitHubRateLimitException e = assertThrows(GitHubRateLimitException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e.getResetAt()).isEqualTo(CLOCK.instant().plusSeconds(60));
    }

    @Test
    void tooManyRequestsIsARateLimit() {
        server.expect(requestTo(REACT_URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThrows(GitHubRateLimitException.class, () -> client.fetchRepository("facebook", "react"));
    }

    @Test
    void forbiddenWithoutRateLimitHeadersIsAGeneralError() {
        server.expect(requestTo(REACT_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        GitHubApiException e = assertThrows(GitHubApiException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e).isNotInstanceOf(GitHubRateLimitException.class);
    }

    @Test
    void serverErrorBecomesGitHubApiException() {
        server.expect(requestTo(REACT_URL)).andRespond(withServerError());

        GitHubApiException e = assertThrows(GitHubApiException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e.getMessage()).contains("500");
    }

    @Test
    void networkFailureBecomesGitHubApiException() {
        server.expect(requestTo(REACT_URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

        GitHubApiException e = assertThrows(GitHubApiException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e.getCause()).isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void invalidJsonBecomesGitHubApiException() {
        server.expect(requestTo(REACT_URL)).andRespond(withSuccess("<html>Bad gateway</html>", MediaType.APPLICATION_JSON));

        GitHubApiException e = assertThrows(GitHubApiException.class,
                () -> client.fetchRepository("facebook", "react"));
        assertThat(e.getMessage()).doesNotContain("<html>");   // nothing from the body leaks into our message
    }

    // ================================================================ issues and pull requests

    private static final String ISSUES_PAGE_1 =
            BASE_URL + "/repos/facebook/react/issues?state=open&sort=created&direction=asc&per_page=100";
    private static final String ISSUES_PAGE_2 =
            BASE_URL + "/repositories/10270250/issues?state=open&sort=created&direction=asc&per_page=100&page=2";
    private static final String PULLS_PAGE_1 =
            BASE_URL + "/repos/facebook/react/pulls?state=open&sort=created&direction=asc&per_page=100";

    /** A Link header the way GitHub formats it, pointing at the given next page. */
    private static HttpHeaders linkTo(String nextUrl) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.LINK, "<" + nextUrl + ">; rel=\"next\", <" + nextUrl + ">; rel=\"last\"");
        return headers;
    }

    private static String issueJson(int number) {
        return """
                {"number": %d, "title": "Issue %d", "user": {"login": "alice"},
                 "html_url": "https://github.com/facebook/react/issues/%d",
                 "created_at": "2026-09-01T00:00:00Z", "updated_at": "2026-10-01T00:00:00Z",
                 "comments": 4, "labels": [{"name": "bug"}, {"name": "help wanted"}]}
                """.formatted(number, number, number);
    }

    /** What GitHub's issues endpoint returns for a pull request: an issue with a "pull_request" field. */
    private static String pullRequestDisguisedAsIssueJson(int number) {
        return """
                {"number": %d, "title": "PR %d", "user": {"login": "bob"},
                 "pull_request": {"url": "https://api.github.com/repos/facebook/react/pulls/%d"}}
                """.formatted(number, number, number);
    }

    @Test
    void issuesFollowPaginationAndExcludePullRequests() {
        server.expect(requestTo(ISSUES_PAGE_1))
                .andRespond(withSuccess("[" + issueJson(1) + "," + pullRequestDisguisedAsIssueJson(2) + "]",
                        MediaType.APPLICATION_JSON).headers(linkTo(ISSUES_PAGE_2)));
        server.expect(requestTo(ISSUES_PAGE_2))
                .andRespond(withSuccess("[" + issueJson(3) + "]", MediaType.APPLICATION_JSON));   // no Link: last page

        PagedResult<Issue> result = client.fetchOpenIssues("facebook", "react");

        assertThat(result.items()).extracting(Issue::number).containsExactly(1, 3);
        assertThat(result.truncated()).isFalse();
        Issue first = result.items().get(0);
        assertThat(first.author()).isEqualTo("alice");
        assertThat(first.comments()).isEqualTo(4);
        assertThat(first.labels()).containsExactly("bug", "help wanted");
        assertThat(first.createdAt()).isEqualTo(Instant.parse("2026-09-01T00:00:00Z"));
        server.verify();
    }

    @Test
    void stopsAtPageLimitAndReportsTruncation() {
        GitHubClient onePage = newClient("", 1);
        server.expect(requestTo(ISSUES_PAGE_1))
                .andRespond(withSuccess("[" + issueJson(1) + "]", MediaType.APPLICATION_JSON)
                        .headers(linkTo(ISSUES_PAGE_2)));

        PagedResult<Issue> result = onePage.fetchOpenIssues("facebook", "react");

        assertThat(result.items()).hasSize(1);
        assertThat(result.truncated()).isTrue();
        server.verify();                           // page 2 was never requested
    }

    @Test
    void refusesPaginationLinkToAnotherHost() {
        // If we followed this, our GitHub token would be sent to evil.example.com.
        server.expect(requestTo(ISSUES_PAGE_1))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON)
                        .headers(linkTo("https://evil.example.com/steal?page=2")));

        GitHubApiException e = assertThrows(GitHubApiException.class,
                () -> client.fetchOpenIssues("facebook", "react"));
        assertThat(e.getMessage()).contains("another host");
        server.verify();
    }

    @Test
    void refusesPaginationLinkThatDowngradesToHttp() {
        server.expect(requestTo(ISSUES_PAGE_1))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON)
                        .headers(linkTo("http://api.github.com/repositories/1/issues?page=2")));

        assertThrows(GitHubApiException.class, () -> client.fetchOpenIssues("facebook", "react"));
    }

    @Test
    void repositoryWithIssuesDisabledHasNoIssues() {
        server.expect(requestTo(ISSUES_PAGE_1)).andRespond(withStatus(HttpStatus.GONE));

        PagedResult<Issue> result = client.fetchOpenIssues("facebook", "react");

        assertThat(result.items()).isEmpty();
        assertThat(result.truncated()).isFalse();
    }

    @Test
    void emptyListMeansNoIssues() {
        server.expect(requestTo(ISSUES_PAGE_1)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        PagedResult<Issue> result = client.fetchOpenIssues("facebook", "react");

        assertThat(result.items()).isEmpty();
        assertThat(result.truncated()).isFalse();
    }

    @Test
    void invalidJsonInAListBecomesGitHubApiException() {
        server.expect(requestTo(ISSUES_PAGE_1)).andRespond(withSuccess("[{\"number\": ", MediaType.APPLICATION_JSON));

        assertThrows(GitHubApiException.class, () -> client.fetchOpenIssues("facebook", "react"));
    }

    @Test
    void issuesForUnknownRepoAreNotFound() {
        server.expect(requestTo(BASE_URL + "/repos/nobody/nothing/issues?state=open&sort=created&direction=asc&per_page=100"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(RepositoryNotFoundException.class, () -> client.fetchOpenIssues("nobody", "nothing"));
    }

    @Test
    void rateLimitOnALaterPageFailsTheWholeRequest() {
        HttpHeaders limited = new HttpHeaders();
        limited.add("x-ratelimit-remaining", "0");
        server.expect(requestTo(ISSUES_PAGE_1))
                .andRespond(withSuccess("[" + issueJson(1) + "]", MediaType.APPLICATION_JSON)
                        .headers(linkTo(ISSUES_PAGE_2)));
        server.expect(requestTo(ISSUES_PAGE_2)).andRespond(withStatus(HttpStatus.FORBIDDEN).headers(limited));

        // Half a list would make the analytics silently wrong, so the whole call fails.
        assertThrows(GitHubRateLimitException.class, () -> client.fetchOpenIssues("facebook", "react"));
    }

    @Test
    void issueWithMissingOptionalFieldsIsHandled() {
        server.expect(requestTo(ISSUES_PAGE_1))
                .andRespond(withSuccess("[{\"number\": 9, \"title\": \"Orphan\", \"user\": null, \"labels\": null}]",
                        MediaType.APPLICATION_JSON));

        Issue issue = client.fetchOpenIssues("facebook", "react").items().get(0);

        assertThat(issue.author()).isNull();
        assertThat(issue.labels()).isEmpty();
        assertThat(issue.createdAt()).isNull();
    }

    @Test
    void pullRequestsAreParsedWithReviewers() {
        server.expect(requestTo(PULLS_PAGE_1))
                .andRespond(withSuccess("""
                        [{"number": 42, "title": "Add feature", "user": {"login": "bob"},
                          "html_url": "https://github.com/facebook/react/pull/42",
                          "created_at": "2026-10-20T00:00:00Z", "updated_at": "2026-10-25T00:00:00Z",
                          "draft": false,
                          "requested_reviewers": [{"login": "carol"}],
                          "requested_teams": [{"slug": "core-team"}]},
                         {"number": 43, "title": "WIP", "user": {"login": "dan"}, "draft": true,
                          "requested_reviewers": [], "requested_teams": []}]
                        """, MediaType.APPLICATION_JSON));

        PagedResult<PullRequest> result = client.fetchOpenPullRequests("facebook", "react");

        assertThat(result.items()).hasSize(2);
        PullRequest pr = result.items().get(0);
        assertThat(pr.number()).isEqualTo(42);
        assertThat(pr.author()).isEqualTo("bob");
        assertThat(pr.draft()).isFalse();
        assertThat(pr.requestedReviewers()).containsExactly("carol");
        assertThat(pr.requestedTeams()).containsExactly("core-team");
        assertThat(result.items().get(1).draft()).isTrue();
    }

    // ================================================================ review turnaround

    private static final String RECENT_PULLS =
            BASE_URL + "/repos/facebook/react/pulls?state=all&sort=updated&direction=desc&per_page=100";
    private static final String REVIEWS_42 = BASE_URL + "/repos/facebook/react/pulls/42/reviews?per_page=100";

    @Test
    void recentPullRequestsIncludeClosedAndMergedOnesInOneRequest() {
        server.expect(requestTo(RECENT_PULLS))
                .andRespond(withSuccess("""
                        [{"number": 42, "title": "Merged one", "user": {"login": "bob"}, "draft": false,
                          "created_at": "2026-10-20T00:00:00Z", "closed_at": "2026-10-22T00:00:00Z",
                          "merged_at": "2026-10-22T00:00:00Z"},
                         {"number": 43, "title": "Still open", "user": {"login": "dan"}, "draft": true,
                          "created_at": "2026-10-25T00:00:00Z", "closed_at": null, "merged_at": null},
                         {"number": 44, "title": "No creation time"}]
                        """, MediaType.APPLICATION_JSON).headers(linkTo(BASE_URL + "/repositories/1/pulls?page=2")));

        List<PullRequestActivity> prs = client.fetchRecentPullRequests("facebook", "react");

        assertThat(prs).extracting(PullRequestActivity::number).containsExactly(42, 43);   // #44 skipped
        assertThat(prs.get(0).mergedAt()).isEqualTo(Instant.parse("2026-10-22T00:00:00Z"));
        assertThat(prs.get(1).closedAt()).isNull();
        assertThat(prs.get(1).draft()).isTrue();
        server.verify();                     // exactly one request, even though a next page exists
    }

    @Test
    void firstReviewIgnoresTheAuthorBotsAndPendingReviews() {
        server.expect(requestTo(REVIEWS_42))
                .andRespond(withSuccess("""
                        [{"id": 1, "user": {"login": "copilot-pull-request-reviewer[bot]", "type": "Bot"},
                          "state": "COMMENTED", "submitted_at": "2026-10-20T00:01:00Z"},
                         {"id": 2, "user": {"login": "some-ci", "type": "Bot"},
                          "state": "APPROVED", "submitted_at": "2026-10-20T00:02:00Z"},
                         {"id": 3, "user": {"login": "Bob", "type": "User"},
                          "state": "COMMENTED", "submitted_at": "2026-10-20T01:00:00Z"},
                         {"id": 4, "user": {"login": "carol", "type": "User"}, "state": "PENDING"},
                         {"id": 5, "user": {"login": "carol", "type": "User"}, "author_association": "MEMBER",
                          "state": "CHANGES_REQUESTED", "submitted_at": "2026-10-20T05:00:00Z"},
                         {"id": 6, "user": {"login": "dan", "type": "User"}, "author_association": "CONTRIBUTOR",
                          "state": "APPROVED", "submitted_at": "2026-10-20T03:00:00Z"}]
                        """, MediaType.APPLICATION_JSON));

        // "bob" is the author (case doesn't matter), so his comment on his own PR doesn't count.
        Optional<FirstReview> first = client.fetchFirstReview("facebook", "react", 42, "bob");

        assertThat(first).contains(new FirstReview("dan", Instant.parse("2026-10-20T03:00:00Z")));
    }

    @Test
    void allSubmittedReviewsAreReturnedWithWhoWroteThem() {
        server.expect(requestTo(REVIEWS_42))
                .andRespond(withSuccess("""
                        [{"id": 11, "user": {"login": "renovate[bot]", "type": "Bot"},
                          "state": "COMMENTED", "submitted_at": "2026-10-20T00:01:00Z"},
                         {"id": 12, "user": {"login": "bob", "type": "User"}, "author_association": "OWNER",
                          "state": "COMMENTED", "submitted_at": "2026-10-20T00:30:00Z"},
                         {"id": 13, "user": {"login": "carol", "type": "User"}, "state": "PENDING"},
                         {"id": 14, "user": {"login": "dan", "type": "User"}, "author_association": "MEMBER",
                          "state": "DISMISSED", "submitted_at": "2026-10-20T02:00:00Z"},
                         {"id": 15, "user": {"login": "erin", "type": "User"},
                          "state": "SOMETHING_NEW", "submitted_at": "2026-10-20T03:00:00Z"},
                         {"user": {"login": "frank", "type": "User"},
                          "state": "APPROVED", "submitted_at": "2026-10-20T04:00:00Z"}]
                        """, MediaType.APPLICATION_JSON));

        List<ReviewActivity> reviews = client.fetchReviews("facebook", "react", 42, "bob");

        // Pending (no submission), unknown state and missing id are left out; the rest keep their flags.
        assertThat(reviews).extracting(ReviewActivity::githubId).containsExactly(11L, 12L, 14L);
        assertThat(reviews.get(0).reviewerIsBot()).isTrue();
        assertThat(reviews.get(1).reviewerIsAuthor()).isTrue();
        assertThat(reviews.get(1).reviewerAssociation()).isEqualTo("OWNER");
        assertThat(reviews.get(2).state()).isEqualTo(ReviewState.DISMISSED);
        assertThat(reviews.get(2).isHumanReviewOfSomeoneElse()).isTrue();
    }

    @Test
    void noQualifyingReviewMeansEmpty() {
        server.expect(requestTo(REVIEWS_42)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.fetchFirstReview("facebook", "react", 42, "bob")).isEmpty();
    }

    @Test
    void reviewsOfDeletedPullRequestAreNotFound() {
        server.expect(requestTo(REVIEWS_42)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(RepositoryNotFoundException.class, () -> client.fetchFirstReview("facebook", "react", 42, "bob"));
    }
}
