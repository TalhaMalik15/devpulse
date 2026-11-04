package com.devpulse.controller;

import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.insights.InsightsService;
import com.devpulse.insights.IssueView;
import com.devpulse.insights.OpenItems;
import com.devpulse.insights.PullRequestView;
import com.devpulse.insights.RepositorySummary;
import com.devpulse.service.InvalidRepositoryNameException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tests the analytics endpoints' URLs, query parameters, JSON shape and error mapping. */
@WebMvcTest(InsightsController.class)
class InsightsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InsightsService insights;

    private static final Instant CREATED = Instant.parse("2026-10-01T00:00:00Z");

    @Test
    void issuesReturnsCountTruncationAndItems() throws Exception {
        IssueView issue = new IssueView(7, "Crash on start", "alice", "https://github.com/o/r/issues/7",
                CREATED, CREATED, 3, List.of("bug"), 34, 34, true);
        when(insights.openIssues("o", "r", false)).thenReturn(OpenItems.of(List.of(issue), false));

        mockMvc.perform(get("/api/repositories/o/r/issues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.truncated").value(false))
                .andExpect(jsonPath("$.items[0].number").value(7))
                .andExpect(jsonPath("$.items[0].labels[0]").value("bug"))
                .andExpect(jsonPath("$.items[0].ageDays").value(34))
                .andExpect(jsonPath("$.items[0].stale").value(true))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-10-01T00:00:00Z"));
    }

    @Test
    void staleParameterIsPassedThrough() throws Exception {
        when(insights.openIssues("o", "r", true)).thenReturn(OpenItems.of(List.of(), false));

        mockMvc.perform(get("/api/repositories/o/r/issues?stale=true")).andExpect(status().isOk());

        verify(insights).openIssues("o", "r", true);
    }

    @Test
    void pullsParametersArePassedThrough() throws Exception {
        PullRequestView pr = new PullRequestView(42, "Add feature", "bob", "u", CREATED, CREATED, false,
                List.of("carol"), List.of(), 34, 2, true, false);
        when(insights.openPullRequests("o", "r", true, false)).thenReturn(OpenItems.of(List.of(pr), false));

        mockMvc.perform(get("/api/repositories/o/r/pulls?waitingForReview=true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].waitingForReview").value(true))
                .andExpect(jsonPath("$.items[0].requestedReviewers[0]").value("carol"));
    }

    @Test
    void summaryReturnsAllFields() throws Exception {
        RepositorySummary summary = new RepositorySummary("o/r", Instant.parse("2026-11-04T12:00:00Z"),
                12, 4, 300L, 8, 1, 3, 2, 45L, 9L, 30, false);
        when(insights.summary("o", "r")).thenReturn(summary);

        mockMvc.perform(get("/api/repositories/o/r/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repository").value("o/r"))
                .andExpect(jsonPath("$.openIssues").value(12))
                .andExpect(jsonPath("$.pullRequestsWaitingForReview").value(3))
                .andExpect(jsonPath("$.medianOpenPullRequestAgeDays").value(9))
                .andExpect(jsonPath("$.staleThresholdDays").value(30));
    }

    @Test
    void unknownRepoReturns404() throws Exception {
        when(insights.summary("nobody", "nothing")).thenThrow(new RepositoryNotFoundException("nobody", "nothing"));

        mockMvc.perform(get("/api/repositories/nobody/nothing/summary"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidNameReturns400() throws Exception {
        when(insights.openIssues("-bad", "r", false)).thenThrow(new InvalidRepositoryNameException("Invalid owner"));

        mockMvc.perform(get("/api/repositories/-bad/r/issues"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rateLimitReturns503() throws Exception {
        when(insights.openPullRequests("o", "r", false, false)).thenThrow(new GitHubRateLimitException(null));

        mockMvc.perform(get("/api/repositories/o/r/pulls"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void nonBooleanQueryParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/repositories/o/r/pulls?waitingForReview=banana"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));   // same Problem Details shape as our own errors
    }
}
