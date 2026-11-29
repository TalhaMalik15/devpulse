# Engineering notes

These are my own notes on how and why DevPulse works the way it does, written in my own words as
decisions happen. They're the evidence that I understand the system, so nothing in this folder is
generated.

## How to use this folder

- One file per topic, for example `github-rate-limits.md` or `repository-renames.md`.
- Write when something real happens: a bug, a design choice, a surprise. Date each entry.
- For a difficult feature, answer:
  1. What problem did I encounter?
  2. What was my initial approach?
  3. Why did it fail or become insufficient?
  4. What alternatives did I consider?
  5. What did I implement?
  6. How did I verify the solution?

## Topics to cover by the end (Phase 17 of the checklist)

- [ ] Why Java and Spring Boot
- [ ] Why PostgreSQL
- [ ] Why a modular monolith
- [ ] Why the frontend never talks to GitHub directly
- [ ] Why caching, and why the sync bypasses the cache
- [ ] How GitHub's rate limits work
- [ ] How pagination works
- [ ] How bot reviews are identified
- [ ] How median latency and P90 are calculated
- [ ] How PRs that never get reviewed are handled
- [ ] How duplicate PR records are prevented
- [ ] How repository renames are handled
- [ ] How overlapping syncs are prevented
- [ ] How partial failures are handled
- [ ] How stale snapshots are kept from misleading people
- [ ] How database queries are optimised
- [ ] How external API failures are tested
- [ ] How GitHub tokens are secured
- [ ] How I'd scale DevPulse to 10,000 repositories
- [ ] What I'd change for 100,000 users
- [ ] What technical debt remains
- [ ] What I'd redesign if starting again

Real material already exists for several of these: the rename bug (`facebook/react` became
`react/react` and the history detached), the old closed PRs that were inserted and purged every
hour, and the repository list that broke whenever GitHub was down. Start there.
