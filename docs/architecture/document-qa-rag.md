# Productivity OS — Document Q&A and RAG

## Purpose

Document Q&A retrieves relevant passages from uploaded text documents
and supplies them as evidence for AI answers.

## Scope

The current implementation supports

- Text and Markdown uploads
- Local embedding generation
- PostgreSQL and pgvector storage
- PostgreSQL full-text retrieval
- Reciprocal Rank Fusion
- Optional local ONNX reranking
- Document references and excerpts
- Streaming document Q&A

## Ingestion

```mermaid
flowchart TD
    U[Upload document] --> P[Parse text]
    P --> H[Calculate content hash]
    H --> D[Create document record]
    D --> C[Split into chunks]
    C --> E[Generate embeddings]
    E --> S[(Store chunks and vectors)]
    S --> R[Mark document ready]
    E --> F[Failed ingestion]
```

`DocumentParser` processes UTF-8 text and Markdown.

`DocumentChunker` produces ordered chunks with metadata and offsets.

`EmbeddingService` generates document and query embeddings and checks
the expected dimension.

The configured embedding dimension is 768.

`DocumentManagementService` manages ingestion state and duplicate
document handling.

## Storage

### Document registry

`rag_document` stores

- Document ID
- Tenant ID
- Owner email
- Filename
- Content hash
- Status
- Chunk count
- Creation time

### Embeddings

`document_embeddings` stores

- Embedding ID
- Vector
- Chunk text
- JSONB metadata

The vector column uses `vector(768)`.

The full-text migration creates a GIN index on the English text-search
representation.

## Retrieval

```mermaid
flowchart TD
    Q[Question] --> V[Vector retrieval]
    Q --> K[Keyword retrieval]
    V --> F[RRF fusion]
    K --> F
    F --> S[Candidate shortlist]
    S --> R[Configured ranking]
    R --> E[Selected excerpts]
    E --> A[Answer generation]
    A --> C[Document references]
```

`HybridDocumentSearchService` combines the vector and keyword paths.

`RrfFusionService` merges results by stable embedding ID.

The RRF formula is

```text
RRF(chunk) = sum(1 / (k + rank))
```

The default smoothing constant is 60.

## Reranking

`CandidateRankingService` selects at most 20 candidates.

The application supports two ranking implementations.

| Implementation | Behavior |
|---|---|
| `RrfOnlyCandidateReranker` | Returns candidates ordered by RRF |
| `LocalOnnxCandidateReranker` | Scores the shortlist with a local ONNX model |

The configured implementation is selected through
`ai.rag.reranker.enabled`.

Both modes were manually reported working during the final local
verification.

## Answer paths

`GroundedAnswerService` supports typed grounded answers and resolves
citation IDs against retrieved candidates.

The browser streaming path uses `StreamingRagPromptService` and
`DocumentSearchService`.

The streaming response includes document references and excerpts
derived from retrieved results.

A document reference establishes which passage was retrieved. Answer
correctness still depends on the generated response.

## API

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/rag/documents` | Upload a document |
| GET | `/api/rag/documents` | List documents |
| DELETE | `/api/rag/documents/{id}` | Delete a document |
| POST | `/api/ai/stream` | Stream a response with document context |

The upload endpoint accepts multipart form data with a `file` field.

## Evaluation

The project includes retrieval metrics for Precision@K, Recall@K,
reciprocal rank, and latency.

The historical evaluation used a small synthetic corpus. Its results are
recorded in [Week 3](../weekly/week-03.md).

## Verification

The final Maven verification passed on 30 December 2026.

Both pgvector integration test classes completed successfully.

The browser document upload, Q&A, streaming, and citation display were
manually confirmed.

## Limitations

- Supported documents are text and Markdown.
- Ingestion is synchronous.
- The current shortlist is bounded.
- ONNX reranking requires local model and tokenizer files.
- The evaluation corpus is too small to establish broad retrieval
  performance.