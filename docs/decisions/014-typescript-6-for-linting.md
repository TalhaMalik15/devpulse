# 014. Use TypeScript 6.0 (not 7) so the code can be linted with typescript-eslint

- **Status:** Accepted
- **Date:** 2026-11-29

## Problem

The frontend used TypeScript 7.0, the new native (Go) compiler. The checklist requires ESLint,
and the standard way to lint TypeScript with ESLint, typescript-eslint, supports only TypeScript
versions below 6.1: TypeScript 7 doesn't yet offer the JavaScript API that linters use to read
the code and its types.

## Decision

Pin TypeScript 6.0.3, the last JavaScript-based release, and lint with ESLint and typescript-eslint.

## Alternatives considered

- **Keep TypeScript 7 and lint with Oxlint.** Oxlint is fast and needs no TypeScript API, but it
  isn't ESLint, and it lacks the type-aware rules (such as detecting unhandled promises) that found
  real bugs in this code.
- **Keep TypeScript 7 for building and install TypeScript 6 only for ESLint.** Two compilers that
  could disagree, and npm can't install two versions under the same name at the top level without
  workarounds.

## Why this fits DevPulse

TypeScript 6 and 7 accept the same language; 7's advantage is compile speed, which doesn't matter
for a project this size (a full type check takes about a second). Type-aware linting catches bugs;
a faster compiler doesn't.

## Disadvantages

DevPulse is one major version behind the newest TypeScript compiler.

## Consequences

`typescript` is pinned to 6.0.3. The tsconfig files use only options valid in both 6 and 7.

## When to reconsider

As soon as typescript-eslint supports TypeScript 7: upgrade in its own pull request.
