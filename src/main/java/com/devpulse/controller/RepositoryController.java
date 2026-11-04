package com.devpulse.controller;

import com.devpulse.model.GitRepository;
import com.devpulse.service.RepositoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * HTTP endpoints for repositories. Every method returns Java objects,
 * which Spring turns into JSON.
 */
@RestController
@RequestMapping("/api/repositories")
public class RepositoryController {

    private final RepositoryService service;

    // Constructor injection: Spring sees this constructor and passes in the
    // RepositoryService it created. This also makes the class easy to test.
    public RepositoryController(RepositoryService service) {
        this.service = service;
    }

    /** GET /api/repositories -> 200 OK with a JSON array. */
    @GetMapping
    public List<GitRepository> getAll() {
        return service.findAll();
    }

    /** GET /api/repositories/{owner}/{name} -> 200 with the repo, or 404 if untracked. */
    @GetMapping("/{owner}/{name}")
    public ResponseEntity<GitRepository> getOne(@PathVariable String owner,
                                                @PathVariable String name) {
        return service.findByFullName(owner, name)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
