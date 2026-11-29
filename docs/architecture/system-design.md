# System design

DevPulse is a **modular monolith**: one Spring Boot process with clear internal modules, one
PostgreSQL database, and a React dashboard that the same process serves. Why a monolith rather than
microservices is recorded in [ADR 0001](../decisions/001-modular-monolith.md).

## Architecture

```mermaid
flowchart LR
    Browser["Browser<br/>React + TypeScript dashboard"]
    subgraph App["Spring Boot application (one process)"]
        direction TB
        Web["Web layer<br/>controllers, validation,<br/>Problem Details errors,<br/>security headers"]
        Services["Services<br/>repositories, insights,<br/>history, review analytics"]
        Sync["Sync scheduler<br/>hourly, one run at a time"]
        Cache["In-memory cache<br/>5-minute TTL"]
        Client["GitHub client<br/>pagination, rate limits,<br/>token handling"]
        Store["Persistence<br/>JdbcClient + Flyway"]
    end
    DB[("PostgreSQL<br/>tracked repos, snapshots,<br/>pull requests, sync log")]
    GH["GitHub REST API"]

    Browser -- "HTTPS JSON /api/**" --> Web
    Web --> Services
    Services --> Cache
    Cache -- "miss" --> Client
    Services --> Store
    Sync -- "fresh data, bypasses cache" --> Client
    Sync --> Services
    Sync --> Store
    Store --> DB
    Client -- "token only to api.github.com" --> GH
```

**How to read it.** The browser only ever talks to DevPulse; it never calls GitHub directly. That
keeps the GitHub token on the server, lets every user share one cache and one rate-limit budget,
and means the dashboard keeps working from stored data when GitHub is down.

Requests from the dashboard enter the **web layer**, which validates input and turns every error
into the same JSON shape (RFC 9457 Problem Details). Controllers stay thin and call **services**,
which hold the logic. Live data (open issues and PRs) goes through a 5-minute **cache** in front of
the **GitHub client**; stored data (history, review analytics) comes from **PostgreSQL** through the
**persistence** module, which uses plain SQL.

The **sync scheduler** runs separately from requests. Every hour it fetches fresh data straight
from GitHub, deliberately bypassing the cache so a snapshot is never built from a five-minute-old
copy, and writes snapshots, pull requests and a sync-log entry for each repository.

## Module boundaries

| Package | Responsibility | May depend on |
|---|---|---|
| `controller` | HTTP: routes, status codes, error mapping | `service`, `insights`, `history`, `reviews`, `sync` |
| `service` | Tracking rules: validate, limit, de-duplicate | `github`, `persistence` |
| `github` | Everything about talking to GitHub | `cache` only |
| `insights` | Pure calculations on open work | `github` (data types) |
| `reviews`, `history` | Analytics read from stored data | `persistence` |
| `sync` | The hourly job and its log | `github`, `insights`, `persistence` |
| `persistence` | SQL, and nothing else | none (JDBC only) |
| `config` | Web serving, security headers, beans | Spring only |

Two rules keep this honest: **controllers never touch SQL or GitHub directly**, and **GitHub types
never leak out of the API**: responses are DevPulse's own records. Milestone 6 enforces the
dependency rules with an automated architecture test.

## Request flow: opening a repository's dashboard

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant R as React dashboard
    participant C as Controller
    participant S as Service
    participant K as Cache (5 min)
    participant G as GitHub client
    participant D as PostgreSQL

    U->>R: selects facebook/react
    R->>C: GET /api/repositories/facebook/react/summary
    C->>C: validate owner/name (400 if invalid)
    C->>S: summary(owner, name)
    S->>K: open issues and PRs?
    alt cached and younger than 5 minutes
        K-->>S: cached lists
    else miss or expired
        K->>G: fetch (follows Link header, max 3 pages)
        G-->>K: lists, or 404 / 403 rate limit / 5xx
        Note over K,G: on a temporary failure the last good copy is served
    end
    S-->>C: summary computed with the current time
    C-->>R: 200 JSON (or Problem Details 4xx/5xx)
    R->>C: GET .../reviews?days=30 and .../history?days=30
    C->>D: aggregate SQL (median, P90) and snapshots
    D-->>C: rows
    C-->>R: 200 JSON
    R-->>U: cards, table and chart
```

**What the diagram shows.** Steps 1 to 3 are the cheap part: the name is validated before any
network call, so a malformed name costs nothing. In steps 4 to 8 the summary is served from the
cache when possible; on a miss the GitHub client follows GitHub's pagination links, and if GitHub
fails temporarily the cache serves its last good copy instead of an error. The ages in the summary
are always recomputed from the current time, so a cached list never shows an out-of-date age. The
analytics requests (steps 10 to 13) never touch GitHub at all: they are aggregate SQL over data the
sync stored, which is why they stay fast and work during GitHub outages.

## Deployment shape

One Docker image (multi-stage `Dockerfile`: Node builds the dashboard, a JDK builds the jar, a
JRE runs it as an unprivileged user) plus PostgreSQL, wired together by `docker-compose.yml` with
the database in a named volume. Without Docker, the same jar (`backend/build/libs/devpulse.jar`)
runs directly. Milestone 16 deploys it with managed PostgreSQL. Why: ADR 013.
