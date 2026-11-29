# 009. Stay on Spring Boot 3.5 until the deployment milestone

- **Status:** Accepted
- **Date:** 2026-11-28

## Problem

DevPulse uses Spring Boot 3.5.16, the last open-source release of the 3.5 line. Spring Boot 4 is
available, and 3.5 no longer receives open-source security updates.

## Decision

Stay on 3.5.16 while building features, and migrate to Spring Boot 4 as its own change before the
application is deployed publicly (Milestone 16).

## Alternatives considered

- **Migrate now.** Gets security updates immediately, but mixing a framework migration (Jakarta and
  library changes, Jackson 3, changed test annotations) into feature work makes failures hard to
  attribute.
- **Stay on 3.5 permanently.** Unacceptable for a deployed service once vulnerabilities are found.

## Why this fits DevPulse

Until deployment DevPulse binds only to `127.0.0.1`, so a framework vulnerability can't be reached
from the network. A migration is safest when the test suite is at its strongest, which is after
Milestones 6 to 13 add Testcontainers, end-to-end and security tests.

## Disadvantages

- Some code written now will need changing during the migration.
- Dependency scanning (Milestone 6) will report known 3.5 vulnerabilities in the meantime; each one
  is assessed and recorded rather than ignored.

## Consequences

The migration is a dedicated pull request with its own changelog entry.

## When to reconsider

Immediately, if a vulnerability is found that is exploitable on a local-only server, or if a needed
library drops 3.5 support.
