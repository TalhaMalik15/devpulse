package com.devpulse.service;

import com.devpulse.model.GitRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Business logic for tracked repositories.
 *
 * Controllers handle HTTP; services hold the logic. Keeping them separate means
 * that when we swap this in-memory map for real GitHub data (weeks 3-4) and a
 * database (weeks 5-6), the controller doesn't need to change.
 */
@Service
public class RepositoryService {

    // Keyed by lowercase "owner/name" so lookups are case-insensitive, like GitHub.
    // ConcurrentHashMap because a web server handles several requests at once.
    private final Map<String, GitRepository> repositories = new ConcurrentHashMap<>();

    public RepositoryService() {
        // Sample data until we fetch from GitHub.
        add(new GitRepository("spring-projects", "spring-boot",
                "https://github.com/spring-projects/spring-boot", 76000,
                Instant.parse("2026-10-15T18:30:00Z")));
        add(new GitRepository("facebook", "react",
                "https://github.com/facebook/react", 235000,
                Instant.parse("2026-10-16T09:12:00Z")));
        add(new GitRepository("junit-team", "junit5",
                "https://github.com/junit-team/junit5", 6500,
                Instant.parse("2026-10-10T14:00:00Z")));
    }

    /** All tracked repositories, most stars first. */
    public List<GitRepository> findAll() {
        return repositories.values().stream()
                .sorted(Comparator.comparingInt(GitRepository::stars).reversed())
                .toList();
    }

    /** One repository, or empty if we aren't tracking it. */
    public Optional<GitRepository> findByFullName(String owner, String name) {
        return Optional.ofNullable(repositories.get(key(owner, name)));
    }

    private void add(GitRepository repo) {
        repositories.put(key(repo.owner(), repo.name()), repo);
    }

    private static String key(String owner, String name) {
        return (owner + "/" + name).toLowerCase();
    }
}
