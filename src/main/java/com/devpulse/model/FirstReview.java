package com.devpulse.model;

import java.time.Instant;

/** The earliest submitted review on a pull request by a human other than its author. */
public record FirstReview(String reviewer, Instant submittedAt) {
}
