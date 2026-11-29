# Assignment 2 demonstration plan

Target duration: 12–15 minutes, including questions.

## 0:00–1:30 — Repository and team process

Show:

- `main` protection configuration script and successful required check.
- Project board tasks with owner and status columns.
- Recent pull requests and a review approval.
- Commit and branch history.

Talking point: every merge requires the `quality-gate` status and one approval.

## 1:30–3:00 — Service architecture

Open `README.md` and the report architecture section. Trace one request:

```text
CLI -> Ktor route -> BookService -> BookRepository -> SQLite
                 \-> shared validation and error contract
```

Point out that the CLI and server consume the same serializable Kotlin DTOs.

## 3:00–5:00 — API and persistence

Start the packaged server:

```bash
java -jar build/release/readwell-server-1.0.0-all.jar \
  --host=127.0.0.1 --port=8080 --db=build/demo.db
```

Show `/health`, `/openapi.yaml`, and `/docs`. Create a book with the CLI, change
it to `READING`, record progress, finish it with a rating, and restart the
server to show persisted state.

## 5:00–6:30 — Validation and graceful CLI failure

Submit an invalid create request and show the defined `VALIDATION_ERROR` shape.
Repeat a duplicate title to show `DUPLICATE_BOOK`.

Stop the server, then run:

```bash
java -jar build/release/readwell-cli-1.0.0-all.jar health
```

Show exit code 8 and the actionable unavailable-service message without a stack
trace.

## 6:30–8:00 — Tests and quality gate

```bash
./gradlew clean check
```

Open module test reports, JaCoCo HTML reports, and Detekt reports. Explain the
unit, SQLite integration, Ktor API contract, CLI parser, and MockEngine client
tests.

## 8:00–9:00 — Performance evidence

Open `docs/PERFORMANCE.md`. Explain the N+1 baseline and batched implementation:

- per-book p95: 119.67 ms;
- batched p95: 8.21 ms;
- reduction: 93.14%.

## 9:00–11:00 — Live change from commit to release

Use a prepared small change, such as adding a new activity message:

```bash
git switch -c demo/release-description
# make the change
./gradlew clean check releaseArtifacts
git add .
git commit -m "feat(activity): improve completion description"
git push -u origin demo/release-description
```

Open a pull request, show the green `quality-gate`, obtain/display approval, and
merge. Then:

```bash
git switch main
git pull
git tag v1.0.1
git push origin v1.0.1
```

Show the tag workflow producing a GitHub release with generated notes and
executable jars.

## 11:00–12:00 — Reflection

Discuss the trade-off between a single SQLite file and horizontal scaling, the
explicit shared contract, the operational simplicity of a tagged executable
jar, and why a future multi-instance deployment would require a server database.

## Questions

Keep the architecture diagram, OpenAPI contract, benchmark result, and CI run
open for quick reference.
