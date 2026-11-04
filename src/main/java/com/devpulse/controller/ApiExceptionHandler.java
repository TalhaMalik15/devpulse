package com.devpulse.controller;

import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.service.InvalidRepositoryNameException;
import com.devpulse.service.TrackingLimitExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns exceptions thrown anywhere in a request into clean HTTP error responses.
 *
 * Every error gets the right status code and a JSON body in the standard
 * "problem details" format (RFC 9457), for example:
 *   {"type":"about:blank","title":"Not Found","status":404,"detail":"Repository not found...","instance":"/api/..."}
 *
 * Security rule: messages about the CLIENT's request (bad name, not found) are safe to show.
 * Messages about OUR internals (upstream errors, network details) are logged on the server
 * and replaced with a generic message, so we never leak implementation details.
 *
 * When several handlers match, Spring picks the most specific exception type, so
 * RepositoryNotFoundException goes to handleNotFound, not to handleGitHubError.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** The name can't be a GitHub repository -> 400 Bad Request. */
    @ExceptionHandler(InvalidRepositoryNameException.class)
    public ResponseEntity<ProblemDetail> handleInvalidName(InvalidRepositoryNameException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** The repo doesn't exist -> 404 Not Found. */
    @ExceptionHandler(RepositoryNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(RepositoryNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /** Too many tracked repos -> 409 Conflict (the request clashes with the current state). */
    @ExceptionHandler(TrackingLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleTrackingLimit(TrackingLimitExceededException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    /** Our GitHub quota is used up -> 503 Service Unavailable (temporary; try again later). */
    @ExceptionHandler(GitHubRateLimitException.class)
    public ResponseEntity<ProblemDetail> handleRateLimit(GitHubRateLimitException e) {
        log.warn(e.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "GitHub's rate limit has been reached. Please try again later.");
        if (e.getResetAt() != null) {
            problem.setProperty("resetAt", e.getResetAt().toString());
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }

    /** GitHub failed some other way -> 502 Bad Gateway. Details go to the log, not to the client. */
    @ExceptionHandler(GitHubApiException.class)
    public ResponseEntity<ProblemDetail> handleGitHubError(GitHubApiException e) {
        log.error("GitHub request failed", e);
        return respond(HttpStatus.BAD_GATEWAY, "Could not get data from GitHub. Please try again later.");
    }

    private static ResponseEntity<ProblemDetail> respond(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
