package com.devpulse.github;

import com.devpulse.model.GitRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/**
 * DTO (data transfer object): mirrors the JSON GitHub sends back from
 * GET https://api.github.com/repos/{owner}/{name}
 *
 * GitHub returns ~80 fields; we declare only the ones we need and ignore the rest.
 * @JsonProperty maps GitHub's snake_case names ("stargazers_count") onto
 * Java-style names (stargazersCount).
 *
 * Missing fields become null (objects) or 0 (ints), so toModel() must cope with that.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubRepoResponse(
        Long id,
        String name,
        Owner owner,
        @JsonProperty("html_url") String htmlUrl,
        @JsonProperty("stargazers_count") int stargazersCount,
        @JsonProperty("open_issues_count") int openIssuesCount,
        @JsonProperty("pushed_at") Instant pushedAt,
        @JsonProperty("default_branch") String defaultBranch,
        String visibility) {

    /** GitHub nests the owner: "owner": { "login": "facebook", ... } */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Owner(String login) {
    }

    /** Translate GitHub's shape into our own model. */
    public GitRepository toModel() {
        String ownerLogin = (owner != null) ? owner.login() : null;
        return new GitRepository(ownerLogin, name, htmlUrl, stargazersCount, openIssuesCount, pushedAt,
                id, defaultBranch, visibility);
    }
}
