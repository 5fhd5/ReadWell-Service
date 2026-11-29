# Contributing

1. Select an issue from the project board and assign one owner.
2. Branch from `main` using `feature/<task-id>-<summary>`.
3. Keep the REST schema, validation, and CLI changes in the same review when
   they form one contract change.
4. Run `./gradlew clean check releaseArtifacts` before opening a pull request.
5. Open a pull request using the repository template and link the board issue.
6. Require one approval, resolved discussions, and a green `quality-gate`.
7. Merge with a merge commit and move the issue to `Done`.

Do not commit databases, build caches, logs, secrets, or environment files.
