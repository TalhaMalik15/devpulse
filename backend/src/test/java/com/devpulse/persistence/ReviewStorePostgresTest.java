package com.devpulse.persistence;

import com.devpulse.testsupport.PostgresContainer;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Every test in {@link ReviewStoreTest}, run again against real PostgreSQL. */
@Tag("integration")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ReviewStorePostgresTest extends ReviewStoreTest {

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        PostgresContainer.registerDataSource(registry);
    }
}
