package com.devpulse.service;

import java.util.regex.Pattern;

/**
 * GitHub's naming rules, enforced before any owner/repository name reaches a URL.
 * Shared by every service that accepts names from a request.
 */
public final class RepositoryNames {

    // Owner: 1-39 letters, digits or hyphens, not starting with a hyphen.
    private static final Pattern OWNER_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}");
    // Repository: 1-100 letters, digits, '.', '-' or '_'  ("." and ".." are checked separately).
    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,100}");

    private RepositoryNames() {
    }

    /**
     * @throws InvalidRepositoryNameException if the pair can't be a GitHub repository
     */
    public static void validate(String owner, String name) {
        if (owner == null || !OWNER_PATTERN.matcher(owner).matches()) {
            throw new InvalidRepositoryNameException(
                    "Invalid owner: use 1-39 letters, digits or hyphens, not starting with a hyphen");
        }
        if (name == null || !NAME_PATTERN.matcher(name).matches() || name.equals(".") || name.equals("..")) {
            throw new InvalidRepositoryNameException(
                    "Invalid repository name: use 1-100 letters, digits, '.', '-' or '_'");
        }
    }

    /** True if the pair follows GitHub's naming rules (the non-throwing form of {@link #validate}). */
    public static boolean isValid(String owner, String name) {
        try {
            validate(owner, name);
            return true;
        } catch (InvalidRepositoryNameException e) {
            return false;
        }
    }

    /** GitHub names are case-insensitive, so this is the normalized form used as a map key. */
    public static String key(String owner, String name) {
        return (owner + "/" + name).toLowerCase();
    }
}
