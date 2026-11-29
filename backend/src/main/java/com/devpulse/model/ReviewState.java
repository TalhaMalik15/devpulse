package com.devpulse.model;

import java.util.Locale;
import java.util.Optional;

/** The submitted states of a GitHub pull-request review. (PENDING drafts are never stored.) */
public enum ReviewState {
    APPROVED,
    CHANGES_REQUESTED,
    COMMENTED,
    DISMISSED;

    /** GitHub's state string, or empty for PENDING and anything this version doesn't know. */
    public static Optional<ReviewState> fromGitHub(String state) {
        if (state == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(state.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
