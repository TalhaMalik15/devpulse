package com.devpulse.testsupport;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * One real PostgreSQL server in Docker, shared by every integration test in the run.
 *
 * Started once, on first use, and reused: starting a container takes a few seconds, so one per
 * test class would make the suite slow. Testcontainers' "Ryuk" helper container removes it when
 * the test JVM exits, even if the run crashes, so nothing is left behind. Each test still gets
 * clean data, because @JdbcTest rolls back every test's transaction, and the tests that must
 * commit clean up after themselves.
 *
 * The image is the same PostgreSQL version as production (docker-compose.yml), so these tests
 * check exactly the SQL dialect, constraints and planner DevPulse really runs on.
 */
public final class PostgresContainer {

    /** Keep in step with docker-compose.yml. */
    public static final String IMAGE = "postgres:17.12-alpine";

    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse(IMAGE))
                    .withDatabaseName("devpulse")
                    .withUsername("devpulse")
                    .withPassword("devpulse-test-only");

    private PostgresContainer() {
    }

    /** Points Spring's DataSource at the container. Use from a @DynamicPropertySource method. */
    public static void registerDataSource(DynamicPropertyRegistry registry) {
        start();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /** Connection details, for tests that talk to the database without Spring (e.g. migration tests). */
    public static String jdbcUrl() {
        start();
        return POSTGRES.getJdbcUrl();
    }

    public static String username() {
        return POSTGRES.getUsername();
    }

    public static String password() {
        return POSTGRES.getPassword();
    }

    private static synchronized void start() {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
    }
}
