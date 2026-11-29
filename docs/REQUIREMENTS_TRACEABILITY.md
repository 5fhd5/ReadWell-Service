# Assignment 2 traceability

| Requirement | Evidence |
|---|---|
| Team repository, protected main, mandatory review | `.github/pull_request_template.md`, `scripts/configure-branch-protection.ps1`, documented PR history |
| Project board with tasks, owners, status | `docs/PROJECT_BOARD.md`, `.github/ISSUE_TEMPLATE/task.yml` |
| REST API with documented endpoints | Ktor routes in `server/src/main/kotlin/io/github/readwell/server/ApiRoutes.kt`, OpenAPI in `server/src/main/resources/openapi.yaml` |
| Request validation and defined errors | Shared validation, API error schema, status mapping, API tests |
| Appropriate persistence | Transactional SQLite repository, schema indexes, HikariCP pooling, integration tests |
| CLI consumes API and shares model | `cli` module depends on `shared`; remote gateway and testable `ReadWellGateway` abstraction |
| Graceful service-unavailable behavior | CLI exit code 8 with actionable message; MockEngine outage test |
| Unit/integration/persistence/API contract tests | Tests in all three modules, Ktor test host, SQLite integration tests |
| CI/CD build/test/analyse every push | `.github/workflows/ci.yml`, `quality-gate` job |
| Block merges when quality gate fails | Required `quality-gate` status through branch-protection script |
| Artefact published on tag | `releaseArtifacts` task, tag job, GitHub release with generated notes |
| Versioned release | `v1.0.0` tag, `CHANGELOG.md`, `release-notes/v1.0.0.md`, executable jars |
| Profiling evidence and interpretation | `docs/PERFORMANCE.md`, `scripts/benchmark.ps1`, `build/benchmark/results.json` |
| Final report | `Assignment2_Report.md` |
| Demonstration | `docs/DEMO.md` |

