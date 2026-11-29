package com.devpulse.persistence;

import com.devpulse.testsupport.PostgresContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two requests tracking the same repository at the same moment must create exactly one row.
 *
 * This is the race the service-level check can't prevent: both requests see "not tracked yet"
 * and both insert. Here eight threads really do insert concurrently on real PostgreSQL, each in its
 * own committed statement (so the test is not wrapped in a rolled-back transaction, and cleans up
 * after itself).
 */
@Tag("integration")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaTrackedRepositoryStore.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ConcurrentTrackingPostgresTest {

    private static final int THREADS = 8;

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        PostgresContainer.registerDataSource(registry);
    }

    @Autowired
    private JpaTrackedRepositoryStore store;

    @AfterEach
    void cleanUp() {
        store.remove("race-owner", "race-repo");
    }

    @Test
    void concurrentTrackingOfTheSameRepositoryCreatesExactlyOneRow() throws Exception {
        CountDownLatch startTogether = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                Callable<Boolean> track = () -> {
                    startTogether.await();
                    return store.add("race-owner", "race-repo", Instant.parse("2026-11-29T00:00:00Z"));
                };
                results.add(pool.submit(track));
            }
            startTogether.countDown();

            int added = 0;
            for (Future<Boolean> result : results) {
                if (result.get(30, TimeUnit.SECONDS)) {
                    added++;
                }
            }

            assertThat(added).as("exactly one thread reports that it added the repository").isEqualTo(1);
            assertThat(store.find("race-owner", "race-repo")).isPresent();
        } finally {
            pool.shutdownNow();
        }
    }
}
