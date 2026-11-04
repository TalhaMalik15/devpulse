package com.devpulse.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A small, thread-safe, size-bounded cache whose entries expire after a fixed time (TTL).
 *
 * Extracted from RepositoryService once three features needed the same caching behavior.
 * Writing it once (and testing it once) beats copying the logic three times.
 *
 * Behavior of {@link #get}:
 *  1. A fresh entry exists: return it without calling the loader.
 *  2. Otherwise call the loader, cache the result, and return it.
 *  3. If the loader throws:
 *     - {@code evictOn} matches the error: forget the old entry and rethrow (e.g. "not found").
 *     - {@code serveStaleOn} matches and an old entry exists: return the old entry (e.g. "GitHub down").
 *     - otherwise: rethrow.
 *
 * When the cache is full, expired entries are dropped first, then the oldest entry.
 *
 * @param <V> the type of value cached
 */
public final class TtlCache<V> {

    private static final Logger log = LoggerFactory.getLogger(TtlCache.class);

    private record Entry<V>(V value, Instant fetchedAt) {
    }

    private final Map<String, Entry<V>> entries = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration ttl;
    private final int maxEntries;
    private final Predicate<RuntimeException> serveStaleOn;
    private final Predicate<RuntimeException> evictOn;

    public TtlCache(Clock clock,
                    Duration ttl,
                    int maxEntries,
                    Predicate<RuntimeException> serveStaleOn,
                    Predicate<RuntimeException> evictOn) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be at least 1");
        }
        this.clock = Objects.requireNonNull(clock);
        this.ttl = Objects.requireNonNull(ttl);
        this.maxEntries = maxEntries;
        this.serveStaleOn = Objects.requireNonNull(serveStaleOn);
        this.evictOn = Objects.requireNonNull(evictOn);
    }

    /** Return the cached value for {@code key}, loading it with {@code loader} if missing or expired. */
    public V get(String key, Supplier<V> loader) {
        Instant now = clock.instant();
        Entry<V> cached = entries.get(key);
        if (cached != null && isFresh(cached, now)) {
            return cached.value();
        }

        try {
            V fresh = Objects.requireNonNull(loader.get(), "loader returned null");
            put(key, new Entry<>(fresh, now));
            return fresh;
        } catch (RuntimeException e) {
            if (evictOn.test(e)) {
                entries.remove(key);
                throw e;
            }
            if (cached != null && serveStaleOn.test(e)) {
                log.warn("Serving stale {} (fetched {}) because refresh failed: {}", key, cached.fetchedAt(), e.getMessage());
                return cached.value();
            }
            throw e;
        }
    }

    /** Number of entries currently held (fresh or expired). */
    public int size() {
        return entries.size();
    }

    private boolean isFresh(Entry<V> entry, Instant now) {
        return now.isBefore(entry.fetchedAt().plus(ttl));
    }

    private void put(String key, Entry<V> entry) {
        if (!entries.containsKey(key) && entries.size() >= maxEntries) {
            Instant now = entry.fetchedAt();
            entries.entrySet().removeIf(e -> !isFresh(e.getValue(), now));

            if (entries.size() >= maxEntries) {
                entries.entrySet().stream()
                        .min(Comparator.comparing((Map.Entry<String, Entry<V>> e) -> e.getValue().fetchedAt()))
                        .ifPresent(oldest -> entries.remove(oldest.getKey()));
            }
        }
        entries.put(key, entry);
    }
}
