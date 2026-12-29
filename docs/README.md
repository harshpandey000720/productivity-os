# Productivity OS Documentation

This directory records the architecture, implementation decisions, and
weekly engineering progress of Productivity OS.

## Foundation

- [Spring Boot foundation](weekly/foundation.md)

## Architecture

- [System overview](architecture/system-overview.md)
- [Document Q&A and RAG](architecture/document-qa-rag.md)
- [MCP integration](architecture/mcp.md)

## Engineering logs

| Week | Topic |
|---|---|
| [Week 1](weekly/week-01.md) | PostgreSQL, Flyway, and project foundation |
| [Week 2](weekly/week-02.md) | AI gateway and model reliability |
| [Week 3](weekly/week-03.md) | Hybrid RAG and retrieval evaluation |
| [Week 4](weekly/week-04.md) | Task assistant and action proposals |
| [Week 5](weekly/week-05.md) | MCP server and client integration |
| [Week 6](weekly/week-06.md) | Streaming, dashboard, and observability |
| [Week 7](weekly/week-07.md) | Application hardening history |
| [Week 8](weekly/week-08.md) | Container packaging and release plan |

## Evidence conventions

- Implemented means the relevant code exists.
- Test verified means a recorded test execution passed.
- Manually confirmed means a local application flow was observed.
- Planned means the work remains scheduled.

Historical test counts describe their original runs. The latest recorded
Maven verification is in the Week 8 release log.

## Verification baseline

The documentation baseline is commit `5c1bfc7`.

The Maven verification completed on 30 December 2026 with
`BUILD SUCCESS`.

Surefire reported 289 tests with 13 skipped. Failsafe reported two
integration tests with none skipped. Both phases reported zero failures
and zero errors.