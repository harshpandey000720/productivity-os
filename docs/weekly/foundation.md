# Productivity OS — Spring Boot Foundation

## Purpose

The original application established the task-management backend that
later became the foundation for Nexus.

## Application structure

| Area | Responsibility |
|---|---|
| Controllers | Expose application HTTP endpoints |
| DTOs | Represent request and response data |
| Services | Implement application behavior |
| Repositories | Access persisted data through Spring Data |
| Entities | Represent users and tasks |
| Configuration | Configure application components |
| Exception handling | Translate application errors into responses |

## Initial capabilities

- User registration and login
- Task creation, retrieval, update, and deletion
- Task titles, descriptions, priorities, statuses, and deadlines
- A basic AI chat endpoint
- Service and integration tests

## Initial persistence

The original application used MySQL with Spring Data JPA. H2 was used in
the initial test configuration.

Week 1 introduced PostgreSQL, pgvector, and Flyway migrations.

The later application also added document records and vector storage.

## Evolution into Nexus

The foundation remained a Spring Boot application while the AI layer grew
into a gateway, task assistant, document retrieval pipeline, MCP
integration, and streaming dashboard.

## Current application capabilities

The evolved application includes

- Task management and dashboard statistics
- Local AI-assisted task queries
- Task action proposals
- Document ingestion and hybrid retrieval
- Configurable document ranking
- MCP tools and external client integration
- Streaming responses through Server-Sent Events

## Build

The repository includes the Maven Wrapper.

Run the ordinary test phase from the repository root.

```powershell
.\mvnw.cmd test
```

Run the complete verification lifecycle.

```powershell
.\mvnw.cmd clean verify
```

The full verification includes PostgreSQL integration tests using
Testcontainers.

The current local setup uses an explicit LangChain4j HTTP client
selection. The root README contains the PowerShell startup instructions.

## Verification

The recorded verification on 30 December 2026 completed successfully.

| Phase | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| Surefire | 289 | 0 | 0 | 13 |
| Failsafe | 2 | 0 | 0 | 0 |

Result `BUILD SUCCESS`.

See [Week 8](week-08.md) for the release verification record.