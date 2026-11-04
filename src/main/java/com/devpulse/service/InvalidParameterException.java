package com.devpulse.service;

/** A request parameter is out of its allowed range (HTTP 400). */
public class InvalidParameterException extends RuntimeException {

    public InvalidParameterException(String message) {
        super(message);
    }
}
