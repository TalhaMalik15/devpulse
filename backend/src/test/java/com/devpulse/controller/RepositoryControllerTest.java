package com.devpulse.controller;

import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.model.GitRepository;
import com.devpulse.service.InvalidRepositoryNameException;
import com.devpulse.service.RepositoryService;
import com.devpulse.service.TrackingLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the HTTP layer: URL in -> status code and JSON out.
 *
 * @WebMvcTest starts only the web layer (this controller + ApiExceptionHandler), not the
 * whole app. The service is replaced by a mock, so these tests check routing, JSON and
 * error mapping without ever calling GitHub.
 */
@WebMvcTest(RepositoryController.class)
class RepositoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RepositoryService service;

    private static final GitRepository REACT = new GitRepository(
            "facebook", "react", "https://github.com/facebook/react",
            235000, 812, Instant.parse("2026-10-16T09:12:00Z"));

    // ---------------------------------------------------------------- happy paths

    @Test
    void listReturnsJsonArray() throws Exception {
        when(service.findAll()).thenReturn(List.of(REACT));

        mockMvc.perform(get("/api/repositories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("react"))
                .andExpect(jsonPath("$[0].openIssuesCount").value(812))
                .andExpect(jsonPath("$[0].lastUpdatedAt").value("2026-10-16T09:12:00Z"));
    }

    @Test
    void getOneReturnsRepo() throws Exception {
        when(service.findByFullName("facebook", "react")).thenReturn(REACT);

        mockMvc.perform(get("/api/repositories/facebook/react"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stars").value(235000));
    }

    @Test
    void repoNameWithDotIsPassedThroughIntact() throws Exception {
        GitRepository socketIo = new GitRepository("socketio", "socket.io", "u", 1, 0, null);
        when(service.findByFullName("socketio", "socket.io")).thenReturn(socketIo);

        mockMvc.perform(get("/api/repositories/socketio/socket.io"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("socket.io"));
    }

    @Test
    void trackReturns201() throws Exception {
        when(service.track("facebook", "react")).thenReturn(REACT);

        mockMvc.perform(post("/api/repositories/facebook/react"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("react"));
    }

    @Test
    void untrackReturns204() throws Exception {
        mockMvc.perform(delete("/api/repositories/facebook/react"))
                .andExpect(status().isNoContent());

        verify(service).untrack("facebook", "react");
    }

    // ---------------------------------------------------------------- errors

    @Test
    void invalidNameReturns400() throws Exception {
        when(service.findByFullName("-bad", "react"))
                .thenThrow(new InvalidRepositoryNameException("Invalid owner"));

        mockMvc.perform(get("/api/repositories/-bad/react"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Invalid owner"));
    }

    @Test
    void unknownRepoReturns404WithProblemDetails() throws Exception {
        when(service.findByFullName("nobody", "nothing"))
                .thenThrow(new RepositoryNotFoundException("nobody", "nothing"));

        mockMvc.perform(get("/api/repositories/nobody/nothing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value(containsString("nobody/nothing")));
    }

    @Test
    void trackingLimitReturns409() throws Exception {
        when(service.track("a", "b")).thenThrow(new TrackingLimitExceededException(25));

        mockMvc.perform(post("/api/repositories/a/b"))
                .andExpect(status().isConflict());
    }

    @Test
    void rateLimitReturns503WithResetTime() throws Exception {
        when(service.findAll()).thenThrow(new GitHubRateLimitException(Instant.parse("2026-11-04T13:00:00Z")));

        mockMvc.perform(get("/api/repositories"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.resetAt").value("2026-11-04T13:00:00Z"));
    }

    @Test
    void upstreamFailureReturns502WithoutLeakingInternals() throws Exception {
        when(service.findAll()).thenThrow(new GitHubApiException("connect to 10.0.0.5:443 failed: internal detail"));

        mockMvc.perform(get("/api/repositories"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value(not(containsString("internal detail"))));
    }
}
