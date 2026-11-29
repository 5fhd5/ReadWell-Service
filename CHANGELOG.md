# Changelog

All notable changes are grouped by release. Versions follow Semantic
Versioning; commit messages follow Conventional Commits.

## [1.0.0] - 2026-11-29

### Added

- Shared Kotlin REST contracts and validation for books, activity, health, and
  statistics.
- Ktor REST service with nine endpoint operations, OpenAPI documentation, and
  consistent `ApiError` responses.
- SQLite persistence using HikariCP, transactional writes, tag storage, search,
  filtering, history, and aggregate statistics.
- Picocli client consuming the REST API with clear handling for unavailable
  services and API errors.
- Unit, SQLite integration, API contract, CLI parser, and remote-client tests.
- Gradle quality gate with Detekt and module-level JaCoCo thresholds.
- Tag-triggered release workflow producing versioned executable jars and
  release notes generated from Git history.
- Branch-protection automation, project-board task register, Docker packaging,
  ten-minute demo plan, and performance comparison.

### Changed

- List responses now use one batched tag query instead of an N+1 per-book query.
  The measured p95 latency was reduced by 93.14% on the benchmark dataset.

