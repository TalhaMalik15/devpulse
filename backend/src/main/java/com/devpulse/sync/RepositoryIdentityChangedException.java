package com.devpulse.sync;

/**
 * The tracked name now belongs to a different GitHub repository: its GitHub id changed, which
 * happens when a repository is deleted and another one is created under the same name. The new one
 * is not synced into the old one's history.
 */
public class RepositoryIdentityChangedException extends RuntimeException {

    public RepositoryIdentityChangedException(String fullName, long storedId, long currentId) {
        super(fullName + " now refers to a different GitHub repository (id " + storedId + " became " + currentId + ")");
    }
}
