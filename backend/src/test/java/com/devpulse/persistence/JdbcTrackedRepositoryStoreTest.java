package com.devpulse.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real SQL against a real (in-memory H2) database.
 *
 * @JdbcTest starts only the database layer: it creates a fresh in-memory database, runs the
 * Flyway migrations on it, and wraps each test in a transaction that's rolled back afterwards,
 * so tests can't affect each other.
 */
@JdbcTest
@Import(JdbcTrackedRepositoryStore.class)
class JdbcTrackedRepositoryStoreTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    @Autowired
    private JdbcTrackedRepositoryStore store;

    private int seeded;

    @BeforeEach
    void setUp() {
        seeded = store.count();
    }

    @Test
    void migrationSeedsTheDefaultRepositories() {
        assertThat(store.findAll()).extracting(TrackedRepository::fullName)
                .containsExactly("facebook/react", "spring-projects/spring-boot", "microsoft/vscode");
    }

    @Test
    void addedRepositoryCanBeFoundIgnoringCase() {
        assertThat(store.add("junit-team", "junit-framework", NOW)).isTrue();

        TrackedRepository found = store.find("JUnit-Team", "JUnit-Framework").orElseThrow();
        assertThat(found.owner()).isEqualTo("junit-team");
        assertThat(found.name()).isEqualTo("junit-framework");
        assertThat(found.trackedAt()).isEqualTo(NOW);
        assertThat(store.count()).isEqualTo(seeded + 1);
    }

    @Test
    void duplicateIsRejectedByTheDatabaseEvenWithDifferentCase() {
        assertThat(store.add("Facebook", "React", NOW)).isFalse();
        assertThat(store.count()).isEqualTo(seeded);
    }

    @Test
    void removeDeletesOnlyThatRepository() {
        assertThat(store.remove("FACEBOOK", "react")).isTrue();
        assertThat(store.find("facebook", "react")).isEmpty();
        assertThat(store.count()).isEqualTo(seeded - 1);
    }

    @Test
    void removingAnUntrackedRepositoryIsANoOp() {
        assertThat(store.remove("nobody", "nothing")).isFalse();
        assertThat(store.count()).isEqualTo(seeded);
    }

    @Test
    void findReturnsEmptyForUnknownRepository() {
        assertThat(store.find("nobody", "nothing")).isEmpty();
    }

    @Test
    void renameKeepsTheSameIdAndChangesTheLookupKey() {
        long id = store.find("facebook", "react").orElseThrow().id();

        assertThat(store.rename(id, "react", "react")).isTrue();

        assertThat(store.find("facebook", "react")).isEmpty();
        TrackedRepository renamed = store.find("REACT", "react").orElseThrow();
        assertThat(renamed.id()).isEqualTo(id);                 // history stays attached to this id
        assertThat(renamed.fullName()).isEqualTo("react/react");
        assertThat(store.count()).isEqualTo(seeded);
    }

    @Test
    void renameOnlyChangingLetterCaseIsAllowed() {
        long id = store.find("facebook", "react").orElseThrow().id();

        assertThat(store.rename(id, "Facebook", "React")).isTrue();
        assertThat(store.find("facebook", "react").orElseThrow().fullName()).isEqualTo("Facebook/React");
    }

    @Test
    void renameToANameTrackedSeparatelyIsRefused() {
        long reactId = store.find("facebook", "react").orElseThrow().id();

        assertThat(store.rename(reactId, "microsoft", "vscode")).isFalse();
        assertThat(store.find("facebook", "react")).isPresent();   // unchanged
    }
}
