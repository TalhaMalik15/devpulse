# 011. The browser never calls GitHub; all GitHub access goes through the backend

- **Status:** Accepted
- **Date:** 2026-11-28 (recording the Milestone 2 decision)

## Problem

The dashboard could fetch data from GitHub's API directly in the browser, which would remove the
need for much of the backend.

## Decision

The frontend talks only to DevPulse's own `/api`. Only the backend calls GitHub, and the CSP's
`connect-src 'self'` makes the browser refuse any other destination.

## Alternatives considered

- **Browser calls GitHub directly, anonymously.** Each visitor would get only 60 requests per hour
  from their own IP, with no cache and no history.
- **Browser calls GitHub with a token.** The token would be visible to every visitor and could be
  stolen and abused.

## Why this fits DevPulse

DevPulse's value is history and analytics over stored data, which only a server can collect and
keep. Server-side access keeps the token secret, lets all users share one cache and one rate-limit
budget, lets the dashboard keep working from stored data when GitHub is down, and gives one place to
validate input and handle GitHub's errors.

## Disadvantages

- The backend must be running for anything to work, and it becomes the single point of failure.
- All visitors share one rate limit, so the backend must ration requests (caching, capped lookups).

## Consequences

The GitHub client is the only code that knows GitHub's URLs, and it sends the token only to the
configured GitHub host.

## When to reconsider

If DevPulse added "sign in with GitHub" to show private repositories, each user's own token would
still stay on the server; the decision would remain.
