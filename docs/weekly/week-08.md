# Week 8 — Release and Deployment

## Goal

Produce a reproducible Productivity OS release with application
packaging, automated verification, deployment documentation, and a
recorded demonstration.

## Starting baseline

| Item | State |
|---|---|
| Application source | Commit `5c1bfc7` |
| Documentation | Commit `2320ed1` |
| Maven verification | Passed |
| PostgreSQL Compose service | Implemented |
| Nexus dashboard | Implemented and manually confirmed |
| External MCP invocation | Manually confirmed |
| RRF ranking | Manually confirmed |
| ONNX ranking | Manually confirmed |
| Application container | Planned |
| Full application Compose | Planned |
| GitHub Actions | Planned |
| Release deployment | Planned |
| Release screenshots | Planned |

## Recorded Maven verification

Command

```powershell
.\mvnw.cmd clean verify
```

The successful run used the explicit LangChain4j Spring HTTP client
factory selection described in the root README.

| Phase | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| Surefire | 289 | 0 | 0 | 13 |
| Failsafe | 2 | 0 | 0 | 0 |

Result `BUILD SUCCESS`.

Completed on 30 December 2026 at 00:23 IST.

Build time was 2 minutes 12 seconds.

Failsafe executed

- `PgVectorDocumentSearchIT`
- `PgVectorKeywordSearchIT`

The default run skipped 13 tests. Some model-dependent tests are opt-in.

## Local demonstration

The following workflows were manually confirmed

- Dashboard statistics and task CRUD
- Task assistant
- Document upload and Q&A
- Streaming responses and citations
- External MCP invocation with `get_current_time`
- RRF ranking
- Local ONNX ranking

## Day 1 — Application image

- Add a multi-stage Dockerfile.
- Build the Spring Boot application image.
- Start the packaged application.
- Confirm the browser dashboard loads.

## Day 2 — Compose

- Run the application with PostgreSQL and pgvector.
- Connect the application to the local Ollama runtime.
- Verify database persistence across container restarts.
- Demonstrate task management and document retrieval.

## Day 3 — Continuous integration

- Add a GitHub Actions Maven workflow.
- Run verification on pushes and pull requests.
- Record the workflow result.

## Day 4 — Public deployment trial

Evaluate Render Docker hosting with Supabase PostgreSQL.

The public trial targets the task dashboard and application API.

The hosted application requires a reachable model runtime for AI
features. A laptop's localhost address is unavailable from the hosted
application.

The full local demonstration remains the reference for the complete
AI workflow.

## Day 5 — Runtime observations

- Review application metrics.
- Record representative request timings.
- Observe streaming completion and model-unavailable behavior.
- Record measured results.

## Day 6 — Demonstration

- Capture dashboard screenshots.
- Demonstrate task management.
- Demonstrate the task assistant.
- Upload a document and ask a question.
- Demonstrate streaming and citations.
- Demonstrate the external MCP time tool.
- Record the complete local workflow.

## Day 7 — Release publication

- Update the README with actual deployment results.
- Add screenshots and the demonstration link.
- Record the final CI and deployment results.
- Publish the release tag after verification.

## Release decision

Local Maven verification and the reported application demonstrations
passed.

Container packaging, CI, deployment, and the release demonstration remain
tracked as Week 8 work until their results are recorded.