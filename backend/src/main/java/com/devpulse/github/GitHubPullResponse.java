package com.devpulse.github;

import com.devpulse.model.PullRequest;
import com.devpulse.model.PullRequestActivity;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** DTO for one element of GET /repos/{owner}/{name}/pulls. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubPullResponse(
        Long id,
        int number,
        String title,
        User user,
        @JsonProperty("html_url") String htmlUrl,
        @JsonProperty("created_at") Instant createdAt,
        @JsonProperty("updated_at") Instant updatedAt,
        boolean draft,
        @JsonProperty("requested_reviewers") List<User> requestedReviewers,
        @JsonProperty("requested_teams") List<Team> requestedTeams,
        @JsonProperty("closed_at") Instant closedAt,
        @JsonProperty("merged_at") Instant mergedAt) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record User(String login) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(String slug) {
    }

    public PullRequest toModel() {
        List<String> reviewers = (requestedReviewers == null) ? List.of() : requestedReviewers.stream()
                .filter(Objects::nonNull).map(User::login).filter(Objects::nonNull).toList();
        List<String> teams = (requestedTeams == null) ? List.of() : requestedTeams.stream()
                .filter(Objects::nonNull).map(Team::slug).filter(Objects::nonNull).toList();
        return new PullRequest(number, title, (user != null) ? user.login() : null, htmlUrl,
                createdAt, updatedAt, draft, reviewers, teams);
    }

    public PullRequestActivity toActivity() {
        return new PullRequestActivity(number, title, (user != null) ? user.login() : null,
                createdAt, closedAt, mergedAt, draft, id, htmlUrl, updatedAt);
    }
}
