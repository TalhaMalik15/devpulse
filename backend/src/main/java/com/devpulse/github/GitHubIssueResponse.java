package com.devpulse.github;

import com.devpulse.model.Issue;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * DTO for one element of GET /repos/{owner}/{name}/issues.
 *
 * Gotcha: GitHub's "issues" endpoint ALSO returns pull requests. Those items carry a
 * "pull_request" field, which is how we tell them apart.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubIssueResponse(
        int number,
        String title,
        User user,
        @JsonProperty("html_url") String htmlUrl,
        @JsonProperty("created_at") Instant createdAt,
        @JsonProperty("updated_at") Instant updatedAt,
        int comments,
        List<Label> labels,
        @JsonProperty("pull_request") Object pullRequest) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record User(String login) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Label(String name) {
    }

    /** True if this "issue" is really a pull request. */
    public boolean representsPullRequest() {
        return pullRequest != null;
    }

    public Issue toModel() {
        List<String> labelNames = (labels == null) ? List.of() : labels.stream()
                .filter(Objects::nonNull)
                .map(Label::name)
                .filter(Objects::nonNull)
                .toList();
        return new Issue(number, title, (user != null) ? user.login() : null, htmlUrl,
                createdAt, updatedAt, comments, labelNames);
    }
}
