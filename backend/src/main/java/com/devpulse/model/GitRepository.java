package com.devpulse.model;

import java.time.Instant;

/**
 * A GitHub repository that DevPulse is tracking.
 *
 * This is a Java "record": an immutable data class. The compiler generates the
 * constructor, getters (name(), url(), ...), equals, hashCode, and toString.
 * Spring converts records to JSON automatically.
 *
 * This is OUR model. GitHub's JSON looks different (see GitHubRepoResponse);
 * we translate it into this shape so the rest of the app never depends on
 * GitHub's field names.
 *
 * @param owner           GitHub user or organization, e.g. "spring-projects"
 * @param name            repository name, e.g. "spring-boot"
 * @param url             link to the repository on GitHub
 * @param stars           number of stars
 * @param openIssuesCount open issues + open pull requests (GitHub counts both)
 * @param lastUpdatedAt   when code was last pushed; null if unknown
 * @param githubId        GitHub's permanent numeric id; it survives renames and transfers. Null if unknown
 * @param defaultBranch   e.g. "main"; null if unknown
 * @param visibility      "public" (DevPulse only reads public repositories); null if unknown
 */
public record GitRepository(
        String owner,
        String name,
        String url,
        int stars,
        int openIssuesCount,
        Instant lastUpdatedAt,
        Long githubId,
        String defaultBranch,
        String visibility) {

    /** For places that only know the basic details (e.g. the fallback built from a stored snapshot). */
    public GitRepository(String owner, String name, String url, int stars, int openIssuesCount, Instant lastUpdatedAt) {
        this(owner, name, url, stars, openIssuesCount, lastUpdatedAt, null, null, null);
    }

    /** The "owner/name" form GitHub uses everywhere, e.g. "spring-projects/spring-boot". */
    public String fullName() {
        return owner + "/" + name;
    }
}
