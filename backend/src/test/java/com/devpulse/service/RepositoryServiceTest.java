package com.devpulse.service;

import com.devpulse.config.TrackingProperties;
import com.devpulse.config.CacheProperties;
import com.devpulse.github.GitHubApiException;
import com.devpulse.github.GitHubClient;
import com.devpulse.github.GitHubRateLimitException;
import com.devpulse.github.RepositoryNotFoundException;
import com.devpulse.model.GitRepository;
import com.devpulse.persistence.RepositorySnapshot;
import com.devpulse.persistence.SnapshotStore;
import com.devpulse.testsupport.InMemoryTrackedRepositoryStore;
import com.devpulse.testsupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the service. GitHubClient is replaced by a Mockito mock (a fake we control),
 * and time is controlled by a fake clock, so we can test caching without waiting 5 minutes.
 */
class RepositoryServiceTest {

    private static final long TTL_SECONDS = 300;

    /** Star counts our fake GitHub reports for each repo. */
    private static final Map<String, Integer> STARS = Map.of(
            "facebook/react", 235000,
            "spring-projects/spring-boot", 76000,
            "microsoft/vscode", 170000);

    private GitHubClient gitHub;
    private MutableClock clock;
    private InMemoryTrackedRepositoryStore store;
    private SnapshotStore snapshots;
    private RepositoryService service;

    @BeforeEach
    void setUp() {
        gitHub = mock(GitHubClient.class);
        snapshots = mock(SnapshotStore.class);     // no stored snapshots unless a test says so
        clock = new MutableClock(Instant.parse("2026-11-04T12:00:00Z"));
        service = newService(500, 25);

        // By default the fake GitHub returns a repo for any name.
        when(gitHub.fetchRepository(anyString(), anyString()))
                .thenAnswer(call -> repo(call.getArgument(0), call.getArgument(1)));
    }

    private RepositoryService newService(int maxCacheEntries, int maxTracked) {
        store = InMemoryTrackedRepositoryStore.with(STARS.keySet().toArray(String[]::new));
        return new RepositoryService(gitHub, store, snapshots, clock,
                new CacheProperties(TTL_SECONDS, maxCacheEntries, 100), new TrackingProperties(maxTracked));
    }

    private static GitRepository repo(String owner, String name) {
        int stars = STARS.getOrDefault(owner + "/" + name, 10);
        return new GitRepository(owner, name, "https://github.com/" + owner + "/" + name,
                stars, 0, Instant.parse("2026-11-01T00:00:00Z"));
    }

    // ---------------------------------------------------------------- caching

    @Test
    void secondRequestWithinTtlIsServedFromCache() {
        service.findByFullName("facebook", "react");
        service.findByFullName("facebook", "react");

        verify(gitHub, times(1)).fetchRepository("facebook", "react");
    }

    @Test
    void requestAfterTtlFetchesAgain() {
        service.findByFullName("facebook", "react");
        clock.advance(Duration.ofSeconds(TTL_SECONDS + 1));
        service.findByFullName("facebook", "react");

        verify(gitHub, times(2)).fetchRepository("facebook", "react");
    }

    @Test
    void cacheIgnoresLetterCase() {
        service.findByFullName("Facebook", "React");
        service.findByFullName("facebook", "react");

        verify(gitHub, times(1)).fetchRepository(anyString(), anyString());
    }

    @Test
    void cacheNeverGrowsPastItsLimit() {
        RepositoryService small = newService(2, 25);

        small.findByFullName("a", "one");
        clock.advance(Duration.ofSeconds(1));
        small.findByFullName("b", "two");
        clock.advance(Duration.ofSeconds(1));
        small.findByFullName("c", "three");      // cache full: the oldest entry (a/one) is evicted

        small.findByFullName("b", "two");        // still cached
        small.findByFullName("a", "one");        // evicted, so fetched again

        verify(gitHub, times(1)).fetchRepository("b", "two");
        verify(gitHub, times(2)).fetchRepository("a", "one");
    }

