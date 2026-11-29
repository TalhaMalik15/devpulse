# Dependency security alerts

Every open Dependabot alert, what it affects and how it is resolved. An alert is never dismissed
without a line here saying why. Updated in the same pull request that changes a dependency.

_Last reviewed: 2026-11-29 (30 open alerts on `main` at commit b3dfde4)._

## How alerts are resolved

1. **Patched release in the same line** (preferred): override the version Spring Boot pins, in
   `backend/build.gradle.kts`, to a patched release that has been public for at least 7 days.
2. **Patched only in a new major line:** check whether DevPulse uses the vulnerable code, record
   the finding here, and plan the upgrade (see ADR 016).
3. **Build tool:** update the wrapper; CI's `setup-gradle` step validates the wrapper jar checksum,
   and Gradle checks the distribution against `distributionSha256Sum`.

## Alerts on 2026-11-29

| Library | Alerts (severity) | Fixed in | DevPulse now | Resolution |
|---|---|---|---|---|
| `tomcat-embed-core` | 7 (5 critical, 1 high, 1 moderate) | 10.1.56 to 10.1.59 | 10.1.62 | override `tomcat.version` |
| `jackson-databind` | 9 (3 high, 6 moderate) | 2.21.5 to 2.21.7 | 2.21.8 | override `jackson-bom.version` |
| `jackson-core` | 2 (high) | 2.21.7 | 2.21.8 | same override |
| `postgresql` (JDBC driver) | 1 (high) | 42.7.12 | 42.7.14 | override `postgresql.version` |
| `httpcore5`, `httpcore5-h2` | 2 (high) | 5.4.3 | 5.4.4 | override `httpcore5.version` |
| `httpclient5` | 1 (moderate) | 5.6.3 | 5.6.5 | override `httpclient5.version` |
| `log4j-api` | 1 (moderate) | 2.25.5 | 2.25.5 | override `log4j2.version` |
| `commons-lang3` | 1 (moderate) | 3.18.0 | 3.22.0 | override `commons-lang3.version` |
| `commons-compress` (test only, via Testcontainers) | 2 (moderate) | 1.26.0 | 1.28.0 | `dependencyManagement` entry |
| `gradle-core` (build tool) | 2 (high) | 8.14.4 | 9.9.2 | wrapper update (Dependabot PR #9) |
| `spring-webmvc` | 2 (critical) | Spring Framework 7 only (no open-source 6.2 fix) | 6.2.x | **not reachable**, see below; fixed by the Spring Boot 4 migration |

Expected after this change: 28 alerts close; the 2 `spring-webmvc` alerts stay open until Spring
Boot 4.

## Spring Web MVC (GHSA-pc63-qcmh-9cmg, GHSA-j9f9-w8pj-32f8)

- **XsltView SSRF/RCE** needs an application that renders `XsltView`. DevPulse renders no views at
  all: its controllers return JSON (`@RestController`) and the dashboard is static files.
- **SSE stream corruption** needs Server-Sent Events with view fragments (`SseEmitter` with
  `FragmentsRendering`). DevPulse has no SSE endpoint.
- Checked with `grep -rniE "xslt|SseEmitter|FragmentsRendering|ModelAndView|text/event-stream" backend/src`
  (no matches). Re-check this if either feature is ever added.

The alerts stay **open** (not dismissed) so they remain visible until the upgrade lands.

## Why overrides, and their limit

Spring Boot 3.5.16 is the last open-source 3.5 release, so its pinned versions stop receiving
fixes. Overriding a library within its own minor line (or one minor up, for HttpComponents and
Log4j) is the standard Spring Boot mechanism and is covered by the full test suite in CI. It does
not fix Spring Framework itself, which is why the Spring Boot 4 migration comes next (ADR 016). All
overrides are deleted during that migration.
