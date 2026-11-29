# PR #3: Remote command-line client

## Branch

`feature/cli-client` -> `main`

## Summary

- Added Picocli commands for the published REST endpoints.
- Added a gateway abstraction and Ktor CIO implementation.
- Added graceful unavailable-service and API-error handling.
- Added CLI execution and MockEngine tests.

## Review focus

- Are service failures actionable and free of stack traces?
- Are API error codes and request IDs preserved?
- Does the CLI reuse the shared contract?

## Acceptance

- CLI commands run against the packaged server.
- MockEngine tests cover success, HTTP failure, and transport failure.
- Client code and parser paths pass coverage gates.

## Decision

Approved and merged with `--no-ff`.

