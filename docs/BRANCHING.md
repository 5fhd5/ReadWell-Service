# Branching and review model

`main` is protected and always represents a release-quality state. Work is
performed on short-lived branches and merged through reviewed pull requests.

| Branch | Scope | Pull request |
|---|---|---|
| `feature/shared-contracts` | Shared DTOs and validation | #1 |
| `feature/api-persistence` | Ktor API and SQLite | #2 |
| `feature/cli-client` | CLI and remote client | #3 |
| `feature/ci-release` | CI/CD, release, project board, report | #4 |

The merge strategy is a merge commit, preserving the feature boundary. Each PR
requires:

1. Green `quality-gate`.
2. One approving review.
3. Approval of the latest pushed commit.
4. Every review conversation resolved.
5. No force pushes or branch deletion.

Run `scripts/configure-branch-protection.ps1` after creating the GitHub
repository. The review records included in `docs/pull-requests/` document scope,
risk, acceptance evidence, and decision for the submitted history.

Conventional commit prefixes (`feat`, `fix`, `test`, `docs`, `chore`) keep the
history readable and support generated release notes.