    // ---------------------------------------------------------------- GitHub failures

    @Test
    void servesStaleDataWhenGitHubIsRateLimited() {
        GitRepository original = service.findByFullName("facebook", "react");
        clock.advance(Duration.ofSeconds(TTL_SECONDS + 1));
        when(gitHub.fetchRepository("facebook", "react")).thenThrow(new GitHubRateLimitException(null));

        assertThat(service.findByFullName("facebook", "react")).isEqualTo(original);
    }

    @Test
    void failureWithNothingCachedIsPassedOn() {
        when(gitHub.fetchRepository("facebook", "react")).thenThrow(new GitHubApiException("GitHub is down"));

        assertThrows(GitHubApiException.class, () -> service.findByFullName("facebook", "react"));
    }

    @Test
    void deletedRepoIsNotServedFromStaleCache() {
        service.findByFullName("facebook", "react");
        clock.advance(Duration.ofSeconds(TTL_SECONDS + 1));
        when(gitHub.fetchRepository("facebook", "react"))
                .thenThrow(new RepositoryNotFoundException("facebook", "react"));

        assertThrows(RepositoryNotFoundException.class, () -> service.findByFullName("facebook", "react"));
    }

    // ---------------------------------------------------------------- listing and tracking

    @Test
    void findAllReturnsDefaultReposSortedByStars() {
        List<String> names = service.findAll().stream().map(GitRepository::fullName).toList();

        assertThat(names).containsExactly("facebook/react", "microsoft/vscode", "spring-projects/spring-boot");
    }

    @Test
    void findAllSkipsTrackedRepoThatWasDeleted() {
        when(gitHub.fetchRepository("microsoft", "vscode"))
                .thenThrow(new RepositoryNotFoundException("microsoft", "vscode"));

        assertThat(service.findAll()).extracting(GitRepository::name).containsExactly("react", "spring-boot");
    }

    // ---------------------------------------------------------------- renames and GitHub outages

    @Test
    void listUsesStoredNamesEvenWhenGitHubReportsANewOne() {
        // GitHub renamed facebook/react to react/react and answers with the new name.
        when(gitHub.fetchRepository("facebook", "react"))
                .thenReturn(new GitRepository("react", "react", "https://github.com/react/react", 252000, 0, null));

        GitRepository listed = service.findAll().stream()
                .filter(r -> r.stars() == 252000).findFirst().orElseThrow();

        assertThat(listed.fullName()).isEqualTo("facebook/react");      // matches what /history expects
        assertThat(listed.url()).isEqualTo("https://github.com/react/react");
        assertThat(store.find("facebook", "react")).isPresent();         // a GET never renames
    }

    @Test
    void listFallsBackToStoredSnapshotsWhenGitHubIsRateLimited() {
        long reactId = store.find("facebook", "react").orElseThrow().id();
        when(snapshots.findLatest(reactId)).thenReturn(Optional.of(
                new RepositorySnapshot(clock.instant(), 250000, 300, 0, null, 200, 0, 0, 0, null, null, true)));
        when(gitHub.fetchRepository(anyString(), anyString())).thenThrow(new GitHubRateLimitException(null));

        List<GitRepository> listed = service.findAll();

        assertThat(listed).hasSize(STARS.size());                       // every tracked repo still listed
        GitRepository react = listed.get(0);
        assertThat(react.fullName()).isEqualTo("facebook/react");
        assertThat(react.stars()).isEqualTo(250000);
        assertThat(react.openIssuesCount()).isEqualTo(500);              // issues + PRs, like GitHub's count
        assertThat(listed.get(1).stars()).isZero();                      // never synced: zeros
    }

    @Test
    void listStopsCallingGitHubAfterTheFirstFailure() {
        when(gitHub.fetchRepository(anyString(), anyString())).thenThrow(new GitHubRateLimitException(null));

        service.findAll();

        verify(gitHub, times(1)).fetchRepository(anyString(), anyString());
    }

