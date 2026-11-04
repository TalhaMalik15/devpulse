package com.devpulse.github;

import java.util.List;

/**
 * Items collected from one or more pages of a GitHub list endpoint.
 *
 * @param items     everything fetched, in GitHub's order
 * @param truncated true if we stopped at our page limit while GitHub still had more pages;
 *                  counts built from {@code items} are then lower bounds, not exact totals
 */
public record PagedResult<T>(List<T> items, boolean truncated) {

    public PagedResult {
        items = (items == null) ? List.of() : List.copyOf(items);   // immutable, never null
    }
}
