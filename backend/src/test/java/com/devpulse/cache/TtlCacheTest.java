package com.devpulse.cache;

import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TtlCacheTest {

    private static final Duration TTL = Duration.ofSeconds(300);

    /** Stand-ins for "GitHub is temporarily down" and "it doesn't exist". */
    private static final class TemporaryFailure extends RuntimeException { }
    private static final class GoneForGood extends RuntimeException { }
    private static final class SomethingElse extends RuntimeException { }

    private MutableClock clock;
    private TtlCache<String> cache;
    private AtomicInteger loads;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-11-04T12:00:00Z"));
        cache = newCache(10);
        loads = new AtomicInteger();
    }

    private TtlCache<String> newCache(int maxEntries) {
        return new TtlCache<>(clock, TTL, maxEntries,
                e -> e instanceof TemporaryFailure,
                e -> e instanceof GoneForGood);
    }

    /** A loader that counts its calls and returns "value-N". */
    private String load() {
        return "value-" + loads.incrementAndGet();
    }

    @Test
    void returnsCachedValueWithinTtl() {
        assertThat(cache.get("k", this::load)).isEqualTo("value-1");
        assertThat(cache.get("k", this::load)).isEqualTo("value-1");
        assertThat(loads.get()).isEqualTo(1);
    }

    @Test
    void reloadsAfterTtl() {
        cache.get("k", this::load);
        clock.advance(TTL);                        // exactly at expiry counts as expired
        assertThat(cache.get("k", this::load)).isEqualTo("value-2");
    }

    @Test
    void servesStaleValueOnTemporaryFailure() {
        cache.get("k", this::load);
        clock.advance(TTL.plusSeconds(1));

        assertThat(cache.get("k", () -> { throw new TemporaryFailure(); })).isEqualTo("value-1");
    }

    @Test
    void temporaryFailureWithNothingCachedIsRethrown() {
        assertThrows(TemporaryFailure.class, () -> cache.get("k", () -> { throw new TemporaryFailure(); }));
    }

    @Test
    void otherFailuresAreRethrownEvenWithStaleValue() {
        cache.get("k", this::load);
        clock.advance(TTL.plusSeconds(1));

        assertThrows(SomethingElse.class, () -> cache.get("k", () -> { throw new SomethingElse(); }));
    }

    @Test
    void evictingFailureForgetsTheOldValue() {
        cache.get("k", this::load);
        clock.advance(TTL.plusSeconds(1));

        assertThrows(GoneForGood.class, () -> cache.get("k", () -> { throw new GoneForGood(); }));
        assertThat(cache.size()).isZero();
        // With the old value gone, a later temporary failure has nothing stale to fall back on.
        assertThrows(TemporaryFailure.class, () -> cache.get("k", () -> { throw new TemporaryFailure(); }));
    }

    @Test
    void neverExceedsMaxEntriesAndEvictsOldestFirst() {
        TtlCache<String> small = newCache(2);
        small.get("a", this::load);
        clock.advance(Duration.ofSeconds(1));
        small.get("b", this::load);
        clock.advance(Duration.ofSeconds(1));
        small.get("c", this::load);                // full: "a" (oldest) is evicted

        assertThat(small.size()).isEqualTo(2);
        int before = loads.get();
        small.get("b", this::load);                // still cached
        assertThat(loads.get()).isEqualTo(before);
        small.get("a", this::load);                // evicted, so reloaded
        assertThat(loads.get()).isEqualTo(before + 1);
    }

    @Test
    void expiredEntriesAreEvictedBeforeFreshOnes() {
        TtlCache<String> small = newCache(2);
        small.get("a", this::load);
        clock.advance(TTL.plusSeconds(1));         // "a" is now expired
        small.get("b", this::load);
        small.get("c", this::load);                // full: expired "a" goes, fresh "b" stays

        int before = loads.get();
        small.get("b", this::load);
        assertThat(loads.get()).isEqualTo(before);
    }

    @Test
    void nullFromLoaderIsRejected() {
        assertThrows(NullPointerException.class, () -> cache.get("k", () -> null));
    }

    @Test
    void maxEntriesMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> newCache(0));
    }
}
