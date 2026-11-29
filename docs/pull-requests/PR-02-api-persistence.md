# PR #2: Ktor API and SQLite persistence

## Branch

`feature/api-persistence` -> `main`

## Summary

- Added transactional SQLite repository and schema indexes.
- Added Ktor routes, OpenAPI 3.1 contract, health endpoint, and error mapping.
- Added persistence integration and API contract tests.

## Review focus

- Are writes and activity events committed atomically?
- Are HTTP errors consistent and non-leaking?
- Does the OpenAPI contract match tested behavior?
- Is the N+1 tag-loading comparison controlled?

## Acceptance

- Repository tests pass across database reopen.
- Ktor test host verifies success and error paths.
- OpenAPI document is served at `/openapi.yaml`.

## Decision

Approved and merged with `--no-ff`.

