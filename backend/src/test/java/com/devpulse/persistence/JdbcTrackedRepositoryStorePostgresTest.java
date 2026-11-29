package com.devpulse.persistence;

import com.devpulse.testsupport.PostgresContainer;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Every test in {@link JdbcTrackedRepositoryStoreTest}, run again against real PostgreSQL instead of H2.
 *
 * H2 is fast and needs no Docker, but it isn't PostgreSQL: percentiles, time zones, constraint
 * errors and transaction behaviour can differ. Running the identical tests on both proves the
 * SQL behaves the same where it matters. Runs with {@code ./gradlew integrationTest}; needs Docker.
 */
@Tag("integration")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class JdbcTrackedRepositoryStorePostgresTest extends JdbcTrackedRepositoryStoreTest {

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        PostgresContainer.registerDataSource(registry);
    }
}
