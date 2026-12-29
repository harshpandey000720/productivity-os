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

Week 1 introduced PostgreSQL, pgvector, and Flyway migrations. The later
application also added document records and vector storage.

## Evolution into Nexus

The foundation remained a Spring Boot application while the AI layer grew
into a gateway, task assistant, document retrieval pipeline, MCP
integration, and streaming dashboard.

## Build

The repository includes the Maven Wrapper.

```powershell
.\mvnw.cmd test
.\mvnw.cmd verify