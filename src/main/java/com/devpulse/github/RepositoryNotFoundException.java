package com.devpulse.github;

/** GitHub has no repository with this owner/name (or it's private). */
public class RepositoryNotFoundException extends GitHubApiException {

    public RepositoryNotFoundException(String owner, String name) {
        super("Repository not found on GitHub: " + owner + "/" + name);
    }
}
