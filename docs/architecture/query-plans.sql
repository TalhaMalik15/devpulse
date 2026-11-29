-- Reproduces docs/architecture/query-plans.md.
--
-- Run against a SCRATCH database that has DevPulse's migrations applied (for example, start the
-- app once against an empty database, or `docker compose up -d db` plus one app start), never
-- against data you care about: it inserts a year of synthetic data.
--
--   psql -h localhost -p 5433 -U devpulse -d devpulse -f docs/architecture/query-plans.sql

-- 25 repositories in total (the 3 seeded ones plus 22 synthetic)
INSERT INTO tracked_repository (owner, name, full_name_key, tracked_at)
SELECT 'org' || g, 'repo' || g, 'org' || g || '/repo' || g, now() FROM generate_series(1, 22) g;

-- A year of hourly snapshots for each
INSERT INTO repository_snapshot (repository_id, captured_at, stars, open_issues, stale_issues, open_pull_requests,
    draft_pull_requests, pull_requests_waiting_for_review, stale_pull_requests, truncated, snapshot_hour)
SELECT r.id, ts, 1, 0, 0, 0, 0, 0, 0, FALSE, FLOOR(EXTRACT(EPOCH FROM ts) / 3600)::BIGINT
FROM tracked_repository r, generate_series(now() - INTERVAL '365 days', now(), INTERVAL '1 hour') ts;

-- 2,000 pull requests each, two thirds of them reviewed
INSERT INTO pull_request (repository_id, pr_number, created_at, draft, state,
    seconds_to_first_review, first_review_at, reviews_checked_at)
SELECT r.id, g, now() - (g % 365) * INTERVAL '1 day', FALSE, 'OPEN',
       CASE WHEN g % 3 = 0 THEN NULL ELSE g * 60 END,
       CASE WHEN g % 3 = 0 THEN NULL ELSE now() END, now()
FROM tracked_repository r, generate_series(1, 2000) g;

ANALYZE;

\echo '== history'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT captured_at, stars FROM repository_snapshot
WHERE repository_id = 1 AND captured_at >= now() - INTERVAL '30 days' ORDER BY captured_at;

\echo '== latest'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT captured_at FROM repository_snapshot WHERE repository_id = 1 ORDER BY captured_at DESC LIMIT 1;

\echo '== review aggregates'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT COUNT(*), AVG(seconds_to_first_review),
       PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY seconds_to_first_review),
       PERCENTILE_CONT(0.9) WITHIN GROUP (ORDER BY seconds_to_first_review)
FROM pull_request WHERE repository_id = 1 AND created_at >= now() - INTERVAL '30 days';

\echo '== retention'
BEGIN;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
DELETE FROM repository_snapshot WHERE captured_at < now() - INTERVAL '365 days';
ROLLBACK;
