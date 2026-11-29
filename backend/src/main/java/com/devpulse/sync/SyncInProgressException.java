package com.devpulse.sync;

/** A sync was requested while another is still running (HTTP 409). */
public class SyncInProgressException extends RuntimeException {

    public SyncInProgressException() {
        super("A sync is already running; try again when it finishes");
    }
}
