# 015. Typed, validated settings and dev/prod profiles

- **Status:** Accepted
- **Date:** 2026-11-29

## Problem

Settings were read with `@Value("${...:default}")` in constructors. The defaults were scattered
across classes (and could disagree with `application.properties`), nothing checked that a value made
sense (a negative cache time or zero page limit would start fine and misbehave later), and the
same settings served a laptop and a deployed server.

## Decision

- Each group of settings is a Java record annotated with `@ConfigurationProperties` and
  `@Validated`: `GitHubProperties` (`github.*`), `CacheProperties`, `TrackingProperties`,
  `InsightsProperties`, `SyncProperties`, `HistoryProperties` and `ReviewsProperties`
  (`devpulse.*`). Defaults live in one place, the record (`@DefaultValue`), and Bean Validation
  constraints (`@Min`, `@Max`, `@NotBlank`, `@DurationMin`) are checked at startup.
- Two profiles: `dev` (the default) and `prod` (`SPRING_PROFILES_ACTIVE=prod`, set by the Docker
  image). Shared settings stay in `application.properties`; each profile file holds only what
  differs: the database URL's fallback and logging levels.
- The setting names did not change, so existing environment variables keep working.

## Alternatives considered

- **Keep `@Value`.** Shortest, but no validation, no single place for defaults, and every class
  repeats the key as a string that a typo silently breaks.
- **One big `DevPulseProperties` record.** One class to inject everywhere, but every service would
  then depend on every setting, and tests would build the whole tree to change one value.
- **YAML instead of `.properties`.** Nicer nesting, but the files are short and flat, and properties
  files can't be broken by indentation.
- **Profile-specific database credentials in files.** Rejected: secrets come only from the
  environment, in every profile.

## Why this fits DevPulse

A wrong setting now stops the app at startup with a report that names the property
(`devpulse.history.max-days`), the value and the reason ("must be less than or equal to 365"),
instead of a confusing error at 3 a.m. during a sync. Services receive only the settings they use, so a test passes, for example,
`new TrackingProperties(25)`. In production there is no localhost fallback for the database, so a
missing `DEVPULSE_DB_URL` stops the app instead of letting it connect to the wrong place.

## Disadvantages

- Seven small classes instead of annotations on constructor parameters.
- The scheduler still reads `devpulse.sync.initial-delay` and `interval` through `@Scheduled`
  placeholders, because annotations can't refer to a bean; the record validates the same keys.

## Consequences

Every new setting is added to a properties record with a default and constraints, documented in
`application.properties` and, if it's needed at deploy time, in `.env.example`.

## When to reconsider

If settings needed to change while the app runs, they would move to a database table or a
configuration service; startup-bound properties are right for a single-instance app.
