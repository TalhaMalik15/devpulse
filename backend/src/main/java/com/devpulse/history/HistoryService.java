package com.devpulse.history;

import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.persistence.TrackedRepository;
import com.devpulse.persistence.TrackedRepositoryStore;
import com.devpulse.service.InvalidParameterException;
import com.devpulse.service.RepositoryNames;
import com.devpulse.service.RepositoryNotTrackedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Reads a tracked repository's stored snapshots, so trends can be charted. */
@Service
public class HistoryService {

    private final TrackedRepositoryStore trackedStore;
    private final SnapshotStore snapshots;
    private final Clock clock;
    private final int maxDays;

    /** @param maxDays longest window a request may ask for; bounds the size of a response */
    public HistoryService(TrackedRepositoryStore trackedStore,
                          SnapshotStore snapshots,
                          Clock clock,
                          @Value("${devpulse.history.max-days:90}") int maxDays) {
        this.trackedStore = trackedStore;
        this.snapshots = snapshots;
        this.clock = clock;
        this.maxDays = maxDays;
    }

    /**
     * @throws com.devpulse.service.InvalidRepositoryNameException if the name can't be a GitHub repository
     * @throws InvalidParameterException     if days is outside 1..maxDays
     * @throws RepositoryNotTrackedException if the repository isn't tracked
     */
    public HistoryResponse history(String owner, String name, int days) {
        RepositoryNames.validate(owner, name);
        if (days < 1 || days > maxDays) {
            throw new InvalidParameterException("days must be between 1 and " + maxDays);
        }
        TrackedRepository repo = trackedStore.find(owner, name)
                .orElseThrow(() -> new RepositoryNotTrackedException(owner, name));

        Instant since = clock.instant().minus(Duration.ofDays(days));
        List<RepositorySnapshot> points = snapshots.findSince(repo.id(), since);
        return new HistoryResponse(repo.fullName(), days, points.size(), points);
    }
}
