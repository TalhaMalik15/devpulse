# DevPulse

Developer productivity and project analytics for GitHub repositories.

DevPulse connects to GitHub repositories and surfaces open pull requests, review delays, issue age, and activity trends.

**Status:** Milestone 1 (foundation). The backend serves sample repository data over a REST API. GitHub integration comes next.

## Tech stack

Java 21 · Spring Boot 3.5 · Maven · JUnit 5

Planned: PostgreSQL, React + TypeScript, Docker, GitHub Actions

## Running locally

Prerequisites: JDK 21 and Maven 3.9+ (`java -version`, `mvn -version`).

```bash
mvn spring-boot:run     # start the server on http://localhost:8080
mvn test                # run all tests
```

## API

| Method | Path | Description |
|---|---|---|
| GET | `/api/health` | Liveness check → `{"status":"UP","timestamp":"..."}` |
| GET | `/api/repositories` | All tracked repositories, most stars first |
| GET | `/api/repositories/{owner}/{name}` | One repository, or `404` if not tracked |

Example:

```bash
curl http://localhost:8080/api/repositories/spring-projects/spring-boot
```

```json
{
  "owner": "spring-projects",
  "name": "spring-boot",
  "url": "https://github.com/spring-projects/spring-boot",
  "stars": 76000,
  "lastUpdatedAt": "2026-10-15T18:30:00Z"
}
```

## Project structure

```
src/main/java/com/devpulse/
├── DevPulseApplication.java     entry point
├── controller/                  HTTP layer: routes requests, returns JSON
│   ├── HealthController.java
│   └── RepositoryController.java
├── service/                     business logic, independent of HTTP
│   └── RepositoryService.java
└── model/                       data types
    └── GitRepository.java
```

Controllers stay thin and delegate to services. That way the data source can change (in-memory → GitHub API → PostgreSQL) without touching the HTTP layer.

## Roadmap

- [x] **Milestone 1:** Spring Boot service, health check, repository model and endpoints, tests
- [ ] **Milestone 2:** Fetch live data from the GitHub REST API (pagination, rate limits, error handling)
- [ ] **Milestone 3:** Persist to PostgreSQL; analytics queries for PR age and review delays
- [ ] **Milestone 4:** React dashboard
- [ ] **Milestone 5:** Docker, CI with GitHub Actions, integration tests
- [ ] **Milestone 6:** Deploy and benchmark
