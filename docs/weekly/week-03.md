# Week 3 — Hybrid RAG

## Goal

Implement document ingestion, local embeddings, PostgreSQL vector and
keyword retrieval, rank fusion, grounded answers, and retrieval
evaluation.

## Implementation

| Session | Work |
|---|---|
| 1 | Created the document Q&A design |
| 2 | Added local embedding configuration and offset-aware chunking |
| 3 | Added pgvector storage and vector retrieval |
| 4 | Added PostgreSQL full-text retrieval |
| 5 | Combined ranked lists using Reciprocal Rank Fusion |
| 6 | Added grounded-answer and reranking components |
| 7 | Added retrieval evaluation and regression tests |

## Chunking and embeddings

`DocumentChunker` creates ordered chunks with offsets and metadata.

`EmbeddingService` calls the configured embedding model and checks the
returned vector dimension.

The recorded `nomic-embed-text` smoke test returned 768 dimensions.

`DocumentParser` accepts text and Markdown files and validates their
format and size.

## Storage

Flyway migrations create `document_embeddings` with `vector(768)` and
JSONB metadata.

`rag_document` records document identity, ownership, content hash, status,
and chunk count.

The document management service tracks processing, ready, and failed
ingestion states.

## Retrieval

`VectorDocumentService` retrieves semantically similar chunks.

`KeywordDocumentService` uses PostgreSQL full-text search.

`HybridDocumentSearchService` combines both ranked lists through
`RrfFusionService`.

The RRF score is the sum of reciprocal ranks using a smoothing constant.

```text
RRF(chunk) = sum(1 / (60 + rank))