# 012. Enforce code quality with Checkstyle, compiler warnings as errors, ESLint, Prettier and CodeQL

- **Status:** Accepted
- **Date:** 2026-11-29

## Problem

Until Milestone 6, code quality depended on care alone: nothing stopped an unused import, a
swallowed exception, an unhandled promise or a security bug from reaching `main`. The checklist
asks for a Java style checker, ESLint, Prettier, formatting checks and static analysis.

## Decision

- **Java:** Checkstyle 14 with a project rule set (`config/checkstyle/checkstyle.xml`) focused on
  real problems: unused imports, missing braces, empty catch blocks, `equals` without `hashCode`,
  oversized or overly complex methods, naming. Any violation fails the build. `javac` runs with
  `-Xlint:unchecked,deprecation -Werror`, so compiler warnings fail the build too.
- **Coverage:** JaCoCo writes a coverage report after every test run (no minimum yet).
- **TypeScript:** ESLint 10 with typescript-eslint's type-aware recommended rules, the React hooks
  and React Refresh rules, and Prettier for formatting. `npm run lint` and `npm run format:check`
  run in CI.
- **Security static analysis:** GitHub CodeQL on Java and TypeScript, on every push, pull request
  and weekly.

## Alternatives considered

- **Google Java Style (Checkstyle's built-in `google_checks.xml`).** Thorough, but it requires
  2-space indentation and would flag thousands of purely cosmetic differences in existing code,
  burying the useful findings.
- **SpotBugs.** Finds bytecode-level bug patterns. Deferred: it is noisy on records and Spring
  components (exposing internal representation warnings), and CodeQL already covers the
  security-relevant patterns. Reconsidered if CodeQL and Checkstyle miss a class of bug.
- **SonarCloud.** Combines many analyses with a dashboard, but needs an external account and a
  token in CI. The checklist marks it "if useful"; the tools above cover the same ground without a
  third-party service.
- **A coverage minimum now.** A threshold set before measuring is arbitrary. The first CI report
  gives the real number; a minimum just below it is added later, so coverage can't silently fall.

## Why this fits DevPulse

Every check runs locally with the same commands CI uses (`./gradlew build`, `npm run lint`), so a
failure is reproducible on a laptop. The rules were tuned against the existing code: Checkstyle
found 8 issues on its first run, all fixed or (in one case) suppressed in place with a reason and
a planned fix. ESLint's first run found 10, including two real ones: promises passed to `onClick`
and `onSubmit` with their errors ignored, and two React effects that set state synchronously.

## Disadvantages

- More tools to keep updated (Dependabot proposes the updates).
- Rules can annoy; the answer is to change a rule on purpose (in a pull request), never to
  suppress warnings in bulk.

## Consequences

`./gradlew build` now runs Checkstyle and fails on any compiler warning. Suppressing a rule needs
`@SuppressWarnings("checkstyle:Rule")` (or an ESLint disable comment) with a written reason.

## When to reconsider

If a team grew around the project, a shared formatter for Java (for example Spotless with
google-java-format) would remove style discussions entirely.
