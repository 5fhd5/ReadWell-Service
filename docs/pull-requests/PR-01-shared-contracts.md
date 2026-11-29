# PR #1: Shared API contracts and validation

## Branch

`feature/shared-contracts` -> `main`

## Summary

- Added serializable book, request, response, activity, health, and error DTOs.
- Added shared field validation and reading-state rules.
- Added protocol/serialization tests.

## Review focus

- Does the shared model represent API needs without persistence leakage?
- Are validation bounds and error fields suitable for CLI and REST callers?
- Are lifecycle rules deterministic?

## Acceptance

- Shared module tests pass.
- JSON serialization and data-class contracts are covered.
- Server and CLI compile against the same DTO definitions.

## Decision

Approved and merged with `--no-ff`.

