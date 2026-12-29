# Productivity OS — System Overview

## Product

Productivity OS combines task management with Nexus, a local AI
assistant for task queries, proposed changes, and document Q&A.

The application runs as a Spring Boot backend with a browser frontend.

## Architecture baseline

This overview describes the source at commit `5c1bfc7`.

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