    @Test
    void trackingTheOldNameOfARenamedRepositoryDoesNotCreateADuplicate() {
        // facebook/react is tracked; GitHub now calls it react/react.
        when(gitHub.fetchRepository("facebook", "react"))
                .thenReturn(new GitRepository("react", "react", "https://github.com/react/react", 1, 0, null));

        service.track("facebook", "react");

        assertThat(store.count()).isEqualTo(STARS.size());
    }

    @Test
    void trackAddsRepoToList() {
        service.track("junit-team", "junit-framework");

        assertThat(service.findAll()).extracting(GitRepository::name).contains("junit-framework");
    }

    @Test
    void trackStoresTheNameAsGitHubSpellsIt() {
        when(gitHub.fetchRepository("JUNIT-TEAM", "Junit-Framework"))
                .thenReturn(repo("junit-team", "junit-framework"));

        service.track("JUNIT-TEAM", "Junit-Framework");

        assertThat(store.find("junit-team", "junit-framework"))
                .hasValueSatisfying(t -> assertThat(t.fullName()).isEqualTo("junit-team/junit-framework"));
        assertThat(store.find("junit-team", "junit-framework").orElseThrow().trackedAt())
                .isEqualTo(clock.instant());
    }

    @Test
    void trackingTheSameRepoTwiceKeepsOneEntry() {
        service.track("junit-team", "junit-framework");
        service.track("Junit-Team", "JUNIT-FRAMEWORK");

        assertThat(store.count()).isEqualTo(STARS.size() + 1);
    }

    @Test
    void untrackRemovesRepoFromList() {
        service.untrack("facebook", "react");

        assertThat(service.findAll()).extracting(GitRepository::name).doesNotContain("react");
    }

    @Test
    void trackingNonexistentRepoFailsAndAddsNothing() {
        when(gitHub.fetchRepository("nobody", "nothing")).thenThrow(new RepositoryNotFoundException("nobody", "nothing"));

        assertThrows(RepositoryNotFoundException.class, () -> service.track("nobody", "nothing"));
        assertThat(service.findAll()).hasSize(STARS.size());
    }

    @Test
    void trackingLimitIsEnforced() {
        RepositoryService limited = newService(500, STARS.size() + 1);   // room for exactly one more

        limited.track("a", "one");
        assertThrows(TrackingLimitExceededException.class, () -> limited.track("b", "two"));
        assertDoesNotThrow(() -> limited.track("facebook", "react"));    // already tracked: doesn't count
    }

    // ---------------------------------------------------------------- input validation

    @ParameterizedTest(name = "rejects owner=\"{0}\" name=\"{1}\"")
    @CsvSource({
            "'',react",                                    // empty owner
            "-facebook,react",                             // owner starts with a hyphen
            "face book,react",                             // space
            "facebook,''",                                 // empty name
            "facebook,.",                                  // path tricks
            "facebook,..",
            "facebook,re/act",                             // slash would change the URL path
            "facebook,react?x=1",                          // query-string injection
            "a234567890123456789012345678901234567890,x"   // owner longer than 39 characters
    })
    void rejectsInvalidNamesWithoutCallingGitHub(String owner, String name) {
        assertThrows(InvalidRepositoryNameException.class, () -> service.findByFullName(owner, name));
        assertThrows(InvalidRepositoryNameException.class, () -> service.track(owner, name));
        assertThrows(InvalidRepositoryNameException.class, () -> service.untrack(owner, name));
        verifyNoInteractions(gitHub);
    }

    @ParameterizedTest(name = "accepts {0}/{1}")
    @CsvSource({
            "facebook,react",
            "socketio,socket.io",
            "some-user,my_repo-2",
            "a,b"
    })
    void acceptsValidNames(String owner, String name) {
        assertDoesNotThrow(() -> service.findByFullName(owner, name));
    }
}
