# ReadWell Service

## Assignment 2 Team Report

| Report item | Details |
|---|---|
| Course / Module | [COURSE CODE AND TITLE] |
| Assignment | Assignment 2 — Team Service-Oriented Application |
| Team | [TEAM NAME] |
| Member 1 | [NAME] — [STUDENT ID] |
| Member 2 | [NAME] — [STUDENT ID] |
| Member 3 | [NAME] — [STUDENT ID] |
| Member 4 (if applicable) | [NAME] — [STUDENT ID] |
| Submission date | [DATE] |
| Repository | [GITHUB REPOSITORY URL] |
| Release | `v1.0.0` |

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Introduction](#2-introduction)
3. [Architecture and Design](#3-architecture-and-design)
4. [Toolchain Decisions and Justification](#4-toolchain-decisions-and-justification)
5. [Testing, Analysis, and Results](#5-testing-analysis-and-results)
6. [Performance Evaluation](#6-performance-evaluation)
7. [Team Process and Contributions](#7-team-process-and-contributions)
8. [Reflection](#8-reflection)
9. [Demonstration](#9-demonstration)

---

## 1. Executive Summary

ReadWell Service is a Kotlin service-oriented reading-list manager. The system
consists of a Ktor REST API, a SQLite persistence layer, a Picocli command-line
client, and a shared contract module used by both sides. It was delivered
through a multi-module Gradle build, an automated quality pipeline, a protected
trunk workflow, and a versioned release.

The final implementation provides validated REST endpoints, OpenAPI
documentation, transactional persistence, defined API errors, shared domain
contracts, and graceful CLI handling when the service is unavailable. Automated
tests cover domain validation, SQLite integration, API contract behavior, CLI
arguments and execution, and remote-client failure paths.

Performance evidence identified a measurable N+1 persistence problem. The
baseline per-book tag-loading approach produced a p95 list latency of 119.67 ms
for 200 books under eight-way concurrency. Replacing it with a batched tag query
reduced p95 latency to 8.21 ms, a 93.14% improvement, without changing the
external API.

## 2. Introduction

### 2.1 Problem

Personal reading lists contain information that is simple to model but useful
to query: title, author, priority, tags, reading status, progress, rating, and
recent activity. A monolithic local tool meets the basic need, but a
service-oriented design offers an opportunity to demonstrate a shared contract,
an independently usable client, persistent API state, and deployment through a
pipeline.

The task therefore required more than CRUD functionality. It required the team
to define an API contract, validate requests consistently, choose appropriate
storage, test integration boundaries, automate delivery, operate a release, and
use measured evidence to improve the implementation.

### 2.2 Scope

The completed system supports:

- creating and retrieving books;
- ordering and filtering by priority, title, recency, and status;
- searching title, author, and tag values;
- moving books through a controlled reading lifecycle;
- recording progress and a final rating;
- viewing recent activity and aggregate statistics;
- removing books;
- checking API and database health;
- publishing API documentation through OpenAPI.

The system is intended for a small deployment. SQLite was selected because it
is operationally simple, durable, transactional, and sufficient for a
single-instance educational service. The design identifies the changes required
for a future multi-instance deployment.

## 3. Architecture and Design

### 3.1 Layered Structure

```text
+----------------------------+
| Picocli CLI                |
| commands + remote gateway  |
+-------------+--------------+
              |
              | shared serializable DTOs
              v
+----------------------------+
| Ktor REST API              |
| routes + status mapping    |
+-------------+--------------+
              |
              v
+----------------------------+
| BookService                |
| validation + lifecycle     |
+-------------+--------------+
              |
              v
+----------------------------+
| BookRepository             |
| SQLite + transactions      |
+----------------------------+
```

The Gradle project contains three modules:

- **shared:** `BookDto`, API request/response DTOs, error DTOs, validation, and
  status-transition rules.
- **server:** Ktor application, REST routes, OpenAPI document, service layer,
  SQLite repository, and connection pool.
- **cli:** Picocli sub-commands and a synchronous gateway abstraction over the
  Ktor client.

The shared module prevents contract drift. If a DTO field or enum changes, both
the server and client compile against the changed definition.

### 3.2 REST Contract

The API is versioned under `/api/v1`. The book resource supports listing,
creation, search, retrieval, deletion, progress updates, and status changes.
Activity and statistics are read-only resources.

OpenAPI 3.1 documentation is packaged into the server and served at
`/openapi.yaml`. Swagger UI is available at `/docs`. The specification defines
request constraints, response schemas, status codes, and the common error
model.

The error DTO contains an application error code, human-readable message,
optional field details, and a request identifier:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Page count must be between 1 and 20000.",
  "details": {
    "totalPages": "Page count must be between 1 and 20000."
  },
  "requestId": "..."
}
```

### 3.3 Validation and State Rules

Validation is shared so the CLI can reject obvious errors locally while the
server remains authoritative. The server validates:

- non-empty and bounded title and author values;
- absence of control characters;
- plausible publication years;
- page counts from 1 to 20,000;
- progress within the book length;
- ratings from 1 to 5;
- a maximum of eight normalized tags.

The service enforces the reading lifecycle:

```text
TO_READ -> READING -> FINISHED
    |          |
    +-> FINISHED
READING <-> TO_READ
FINISHED -> READING
```

A rating is accepted only when the target state is `FINISHED`.

### 3.4 Persistence

SQLite stores books, tags, and activity in normalized tables:

- `books(id, title, author, publication_year, total_pages, priority, status,
  progress_pages, rating, added_at, updated_at)`;
- `book_tags(book_id, tag)` with a composite key and cascading delete;
- `activity(id, occurred_at, kind, book_id, detail)`.

HikariCP maintains a bounded connection pool. Foreign-key enforcement is enabled
for every connection. Create, update, and delete operations update the matching
activity record in the same transaction.

Status/priority, recent-update, and activity-order indexes support the primary
query patterns. Tag retrieval for a list response uses one batched query rather
than N per-book queries.

### 3.5 Client Degradation

The CLI depends on a `ReadWellGateway` abstraction. The production
implementation uses the Ktor CIO client. If the server cannot be reached, the
CLI writes a concise actionable message and exits with code 8. HTTP contract
errors preserve the server code, message, and request ID.

This design avoids stack traces for expected operational failures and makes the
network boundary independently testable with Ktor MockEngine.

## 4. Toolchain Decisions and Justification

### 4.1 Kotlin and Gradle

Kotlin 2.2.0 provides a strongly typed, concise implementation and native
serialization support. The committed Gradle 8.14.3 wrapper removes reliance on
a machine-wide Gradle installation and pins a distribution checksum.

Dependency locking and exact versions protect reproducibility. The JVM toolchain
targets Java 21 bytecode so that a newer build host does not silently raise the
runtime requirement.

### 4.2 Ktor

Ktor was chosen over Spring Boot because the service has a small HTTP surface
and the team wanted a transparent, lightweight server and client stack. Ktor
provides:

- Netty server integration;
- kotlinx.serialization negotiation;
- status-page exception mapping;
- call logging;
- a test host for contract testing;
- a CIO HTTP client for the CLI.

The trade-off is greater responsibility for explicit plugin and route
configuration compared with Spring Boot auto-configuration.

### 4.3 SQLite and HikariCP

SQLite provides a transactional, file-based database without infrastructure to
operate. HikariCP standardizes connection acquisition, pooling, timeouts, and
cleanup. The database file can be mounted as a Docker volume.

This choice is appropriate for the expected single-instance application. It is
not appropriate for multiple concurrently writing service replicas; that would
require PostgreSQL or another server database.

### 4.4 Shared kotlinx.serialization Contracts

The server and client use the same `@Serializable` DTOs. This makes enum values,
field defaults, and error structures compile-time concerns rather than manually
synchronized documentation.

### 4.5 Detekt and JaCoCo

Detekt checks complexity, naming, size, and common Kotlin defects. JaCoCo
produces HTML/XML reports and enforces a 65% minimum line ratio per module.
Generated serialization implementation classes are excluded from coverage
because their behavior is exercised through contract serialization tests rather
than handwritten logic.

## 5. Testing, Analysis, and Results

### 5.1 Automated Tests

The repository contains 24 automated tests across six suites:

- shared request validation and lifecycle rules;
- full shared contract access and serialization;
- SQLite create/read/update/delete and persistence after reopen;
- filtering, sorting, search, activity, and statistics integration;
- Ktor health, OpenAPI, create, list, search, lifecycle, validation, conflict,
  malformed request, delete, not-found, and statistics contract paths;
- CLI parser, command execution, validation, removal confirmation, and outage;
- remote client success decoding, HTTP-error mapping, and transport failure.

`[INSERT SCREENSHOT OF GRADLE TEST SUMMARY HERE]`

### 5.2 Quality Gate

The command below must pass:

```bash
./gradlew clean check releaseArtifacts
```

The final result is:

- 24 tests passed;
- zero failed/skipped tests;
- all module JaCoCo line thresholds passed;
- final Detekt findings: zero;
- both executable jars built.

| Module | Line coverage | Branch coverage |
|---|---:|---:|
| `shared` | 88.82% | 40.52% |
| `server` | 89.72% | 54.88% |
| `cli` | 77.50% | 51.47% |

`[INSERT SCREENSHOT OF CLEAN CHECK HERE]`

### 5.3 API Contract Evidence

The Ktor test host exercises the real routing and serialization plugins against
a temporary SQLite database. This verifies status codes, response DTOs, shared
enum values, validation errors, and persistence behavior rather than only
calling domain methods.

`[INSERT SCREENSHOT OF API TEST REPORT HERE]`

### 5.4 Persistence Evidence

Integration tests create a real SQLite file, mutate it through the repository,
close the database, reopen it, and assert that the state survives. They also
verify combined book-tag-activity transactions and per-book/batched tag modes.

`[INSERT SCREENSHOT OF JACOCO REPORT HERE]`

## 6. Performance Evaluation

### 6.1 Method

The packaged server was seeded with 200 books, each having two tags. The
`GET /api/v1/books` endpoint received 80 measured requests with eight-way
concurrency after five warm-up requests. The same dataset and endpoint were
measured with:

1. the initial per-book tag-query behavior; and
2. the production batched tag query.

### 6.2 Results

| Strategy | Mean | p50 | p95 | Maximum |
|---|---:|---:|---:|---:|
| Per-book query | 72.29 ms | 66.88 ms | 119.67 ms | 158.34 ms |
| Batched query | 6.22 ms | 5.46 ms | 8.21 ms | 23.62 ms |

Batched tag loading reduced p95 latency by **93.14%**.

### 6.3 Interpretation and Change

The initial implementation exhibited an N+1 query pattern. One query loaded the
books, and an additional query loaded tags for each book. At low load, SQLite
masked much of the overhead. At eight concurrent clients, repeated statement
and connection scheduling produced a clear tail-latency penalty.

The team replaced the per-book path with one tag query for the complete result
set. The external API did not change. The per-book mode remains available only
as an explicit benchmark control so that the comparison can be reproduced.

`[INSERT SCREENSHOT OF PERFORMANCE RESULTS HERE]`

## 7. Team Process and Contributions

### 7.1 Project Board

The project board is represented in `docs/PROJECT_BOARD.md`. Tasks include an
accountable owner, current status, and acceptance evidence. Columns are
`Backlog`, `Ready`, `In Progress`, `Review`, and `Done`.

| ID | Workstream | Accountable member | Status |
|---|---|---|---|
| T1 | Shared contract and validation | [MEMBER A] | Done |
| T2 | SQLite persistence | [MEMBER B] | Done |
| T3 | Ktor API and OpenAPI | [MEMBER A] | Done |
| T4 | CLI client and outage behavior | [MEMBER C] | Done |
| T5 | CI/CD and branch protection | [MEMBER D or A] | Done |
| T6 | Performance evaluation | [MEMBER B] | Done |
| T7 | Release and demo | [MEMBER C] | Done |
| T8 | Report and verification | All members | Done |

`[INSERT SCREENSHOT OF PROJECT BOARD HERE]`

### 7.2 Branch and Review Workflow

`main` is protected. Every change is developed on a feature branch and merged
through a pull request requiring:

- one approving review;
- approval of the latest pushed commit;
- resolved review conversations;
- successful `quality-gate`;
- no force pushes or branch deletion.

The repository history uses feature boundaries corresponding to shared
contracts, server persistence, CLI client, and CI/release delivery.

`[INSERT SCREENSHOT OF BRANCH PROTECTION HERE]`

`[INSERT SCREENSHOT OF PULL REQUEST REVIEWS HERE]`

### 7.3 Contribution Statements

| Member | Contribution statement |
|---|---|
| [MEMBER A] | [Describe contract design, validation, Ktor routes, API tests, and review work.] |
| [MEMBER B] | [Describe SQLite schema, repository, transactions, integration tests, benchmarking, and review work.] |
| [MEMBER C] | [Describe CLI commands, HTTP gateway, failure handling, client tests, and demonstration work.] |
| [MEMBER D or A] | [Describe CI/CD, branch protection, release packaging, documentation, and review work.] |

## 8. Reflection

The most important lesson was that the pipeline changes engineering behavior,
not only delivery mechanics. A green `quality-gate` established a concrete
definition of done: compilation, unit tests, persistence integration, API
contract tests, coverage, static analysis, and packaging all had to agree.
Consequently, failures near the HTTP and database boundaries were found before
review rather than during the demonstration.

The shared contract reduced duplication but created a deliberate coupling: a
DTO change affects both modules and must be reviewed as one contract change.
This was preferable to two independently evolving models where subtle enum or
field mismatches survive compilation and appear only at runtime.

SQLite demonstrated an appropriate educational trade-off. It provided real
transactions and file persistence with almost no operational overhead, while
making the scaling boundary explicit. The benchmark also showed why performance
claims should be tied to a workload: the N+1 path appeared acceptable until
concurrency and result size exposed its database-call amplification.

Finally, branch protection and generated release notes connect source history to
the released artifact. A reviewer can trace a tagged jar to reviewed commits,
the required CI result, and the corresponding test and performance evidence.

## 9. Demonstration

The complete demonstration script is in `docs/DEMO.md`. It covers:

1. project board, protected branch, and reviewed PR;
2. architecture and shared contract;
3. live API/CLI behavior and persistence across restart;
4. validation, API errors, and graceful service outage;
5. automated tests and quality reports;
6. performance interpretation;
7. one live change from commit to green pipeline to tagged release;
8. questions.

`[INSERT SCREENSHOT OF TAGGED GITHUB RELEASE HERE]`

