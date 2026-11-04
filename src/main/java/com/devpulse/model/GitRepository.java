package com.devpulse.model;

import java.time.Instant;

/**
 * A GitHub repository that DevPulse is tracking.
 *
 * This is a Java "record": an immutable data class. The compiler generates the
 * constructor, getters (name(), url(), ...), equals, hashCode, and toString.
 * Spring converts records to JSON automatically.
 *
 * Named GitRepository (not Repository) to avoid clashing with Spring's
 * @Repository annotation, which you'll meet in the database phase.
 *
 * @param owner         GitHub user or organization, e.g. "spring-projects"
 * @param name          repository name, e.g. "spring-boot"
 * @param url           link to the repository on GitHub
 * @param stars         number of stars
 * @param lastUpdatedAt when the repository last changed
 */
public record GitRepository(
        String owner,
        String name,
        String url,
        int stars,
        Instant lastUpdatedAt) {

    /** The "owner/name" form GitHub uses everywhere, e.g. "spring-projects/spring-boot". */
    public String fullName() {
        return owner + "/" + name;
    }
}
