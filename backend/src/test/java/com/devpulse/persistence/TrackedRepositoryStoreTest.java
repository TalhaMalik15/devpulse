package com.devpulse.persistence;

import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.entity.TrackedRepositoryEntity;
import com.devpulse.persistence.entity.TrackedRepositoryJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The tracked-repository store against a real (in-memory H2) database, through JPA.
 *
 * @DataJpaTest starts only the database layer: an in-memory database with the Flyway migrations
 * applied, Hibernate validating the entities against that schema, and each test wrapped in a
 * transaction that's rolled back afterwards, so tests can't affect each other. (The one exception
 * is add(), which deliberately commits in its own transaction; see its cleanup below.)
 */
@DataJpaTest
@Import(JpaTrackedRepositoryStore.class)
class TrackedRepositoryStoreTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    @Autowired
    private JpaTrackedRepositoryStore store;
    @Autowired
    private TrackedRepositoryJpaRepository repositories;
    @Autowired
    private TestEntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private int seeded;

    @BeforeEach
    void setUp() {
        seeded = store.count();
    }

    /** add() commits on its own (not in the test's rolled-back transaction), so undo it explicitly. */
    @AfterEach
    void removeCommittedRows() {
        TransactionTemplate separate = new TransactionTemplate(transactionManager);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        separate.executeWithoutResult(status -> store.remove("junit-team", "junit-framework"));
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

    @Test
    void detailsAreStoredAndTheGitHubIdIsNeverReplaced() {
        long id = store.find("facebook", "react").orElseThrow().id();

        store.updateDetails(id, 10270250L, "https://github.com/facebook/react", "main", "public");
        store.updateDetails(id, 999L, "https://github.com/facebook/react", "main", "public");

        TrackedRepositoryEntity entity = repositories.findById(id).orElseThrow();
        assertThat(entity.getGithubId()).isEqualTo(10270250L);
        assertThat(entity.getDefaultBranch()).isEqualTo("main");
        assertThat(entity.getVisibility()).isEqualTo("public");
    }

    @Test
    void aGitHubIdAlreadyUsedByAnotherRowIsNotDuplicated() {
        long react = store.find("facebook", "react").orElseThrow().id();
        long vscode = store.find("microsoft", "vscode").orElseThrow().id();
        store.updateDetails(react, 42L, "u", "main", "public");

        store.updateDetails(vscode, 42L, "u", "main", "public");
        entityManager.flush();                 // would fail here if the UNIQUE constraint were violated

        assertThat(store.find("microsoft", "vscode").orElseThrow().githubId()).isNull();
    }

    @Test
    void syncResultUpdatesStatusAndOnlySuccessMovesTheLastSyncTime() {
        long id = store.find("facebook", "react").orElseThrow().id();

        store.recordSyncResult(id, SyncStatus.SUCCEEDED, NOW);
        store.recordSyncResult(id, SyncStatus.FAILED, NOW.plusSeconds(3600));

        TrackedRepository repo = store.find("facebook", "react").orElseThrow();
        assertThat(repo.lastSyncStatus()).isEqualTo(SyncStatus.FAILED);
        assertThat(repo.lastSyncedAt()).isEqualTo(NOW);
    }

    @Test
    void updateBasedOnAStaleReadIsRejected() {
        long id = store.find("facebook", "react").orElseThrow().id();
        TrackedRepositoryEntity stale = repositories.findById(id).orElseThrow();
        entityManager.detach(stale);            // a copy read earlier, e.g. by another request

        store.recordSyncResult(id, SyncStatus.SUCCEEDED, NOW);   // someone else changes the row
        entityManager.flush();                  // version 0 -> 1 in the database

        stale.recordSyncResult(SyncStatus.FAILED, NOW);
        assertThatThrownBy(() -> repositories.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
