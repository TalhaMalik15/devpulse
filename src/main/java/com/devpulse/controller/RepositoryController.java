package com.devpulse.controller;

import com.devpulse.model.GitRepository;
import com.devpulse.service.RepositoryService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * HTTP endpoints for repositories. Every method returns Java objects,
 * which Spring turns into JSON.
 *
 * Notice there's no error handling here: when the service throws
 * RepositoryNotFoundException, ApiExceptionHandler turns it into a 404.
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

    /** GET /api/repositories -> 200 with every tracked repo, most stars first. */
    @GetMapping
    public List<GitRepository> getAll() {
        return service.findAll();
    }

    /** GET /api/repositories/{owner}/{name} -> 200 with live data for any public repo, or 404. */
    @GetMapping("/{owner}/{name}")
    public GitRepository getOne(@PathVariable String owner, @PathVariable String name) {
        return service.findByFullName(owner, name);
    }

    /** POST /api/repositories/{owner}/{name} -> 201 Created; the repo now appears in the list. */
    @PostMapping("/{owner}/{name}")
    @ResponseStatus(HttpStatus.CREATED)
    public GitRepository track(@PathVariable String owner, @PathVariable String name) {
        return service.track(owner, name);
    }

    /** DELETE /api/repositories/{owner}/{name} -> 204 No Content. */
    @DeleteMapping("/{owner}/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void untrack(@PathVariable String owner, @PathVariable String name) {
        service.untrack(owner, name);
    }
}
