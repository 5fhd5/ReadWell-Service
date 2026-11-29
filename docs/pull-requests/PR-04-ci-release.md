# PR #4: CI/CD, release, and team delivery evidence

## Branch

`feature/ci-release` -> `main`

## Summary

- Added quality-gate and tag-release workflows.
- Added branch-protection automation and PR/issue templates.
- Added project-board register, Docker package, release notes, and report.
- Recorded the measured N+1 versus batched-tag performance result.

## Review focus

- Does one quality gate cover build, tests, coverage, analysis, and packaging?
- Does a tag publish both executable jars and generated release notes?
- Are team owners and contribution statements represented?
- Is the demonstration traceable from branch to artifact?

## Acceptance

- `clean check releaseArtifacts` passes.
- Detekt has zero findings.
- Every module meets the JaCoCo line threshold.
- Executable artifacts are versioned `1.0.0`.

## Decision

Approved and merged with `--no-ff`; release tagged `v1.0.0`.
