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

`rag_document` records document identity, ownership, content hash,
status, and chunk count.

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
```

Ranks start at 1.

When a chunk appears in both result lists, its contributions are added.

## Ranking integration

`CandidateRankingService` deduplicates fused candidates and selects
a shortlist of at most 20 candidates.

The configured ranker is invoked by the document search path.

The default implementation uses RRF ordering.

The optional ONNX implementation scores the shortlist against the query.

Both modes were manually confirmed during final local verification.

## Grounded answers

`GroundedAnswerService` supports typed grounded answers and resolves
citation IDs against retrieved candidates.

The browser streaming path uses `StreamingRagPromptService` and
`DocumentSearchService`.

The streaming response includes document references and excerpts
derived from retrieved results.

Document references identify retrieved evidence. Answer correctness
also depends on the generated response.

## Historical retrieval evaluation

The original evaluation used three labeled questions and a four-chunk
synthetic corpus.

| Mode | Precision@3 | Recall@3 | MRR@3 | Average latency |
|---|---:|---:|---:|---:|
| Keyword | 0.000 | 0.000 | 0.000 | 2.7 ms |
| Vector | 0.333 | 1.000 | 1.000 | 57.0 ms |
| Hybrid RRF | 0.333 | 1.000 | 1.000 | 58.7 ms |
| Hybrid reranked | 0.333 | 1.000 | 1.000 | 45.0 ms |

These measurements describe a small historical evaluation.

They do not establish general performance improvements.

## Verification

Historical Week 3 verification recorded

- `RagRetrievalEvaluationTest` passed.
- Targeted grounding and pgvector tests passed.
- The historical full suite reported 63 tests with zero failures,
  errors, or skips.

The final Maven verification on 30 December 2026 also passed
`PgVectorDocumentSearchIT` and `PgVectorKeywordSearchIT`.

`CandidateRankingServiceTest` covers ordering, deduplication, shortlist
limits, metadata preservation, and invalid limits.

## Result

Document ingestion, hybrid retrieval, configurable ranking, and
document references are integrated into the application.

See [Document Q&A and RAG](../architecture/document-qa-rag.md).