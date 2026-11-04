package com.devpulse.service;

import com.devpulse.model.GitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit tests: no Spring, no web server, just the class. Runs in milliseconds. */
class RepositoryServiceTest {

    private RepositoryService service;

    @BeforeEach
    void setUp() {
        service = new RepositoryService();
    }

    @Test
    void findAllReturnsReposSortedByStarsDescending() {
        List<GitRepository> repos = service.findAll();

        assertThat(repos).isNotEmpty();
        for (int i = 1; i < repos.size(); i++) {
            assertThat(repos.get(i - 1).stars()).isGreaterThanOrEqualTo(repos.get(i).stars());
        }
    }

    @Test
    void findByFullNameIsCaseInsensitive() {
        assertThat(service.findByFullName("Spring-Projects", "SPRING-BOOT")).isPresent();
    }

    @Test
    void findByFullNameReturnsEmptyForUnknownRepo() {
        assertThat(service.findByFullName("nobody", "nothing")).isEmpty();
    }

    @Test
    void fullNameJoinsOwnerAndName() {
        GitRepository repo = service.findByFullName("facebook", "react").orElseThrow();
        assertThat(repo.fullName()).isEqualTo("facebook/react");
    }
}
