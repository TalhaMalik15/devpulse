package com.devpulse.controller;

import com.devpulse.insights.InsightsService;
import com.devpulse.insights.IssueView;
import com.devpulse.insights.OpenItems;
import com.devpulse.insights.PullRequestView;
import com.devpulse.insights.RepositorySummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Analytics endpoints for one repository's open issues and pull requests.
 *
 *   GET /api/repositories/{owner}/{name}/issues[?stale=true]
 *   GET /api/repositories/{owner}/{name}/pulls[?waitingForReview=true][&stale=true]
 *   GET /api/repositories/{owner}/{name}/summary
 *
 * Errors (bad name, unknown repo, rate limit, ...) are handled by ApiExceptionHandler,
 * exactly like the repository endpoints.
 */
@RestController
@RequestMapping("/api/repositories/{owner}/{name}")
public class InsightsController {

    private final InsightsService insights;

    public InsightsController(InsightsService insights) {
        this.insights = insights;
    }

    @GetMapping("/issues")
    public OpenItems<IssueView> issues(@PathVariable String owner,
                                       @PathVariable String name,
                                       @RequestParam(defaultValue = "false") boolean stale) {
        return insights.openIssues(owner, name, stale);
    }

    @GetMapping("/pulls")
    public OpenItems<PullRequestView> pulls(@PathVariable String owner,
                                            @PathVariable String name,
                                            @RequestParam(defaultValue = "false") boolean waitingForReview,
                                            @RequestParam(defaultValue = "false") boolean stale) {
        return insights.openPullRequests(owner, name, waitingForReview, stale);
    }

    @GetMapping("/summary")
    public RepositorySummary summary(@PathVariable String owner, @PathVariable String name) {
        return insights.summary(owner, name);
    }
}
