# Query plans

`EXPLAIN ANALYZE` output for DevPulse's most frequent queries, so index choices are based on
measurement, not assumption. Measured on 2026-11-29 on PostgreSQL 17.11 (a cloud development container,
with everything in memory), with a realistic data volume: **25 tracked repositories, a full year of
hourly snapshots (219,025 rows) and 2,000 pull requests per repository (50,000 rows)**, after
`ANALYZE`. Re-run them after any schema or query change with [`query-plans.sql`](query-plans.sql).

## History: one repository, last 30 days

The dashboard's chart. Returns 721 rows (30 days × 24 hours + 1).

```
Index Scan using idx_snapshot_captured_at on repository_snapshot (actual time=0.009..1.988 rows=721 loops=1)
  Index Cond: (captured_at >= (now() - '30 days'::interval))
  Filter: (repository_id = 1)
  Rows Removed by Filter: 17304
  Buffers: shared hit=243
Planning:
  Buffers: shared hit=11
Planning Time: 0.117 ms
Execution Time: 2.030 ms
```

**Finding.** PostgreSQL chose the `captured_at` index and filtered out 17,304 rows from other
repositories, instead of the composite `(repository_id, captured_at)` index that matches the query
exactly. In this test data every repository has snapshots at identical times, which makes the time
index look cheaper than it is. With the time index removed, the planner uses the composite index:

```
Sort (actual time=0.758..0.804 rows=721 loops=1)
  Sort Key: captured_at
  Sort Method: quicksort  Memory: 47kB
  Buffers: shared hit=235
  ->  Bitmap Heap Scan on repository_snapshot (actual time=0.256..0.649 rows=721 loops=1)
        Recheck Cond: ((repository_id = 1) AND (captured_at >= (now() - '30 days'::interval)))
        Heap Blocks: exact=223
        Buffers: shared hit=232
        ->  Bitmap Index Scan on idx_snapshot_repository_time (actual time=0.221..0.221 rows=721 loops=1)
              Index Cond: ((repository_id = 1) AND (captured_at >= (now() - '30 days'::interval)))
              Buffers: shared hit=9
Planning:
  Buffers: shared hit=124
Planning Time: 0.369 ms
Execution Time: 0.874 ms
```

0.87 ms instead of 2.03 ms: the composite index is the better plan, but both are far below anything
a user notices. Not changed now; Milestone 14 (performance) revisits it with production-shaped data,
where snapshot times differ between repositories and the planner's estimate changes accordingly.

## Latest snapshot of a repository

Used when GitHub is unavailable, to list repositories from stored data.

```
Limit (actual time=0.012..0.012 rows=1 loops=1)
  Buffers: shared hit=4
  ->  Index Scan Backward using idx_snapshot_captured_at on repository_snapshot (actual time=0.011..0.011 rows=1 loops=1)
        Filter: (repository_id = 1)
        Rows Removed by Filter: 24
        Buffers: shared hit=4
Planning:
  Buffers: shared hit=5
Planning Time: 0.078 ms
Execution Time: 0.020 ms
```

Reads 4 buffers and stops after the first match (`Limit`), 0.02 ms.

## Review aggregates: median, P90, average over 30 days

```
Aggregate (actual time=0.204..0.204 rows=1 loops=1)
  Buffers: shared hit=73
  ->  Bitmap Heap Scan on pull_request (actual time=0.051..0.140 rows=179 loops=1)
        Recheck Cond: ((repository_id = 1) AND (created_at >= (now() - '30 days'::interval)))
        Heap Blocks: exact=60
        Buffers: shared hit=65
        ->  Bitmap Index Scan on idx_pull_request_repository_created (actual time=0.040..0.040 rows=179 loops=1)
              Index Cond: ((repository_id = 1) AND (created_at >= (now() - '30 days'::interval)))
              Buffers: shared hit=5
Planning:
  Buffers: shared hit=21
Planning Time: 0.104 ms
Execution Time: 0.222 ms
```

The composite `(repository_id, created_at)` index finds exactly the 179 pull requests in the window;
the aggregate, including both percentiles, finishes in 0.22 ms. Computing it in the database means
one row travels to Java instead of 179.

## Retention clean-up

```
Delete on repository_snapshot (actual time=0.025..0.025 rows=0 loops=1)
  Buffers: shared hit=28
  ->  Index Scan using idx_snapshot_captured_at on repository_snapshot (actual time=0.003..0.008 rows=25 loops=1)
        Index Cond: (captured_at < (now() - '365 days'::interval))
        Buffers: shared hit=3
Planning:
  Buffers: shared hit=3
Planning Time: 0.063 ms
Execution Time: 0.041 ms
```

The age index finds the expired rows directly; no full scan of the 219,025-row table.
