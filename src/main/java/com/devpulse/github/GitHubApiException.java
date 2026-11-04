package com.devpulse.github;

/**
 * Something went wrong talking to GitHub. The more specific failures below extend this,
 * so code can catch all GitHub problems at once or handle each kind separately.
 *
 * It extends RuntimeException ("unchecked"), so callers aren't forced to write try/catch;
 * ApiExceptionHandler turns it into an HTTP error response in one place.
 */
public class GitHubApiException extends RuntimeException {

    public GitHubApiException(String message) {
        super(message);
    }

    public GitHubApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
