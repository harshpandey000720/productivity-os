# Productivity OS — System Overview

## Product

Productivity OS combines task management with Nexus, a local AI
assistant for task queries, proposed changes, and document Q&A.

The application runs as a Spring Boot backend with a browser frontend.

## Architecture baseline

The application implementation baseline is commit `5c1bfc7`.

The documentation baseline is commit `2320ed1`.

The recorded Maven verification on 30 December 2026 passed.

## Components

| Component | Responsibility |
|---|---|
| Browser dashboard | Task workspace, assistant, document library, and streaming |
| REST controllers | Translate HTTP requests into application calls |
| Task services | Manage tasks and application operations |
| AI gateway | Coordinate configured chat models |
| Assistant | Run typed AI interactions with application tools |
| Document services | Parse, index, list, and retrieve documents |
| Hybrid retrieval | Combine vector and keyword rankings |
| Ranking service | Select a shortlist and invoke the configured ranker |
| Streaming service | Deliver incremental model responses |
| MCP server | Expose selected application capabilities |
| MCP client | Connect the assistant to an optional external server |
| PostgreSQL | Persist application and document data |
| pgvector | Store and query embedding vectors |
| Metrics | Record application and AI runtime measurements |

## Application request flow

```mermaid
flowchart TD
    B[Browser dashboard] --> C[Spring Boot controllers]
    C --> T[Task services]
    C --> A[Assistant service]
    C --> D[Document services]
    C --> S[Streaming service]
    T --> R[Spring Data repositories]
    D --> R
    R --> P[(PostgreSQL)]
    A --> G[AI gateway]
    G --> O[Ollama models]
    S --> O
    S --> D
```

## AI orchestration

`AiGateway` coordinates the configured primary and fallback Ollama models.

LangChain4j provides typed AI services and tool-calling integration.

The primary chat model is Qwen and the fallback model is Llama 3.2.

The gateway supports

- Provider priority
- Retry handling
- Backoff between attempts
- Circuit breakers
- Fallback execution
- Provider health reporting
- Gateway metrics

## Task assistant

`ProductivityAssistant` defines the assistant interface.

`AssistantService` coordinates requests through the gateway.

Application tools support task queries, deadline calculations,
priority suggestions, and proposed task changes.

The application applies proposed changes through a separate
confirmation flow.

## Document retrieval

Document ingestion creates chunks and embeddings.

Hybrid retrieval combines pgvector similarity search with PostgreSQL
full-text search.

Reciprocal Rank Fusion combines the ranked lists.

`CandidateRankingService` selects a bounded shortlist and invokes
the configured RRF-only or local ONNX ranking implementation.

See [Document Q&A and RAG](document-qa-rag.md).

## Streaming

The browser consumes Server-Sent Events from the streaming endpoint.

Responses include incremental text and document references.

The frontend handles completion and error events.

## MCP

Spring AI supplies the MCP server integration.

LangChain4j supplies the optional external MCP client.

The external time tool was observed in the assistant's `toolsUsed`
response during the local demonstration.

See [MCP integration](mcp.md).

## Persistence

Flyway manages the application schema in PostgreSQL.

The local Compose configuration starts PostgreSQL with pgvector and
a persistent volume.

The database contains application tables, document records, and
embedding records.

## Observability

Micrometer records gateway, assistant, tool, and application events.

Actuator and the Prometheus registry are included.

## Deployment boundary

The verified local workflow runs Spring Boot, PostgreSQL, and Ollama.

Application packaging, continuous integration, deployment, and release
demonstration work are tracked in [Week 8](../weekly/week-08.md).