# 006. Build the backend with Gradle (Kotlin DSL) instead of Maven

- **Status:** Accepted
- **Date:** 2026-11-28
- **Update 2026-11-29:** the wrapper moved to Gradle 9.9.2 to fix two Gradle security alerts
  (`docs/security/dependency-alerts.md`); the decision itself is unchanged.

## Problem

Milestones 1 to 4 used Maven. The project's engineering checklist specifies Gradle, and Milestone 6
adds several build-time tools (static analysis, coverage, Testcontainers), so the build is about to
grow. This is the cheapest moment to choose the build tool deliberately.

## Decision

Switch to Gradle 8.14.3 with the Kotlin DSL and the Gradle Wrapper, as a root build with one
`backend` subproject. The frontend stays an npm project.

## Alternatives considered

- **Keep Maven.** Perfectly adequate and still the most common build tool in Spring projects. It
  lost mainly because the checklist asks for Gradle, and because adding tasks (for example a task
  that runs the frontend build) is shorter in Gradle than in Maven plugin XML.
- **Gradle with the Groovy DSL.** Older and more examples online, but the Kotlin DSL gives
  autocompletion and compile-time errors in IntelliJ, which helps when learning a build tool.
- **Building the frontend from Gradle** (a Node plugin). It would make one command build everything,
  but it hides npm behind a plugin and adds a dependency; CI runs both builds explicitly instead.

## Why this fits DevPulse

The Wrapper (`gradlew`, `gradlew.bat`) pins the exact Gradle version in the repository, so anyone
who clones DevPulse builds with the same version without installing Gradle, and the distribution's
SHA-256 checksum is verified before it runs. Gradle's build cache and incremental compilation make
the test-edit loop faster as the project grows.

## Disadvantages

- A build script is code and can grow complex; Maven's rigid structure prevents that.
- The wrapper's jar is a binary file in the repository; it must be validated (CI runs Gradle's
  official wrapper validation from Milestone 6).
- Commands changed (`mvn test` is now `gradlew test`), and older notes that mention Maven are stale.

## Consequences

Build output moves from `target/` to `backend/build/`; the jar is `backend/build/libs/devpulse.jar`.
Spring Boot's Gradle plugin still manages all Spring dependency versions, exactly as the Maven
parent POM did, so no library versions changed in the switch.

## When to reconsider

If the build script started to need custom plugins or complex logic that nobody on the team
understands, Maven's convention-over-configuration would be the safer choice.
