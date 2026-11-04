package com.devpulse.github;

import com.devpulse.model.GitRepository;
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
import java.time.Instant;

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

    private MockRestServiceServer server;
    private GitHubClient client;

    @BeforeEach
    void setUp() {
        client = clientWithToken("");
    }

    /** Builds a client whose HTTP requests go to the fake server instead of the network. */
    private GitHubClient clientWithToken(String token) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new GitHubClient(builder, BASE_URL, token);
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
                235000, 812, Instant.parse("2026-10-16T09:12:00Z")));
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
        assertThat(e.getResetAt()).isAfter(Instant.now());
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
}
