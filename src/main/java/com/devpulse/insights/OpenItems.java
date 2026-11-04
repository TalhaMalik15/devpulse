package com.devpulse.insights;

import java.util.List;

/**
 * A list response with its metadata, e.g. {"count": 2, "truncated": false, "items": [...]}.
 *
 * Wrapping the array in an object (rather than returning a bare JSON array) lets us add
 * fields like "truncated" now, and more later, without breaking clients.
 *
 * @param truncated true if GitHub had more items than our page limit allowed us to fetch
 */
public record OpenItems<T>(int count, boolean truncated, List<T> items) {

    public static <T> OpenItems<T> of(List<T> items, boolean truncated) {
        return new OpenItems<>(items.size(), truncated, List.copyOf(items));
    }
}
