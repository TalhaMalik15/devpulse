package com.devpulse.controller;

import com.devpulse.history.HistoryResponse;
import com.devpulse.history.HistoryService;
import com.devpulse.persistence.PullRequestStore.ReviewerCount;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.reviews.ReviewAnalyticsService;
import com.devpulse.reviews.ReviewReport;
import com.devpulse.persistence.SyncRun;
import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.service.InvalidParameterException;
import com.devpulse.service.RepositoryNotTrackedException;
import com.devpulse.sync.SyncInProgressException;
import com.devpulse.sync.SyncReport;
import com.devpulse.sync.SyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({SyncController.class, HistoryController.class, ReviewController.class})
class SyncAndHistoryControllerTest {

    @MockitoBean
    private ReviewAnalyticsService reviews;

    @Test
    void reviewsReturnsTheReport() throws Exception {
        ReviewReport report = new ReviewReport("facebook/react", 30, NOW, NOW, 10, 7, 6, 2, 1,
                1.5, 1.0, 10.0, List.of(new ReviewerCount("bob", 4)),
                List.of(new ReviewReport.WaitingPullRequestView(7, "Fix", "alice", NOW, 26.5)));
        when(reviews.report("facebook", "react", 30)).thenReturn(report);

        mockMvc.perform(get("/api/repositories/facebook/react/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medianHoursToFirstReview").value(1.0))
                .andExpect(jsonPath("$.notYetChecked").value(1))
                .andExpect(jsonPath("$.topFirstReviewers[0].reviewer").value("bob"))
                .andExpect(jsonPath("$.longestWaiting[0].hoursWaiting").value(26.5));
    }

    @Test
    void reviewsOfUntrackedRepoReturns404() throws Exception {
        when(reviews.report("nobody", "nothing", 30)).thenThrow(new RepositoryNotTrackedException("nobody", "nothing"));

        mockMvc.perform(get("/api/repositories/nobody/nothing/reviews")).andExpect(status().isNotFound());
    }

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SyncService sync;

    @MockitoBean
    private HistoryService history;

    // ---------------------------------------------------------------- sync

    @Test
    void syncNowReturnsTheReport() throws Exception {
        SyncRun ok = new SyncRun("facebook/react", NOW, NOW, SyncStatus.SUCCEEDED, null);
        when(sync.syncAll()).thenReturn(new SyncReport(NOW, NOW, 1, 0, 0, List.of(ok)));

        mockMvc.perform(post("/api/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.succeeded").value(1))
                .andExpect(jsonPath("$.runs[0].repository").value("facebook/react"))
                .andExpect(jsonPath("$.runs[0].status").value("SUCCEEDED"));
    }

    @Test
    void syncWhileRunningReturns409() throws Exception {
        when(sync.syncAll()).thenThrow(new SyncInProgressException());

        mockMvc.perform(post("/api/sync")).andExpect(status().isConflict());
    }

    @Test
    void recentRunsUsesTheLimit() throws Exception {
        when(sync.recentRuns(5)).thenReturn(List.of());

        mockMvc.perform(get("/api/sync/runs?limit=5")).andExpect(status().isOk());

        verify(sync).recentRuns(5);
    }

    @Test
    void recentRunsDefaultsTo50() throws Exception {
        when(sync.recentRuns(50)).thenReturn(List.of());

        mockMvc.perform(get("/api/sync/runs")).andExpect(status().isOk());

        verify(sync).recentRuns(50);
    }

    @Test
    void outOfRangeLimitReturns400WithoutTouchingTheDatabase() throws Exception {
        mockMvc.perform(get("/api/sync/runs?limit=100000")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/sync/runs?limit=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("limit must be between 1 and 200"));

        verifyNoInteractions(sync);
    }

    @Test
    void daysBelowOneIsRejectedBeforeAnyServiceRuns() throws Exception {
        mockMvc.perform(get("/api/repositories/facebook/react/history?days=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("days must be at least 1"));
        mockMvc.perform(get("/api/repositories/facebook/react/reviews?days=-5"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(history, reviews);
    }

    @Test
    void databaseFailureReturns503WithoutLeakingDetails() throws Exception {
        when(sync.recentRuns(50)).thenThrow(
                new DataAccessResourceFailureException("Connection to localhost:5432 refused: secret detail"));

        mockMvc.perform(get("/api/sync/runs"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(not(containsString("5432"))));
    }

    // ---------------------------------------------------------------- history

    @Test
    void historyReturnsSnapshots() throws Exception {
        RepositorySnapshot point = new RepositorySnapshot(NOW, 235000, 300, 212, 3104L,
                214, 31, 18, 140, 402L, 96L, true);
        when(history.history("facebook", "react", 30))
                .thenReturn(new HistoryResponse("facebook/react", 30, 1, List.of(point)));

        mockMvc.perform(get("/api/repositories/facebook/react/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(30))
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.snapshots[0].capturedAt").value("2026-11-04T12:00:00Z"))
                .andExpect(jsonPath("$.snapshots[0].pullRequestsWaitingForReview").value(18));
    }

    @Test
    void historyDaysParameterIsPassedThrough() throws Exception {
        when(history.history("facebook", "react", 7))
                .thenReturn(new HistoryResponse("facebook/react", 7, 0, List.of()));

        mockMvc.perform(get("/api/repositories/facebook/react/history?days=7")).andExpect(status().isOk());

        verify(history).history("facebook", "react", 7);
    }

    @Test
    void historyOfUntrackedRepoReturns404() throws Exception {
        when(history.history("nobody", "nothing", 30)).thenThrow(new RepositoryNotTrackedException("nobody", "nothing"));

        mockMvc.perform(get("/api/repositories/nobody/nothing/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(containsString("not tracked")));
    }

    @Test
    void historyWithBadDaysReturns400() throws Exception {
        when(history.history("facebook", "react", 999)).thenThrow(new InvalidParameterException("days must be between 1 and 90"));

        mockMvc.perform(get("/api/repositories/facebook/react/history?days=999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("days must be between 1 and 90"));
    }
}
