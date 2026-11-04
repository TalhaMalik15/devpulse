package com.devpulse.service;

/**
 * The owner or repository name isn't something GitHub could ever accept.
 * We reject these ourselves (HTTP 400) instead of wasting a GitHub request on them.
 */
public class InvalidRepositoryNameException extends RuntimeException {

    public InvalidRepositoryNameException(String message) {
        super(message);
    }
}
