package com.devpulse;

import com.devpulse.persistence.TrackedRepositoryStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the WHOLE application (every bean, every property, the database migrations) and checks
 * that it wires together. Catches mistakes like a misspelled property or a missing bean that the
 * focused tests can't see.
 *
 *  - @AutoConfigureTestDatabase swaps PostgreSQL for an in-memory database, so this runs anywhere.
 *  - devpulse.sync.enabled=false keeps the scheduled sync off, so nothing here calls GitHub.
 */
@SpringBootTest(properties = "devpulse.sync.enabled=false")
@AutoConfigureTestDatabase
class DevPulseApplicationTests {

    @Autowired
    private TrackedRepositoryStore trackedStore;

    @Test
    void applicationStartsAndMigrationsRun() {
        assertThat(trackedStore.count()).isEqualTo(3);   // seeded by V2__seed_default_repositories.sql
    }
}
