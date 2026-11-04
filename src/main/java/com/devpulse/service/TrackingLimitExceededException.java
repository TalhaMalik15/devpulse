package com.devpulse.service;

/**
 * Someone tried to track more repositories than the configured maximum.
 * The cap protects our memory and, more importantly, our GitHub rate limit:
 * every tracked repo costs a GitHub request each time its cache entry expires.
 */
public class TrackingLimitExceededException extends RuntimeException {

    public TrackingLimitExceededException(int limit) {
        super("Cannot track more than " + limit + " repositories; untrack one first");
    }
}
