package com.devpulse.service;

/** History only exists for tracked repositories (HTTP 404). */
public class RepositoryNotTrackedException extends RuntimeException {

    public RepositoryNotTrackedException(String owner, String name) {
        super("Repository is not tracked, so it has no history: " + owner + "/" + name
                + ". Track it with POST /api/repositories/" + owner + "/" + name);
    }
}
