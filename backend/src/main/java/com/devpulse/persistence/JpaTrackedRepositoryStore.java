package com.devpulse.persistence;

import com.devpulse.persistence.SyncRun.SyncStatus;
import com.devpulse.persistence.entity.TrackedRepositoryEntity;
import com.devpulse.persistence.entity.TrackedRepositoryJpaRepository;
import com.devpulse.service.RepositoryNames;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * TrackedRepositoryStore backed by the tracked_repository table through JPA (see ADR 007).
 *
 * TRANSACTIONS: reads run in read-only transactions; each change runs in one transaction, or joins
 * the caller's (the sync wraps a repository's related updates in a single transaction).
 */
@Repository
@Transactional(readOnly = true)
public class JpaTrackedRepositoryStore implements TrackedRepositoryStore {

    private final TrackedRepositoryJpaRepository repositories;

    public JpaTrackedRepositoryStore(TrackedRepositoryJpaRepository repositories) {
        this.repositories = repositories;
    }

    @Override
    public List<TrackedRepository> findAll() {
        return repositories.findAllByOrderByIdAsc().stream().map(JpaTrackedRepositoryStore::toRecord).toList();
    }

    @Override
    public Optional<TrackedRepository> find(String owner, String name) {
        return repositories.findByFullNameKey(RepositoryNames.key(owner, name)).map(JpaTrackedRepositoryStore::toRecord);
    }

    /**
     * Checks first, so the normal duplicate case raises no database error. Two requests tracking the
     * same repository at the same moment can both pass the check; then the UNIQUE constraint rejects
     * the second insert, which is reported as "already tracked".
     *
     * Deliberately NOT part of a caller's transaction: on PostgreSQL a failed INSERT poisons the whole
     * transaction it runs in, so the insert gets its own (inside saveAndFlush) and can fail alone.
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean add(String owner, String name, Instant trackedAt) {
        String key = RepositoryNames.key(owner, name);
        if (repositories.existsByFullNameKey(key)) {
            return false;
        }
        try {
            repositories.saveAndFlush(new TrackedRepositoryEntity(owner, name, key, trackedAt));
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;   // lost a race with a concurrent insert of the same repository
        }
    }

    @Override
    @Transactional
    public boolean remove(String owner, String name) {
        return repositories.deleteByKey(RepositoryNames.key(owner, name)) > 0;
    }

    @Override
    @Transactional
    public boolean rename(long id, String newOwner, String newName) {
        String newKey = RepositoryNames.key(newOwner, newName);
        if (repositories.existsByFullNameKeyAndIdNot(newKey, id)) {
            return false;   // the new name is already tracked as its own row
        }
        return repositories.findById(id)
                .map(entity -> {
                    entity.rename(newOwner, newName, newKey);   // saved when the transaction commits
                    return true;
                })
                .orElse(false);
    }

    @Override
    @Transactional
    public void updateDetails(long id, long githubId, String htmlUrl, String defaultBranch, String visibility) {
        // The same GitHub repository can be tracked twice under old and new names (a rename onto a name
        // that was already tracked). Only the first row gets its GitHub id; the UNIQUE constraint on
        // github_id would reject the second, and the details are still worth keeping.
        boolean idTakenElsewhere = repositories.existsByGithubIdAndIdNot(githubId, id);
        repositories.findById(id).ifPresent(entity -> entity.updateDetails(
                idTakenElsewhere ? null : githubId, htmlUrl, defaultBranch, visibility));
    }

    @Override
    @Transactional
    public void recordSyncResult(long id, SyncStatus status, Instant at) {
        repositories.findById(id).ifPresent(entity -> entity.recordSyncResult(status, at));
    }

    @Override
    public int count() {
        return Math.toIntExact(repositories.count());
    }

    private static TrackedRepository toRecord(TrackedRepositoryEntity e) {
        return new TrackedRepository(e.getId(), e.getOwner(), e.getName(), e.getTrackedAt(),
                e.getGithubId(), e.getLastSyncedAt(), e.getLastSyncStatus());
    }
}
