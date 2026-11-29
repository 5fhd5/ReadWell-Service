# Performance evidence and interpretation

## Question

Does loading tags for each book in a separate SQLite query create measurable
latency for the list endpoint, and does one batched query materially improve
tail latency under concurrent reads?

## Method

The benchmark used the packaged `readwell-server-1.0.0-all.jar` and the
repository script `scripts/benchmark.ps1`.

- Dataset: 200 books, two tags per book.
- Endpoint: `GET /api/v1/books`.
- Traffic: 80 measured requests, eight-way concurrency, after five warm-up
  requests.
- Baseline mode: `--tag-loading=per-book` executes one tag query per returned
  book.
- Optimized mode: `--tag-loading=batch` retrieves all tags for the result set in
  one `IN (...)` query.
- Measurements: client-observed request latency from a local process.
- Date: 2026-11-29.

The comparison mode is intentionally retained so the optimization can be
reproduced. Production defaults to `batch`.

## Results

| Tag-loading strategy | Mean | p50 | p95 | Maximum |
|---|---:|---:|---:|---:|
| Per-book query (baseline) | 72.29 ms | 66.88 ms | 119.67 ms | 158.34 ms |
| Batched query (optimized) | 6.22 ms | 5.46 ms | 8.21 ms | 23.62 ms |

The optimized path reduced p95 latency by **93.14%**. The improvement is much
larger at p95 than at the mean because per-book loading amplifies connection and
statement scheduling under concurrency.

## Interpretation

The baseline generated 200 additional tag queries for every list request. This
is an N+1 query pattern: one query for books plus N queries for related tags.
At low concurrency, local SQLite masks part of the cost. At eight concurrent
clients, the repeated statement and pool overhead becomes visible in the tail
of the distribution.

The batched implementation executes one book query and one tag query. It also
keeps the response shape unchanged, so the optimization is internal to
persistence and does not alter the REST contract or CLI.

## Decision

The production default is batched tag loading. The per-book path remains behind
an explicit server option solely to support reproducible before/after
measurement.

Future larger datasets should next be tested for search-index needs. SQLite
`LIKE '%term%'` search does not benefit from a standard B-tree prefix index, so
an FTS5 table may be justified once a representative dataset shows search tail
latency becoming material.

## Reproduction

```powershell
.\scripts\benchmark.ps1 -BookCount 200 -Iterations 80 -Concurrency 8
```

Raw output is written to `build/benchmark/results.json`.

