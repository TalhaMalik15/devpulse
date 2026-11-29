package com.devpulse.history;

import com.devpulse.config.HistoryProperties;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.service.InvalidParameterException;
import com.devpulse.service.InvalidRepositoryNameException;
import com.devpulse.service.RepositoryNotTrackedException;
import com.devpulse.testsupport.InMemoryTrackedRepositoryStore;
import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HistoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-04T12:00:00Z");

    private InMemoryTrackedRepositoryStore tracked;
    private SnapshotStore snapshots;
    private HistoryService history;

    @BeforeEach
    void setUp() {
        tracked = InMemoryTrackedRepositoryStore.with("facebook/react");
        snapshots = mock(SnapshotStore.class);
        history = new HistoryService(tracked, snapshots, new MutableClock(NOW), new HistoryProperties(365, 90));
    }

    @Test
    void returnsSnapshotsForTheRequestedWindow() {
        long id = tracked.find("facebook", "react").orElseThrow().id();
        RepositorySnapshot point = new RepositorySnapshot(NOW, 1, 2, 3, null, 4, 5, 6, 7, null, null, false);
        when(snapshots.findSince(id, NOW.minus(Duration.ofDays(7)))).thenReturn(List.of(point));

        HistoryResponse response = history.history("Facebook", "React", 7);

        assertThat(response.repository()).isEqualTo("facebook/react");   // stored spelling
        assertThat(response.days()).isEqualTo(7);
        assertThat(response.count()).isEqualTo(1);
        assertThat(response.snapshots()).containsExactly(point);
    }

    @Test
    void untrackedRepositoryHasNoHistory() {
        assertThrows(RepositoryNotTrackedException.class, () -> history.history("nobody", "nothing", 30));
        verifyNoInteractions(snapshots);
    }

    @ParameterizedTest(name = "rejects days={0}")
    @ValueSource(ints = {0, -1, 91, 100000})
    void daysOutsideTheAllowedRangeAreRejected(int days) {
        assertThrows(InvalidParameterException.class, () -> history.history("facebook", "react", days));
        verifyNoInteractions(snapshots);
    }

    @ParameterizedTest(name = "accepts days={0}")
    @ValueSource(ints = {1, 30, 90})
    void daysAtTheEdgesAreAccepted(int days) {
        assertDoesNotThrow(() -> history.history("facebook", "react", days));
        verify(snapshots).findSince(anyLong(), eq(NOW.minus(Duration.ofDays(days))));
    }

    @Test
    void invalidNameIsRejectedFirst() {
        assertThrows(InvalidRepositoryNameException.class, () -> history.history("-bad", "react", 30));
    }
}
