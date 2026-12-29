# Week 1 — PostgreSQL and Project Foundation

## Goal

Move the application to PostgreSQL, introduce Flyway-managed schema
changes, and establish the persistence foundation for RAG.

## Implementation

### PostgreSQL and pgvector

The application database was changed from MySQL to PostgreSQL.

Docker Compose provides a PostgreSQL service using the
`pgvector/pgvector:pg16` image. A named volume preserves database data
between ordinary container restarts.

The database service includes a PostgreSQL readiness health check.

### Flyway

The migration directory contains the following schema history.

| Migration | Purpose |
|---|---|
| `V1__initial_schema.sql` | Initial application schema |
| `V2__add_tenant_id.sql` | Tenant identifiers |
| `V3__create_document_embeddings.sql` | pgvector extension and embedding storage |
| `V4__document_embeddings_full_text_search.sql` | Text-search and metadata indexes |
| `V5__rag_documents.sql` | Document registry |
| `V6__assign_personal_tenant_per_user.sql` | Personal tenant data migration |

The first two migrations established the application foundation.
Subsequent weeks extended the schema for RAG and tenant data.

### Application persistence

Spring Data JPA continues to support users and tasks.

The application now also stores document records and embedded chunks
in PostgreSQL.

Hibernate automatic schema updates are disabled for the application.
Flyway owns the versioned application schema.

### Project organization

The source tree separates controllers, services, repositories, entities,
DTOs, and configuration.

AI-specific components are organized under the `ai` package.

## Evidence

Relevant commits

- `d422ecc` — PostgreSQL and pgvector migration
- `f00be00` — tenant-related persistence changes
- `aa35411` — PostgreSQL foundation closeout

Relevant test classes include `TaskOwnershipPostgresTest`,
`TenantIsolationTest`, and the repository integration tests.

The latest complete Maven verification passed on 30 December 2026.

## Migration scope

The repository records schema and application configuration changes.

A complete transfer of historical production data from MySQL is not
claimed. No production dataset transfer is recorded in this log.

## Result

The application has a PostgreSQL foundation, versioned migrations, and
the persistence structures used by the later RAG implementation.