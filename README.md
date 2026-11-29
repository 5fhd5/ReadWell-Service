# ReadWell Service

ReadWell Service is a service-oriented Kotlin implementation of a personal
reading-list manager. A Ktor REST API owns validation and persistence, while a
Picocli command-line application consumes that API through shared serializable
contracts.

The repository is structured for a team workflow: protected `main`, reviewed
feature branches, a project-board task register, a quality-gated CI pipeline,
tag-based releases, and reproducible performance evidence.

## Modules

| Module | Responsibility |
|---|---|
| `shared` | Serializable DTOs, validation, error contract, and reading-state rules used by server and client |
| `server` | Ktor API, service layer, OpenAPI document, SQLite repository, HikariCP pooling |
| `cli` | Picocli commands and Ktor HTTP client with graceful service-unavailable handling |

## REST API

Runnable endpoints:

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Service and database health |
| `GET` | `/api/v1/books` | List books with optional status, priority, and sort |
| `POST` | `/api/v1/books` | Create a validated book |
| `GET` | `/api/v1/books/search?q=` | Search title, author, and tags |
| `GET` | `/api/v1/books/{id}` | Get one book |
| `DELETE` | `/api/v1/books/{id}` | Remove a book |
| `POST` | `/api/v1/books/{id}/progress` | Record reading progress |
| `POST` | `/api/v1/books/{id}/status` | Change reading status and rating |
| `GET` | `/api/v1/history` | Recent activity |
| `GET` | `/api/v1/statistics` | Aggregate reading statistics |

The server publishes its OpenAPI 3.1 contract at `/openapi.yaml`; `/docs`
provides Swagger UI.

Successful responses are typed JSON DTOs. Failures use a consistent shape:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Title cannot be blank.",
  "details": {
    "title": "Title cannot be blank."
  },
  "requestId": "bc8d1bf4-ea62-45cd-93e0-b376f8359f28"
}
```

## Quick start

Requirements: JDK 21+ and no machine-wide Gradle installation.

```powershell
.\gradlew.bat clean check releaseArtifacts
java -jar build\release\readwell-server-1.0.0-all.jar --db=build\local.db
```

In a second terminal:

```powershell
$cli = "build\release\readwell-cli-1.0.0-all.jar"
java -jar $cli health
java -jar $cli add --title "Dune" --author "Frank Herbert" --year 1965 `
  --pages 412 --priority HIGH --tag classic
java -jar $cli list
java -jar $cli status <ID> --set READING
java -jar $cli progress <ID> --pages 120
java -jar $cli status <ID> --set FINISHED --rating 5
java -jar $cli stats
```

Override the service URL with `--server http://host:port`.

### Graceful outage behavior

When the service cannot be reached, the CLI prints an actionable message and
returns exit code `8`:

```text
Error: http://localhost:8080 is unavailable. Start the ReadWell server or check --server.
```

API failures retain the HTTP status category and request ID, but do not expose a
stack trace to the user.

## Persistence

SQLite is the persistence layer. The schema contains:

- `books`: canonical book, progress, status, rating, and timestamps;
- `book_tags`: normalized many-to-many-like tag relation with cascading delete;
- `activity`: append-only operational history;
- indexes for status/priority, recent updates, and activity ordering.

Book writes and their matching activity event occur inside one transaction.
HikariCP manages connections and SQLite foreign keys are enabled for every
connection.

## Testing and quality gates

Run:

```bash
./gradlew clean check releaseArtifacts
```

The suite includes:

- shared validation and reading-rule unit tests;
- SQLite repository integration tests, including close/reopen persistence;
- Ktor `testApplication` API contract tests for successful and error responses;
- CLI parser and execution tests through a fake gateway;
- Ktor MockEngine tests for success, HTTP-error, and transport-failure paths.

JaCoCo generates HTML/XML reports and enforces a minimum line ratio of 65% in
each module. Detekt analysis is part of `check`. Kotlin warnings are treated as
errors.

| Module | Line coverage | Branch coverage |
|---|---:|---:|
| `shared` | 88.82% | 40.52% |
| `server` | 89.72% | 54.88% |
| `cli` | 77.50% | 51.47% |

## CI/CD and releases

`.github/workflows/ci.yml` runs on pull requests, pushes to `main`, and version
tags. The `quality-gate` job:

1. Builds and tests the complete project.
2. Runs Detekt and JaCoCo verification.
3. Builds the executable server and CLI jars.
4. Uploads quality reports and versioned artifacts.

For tags matching `v*`, a dependent release job calls:

```bash
gh release create "$TAG" release/* --generate-notes --verify-tag
```

This produces a GitHub release whose notes are generated from Git history and
whose assets are the executable jars plus `SHA256SUMS`.

The current local release is `v1.0.0`. See `release-notes/v1.0.0.md` and
`CHANGELOG.md`.

### Branch protection

After repository creation, run:

```powershell
.\scripts\configure-branch-protection.ps1 -Owner <owner> -Repository <repo>
```

The policy requires:

- one approving review;
- stale-review dismissal;
- approval of the latest push;
- the `quality-gate` status check;
- resolved conversations;
- no force pushes and no branch deletion.

## Performance

`scripts/benchmark.ps1` compares the initial N+1 tag-loading strategy with the
production batched implementation. On 200 books, 80 requests, and eight-way
concurrency:

| Strategy | Mean | p50 | p95 | Maximum |
|---|---:|---:|---:|---:|
| Per-book tags | 72.29 ms | 66.88 ms | 119.67 ms | 158.34 ms |
| Batched tags | 6.22 ms | 5.46 ms | 8.21 ms | 23.62 ms |

The batched strategy reduced p95 latency by **93.14%**. Full interpretation is
in `docs/PERFORMANCE.md`.

## Docker

```bash
./gradlew releaseArtifacts
docker compose up --build
```

The SQLite database is stored in the `readwell-data` volume.

## Team process

Team tasks, accountable owners, board status, and acceptance evidence are
registered in `docs/PROJECT_BOARD.md`. Contribution names are placeholders until
the team substitutes member details.

The intended workflow is documented in `CONTRIBUTING.md`:

```text
issue -> feature branch -> pull request -> quality-gate + review -> main
main at version tag -> release job -> GitHub release artifacts
```

The demonstration sequence is in `docs/DEMO.md`, and requirement mapping is in
`docs/REQUIREMENTS_TRACEABILITY.md`.

