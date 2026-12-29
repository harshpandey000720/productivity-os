# Productivity OS

Productivity OS is a full-stack productivity platform with a local AI
assistant called Nexus. It combines task management, document retrieval,
tool-calling, MCP integration, and streaming responses in a Spring Boot
application.

The project runs local language and embedding models through Ollama.
PostgreSQL and pgvector provide application persistence and vector storage.

## Features

### Productivity workspace

- Account registration and login
- Task creation, editing, deletion, and filtering
- Dashboard statistics and upcoming deadlines
- Light and dark themes
- AI-assisted task queries and priority suggestions
- Proposed task changes with a separate confirmation flow

### Nexus AI

- LangChain4j typed AI services
- Primary and fallback Ollama models
- Gateway retries, circuit breakers, and provider health checks
- Document upload and chunking
- Local embeddings with dimension validation
- PostgreSQL vector and full-text retrieval
- Reciprocal Rank Fusion
- Configurable local ONNX reranking
- Document references and excerpts
- Token streaming through Server-Sent Events
- MCP server and optional external MCP client

### Operations

- Flyway database migrations
- Docker Compose for PostgreSQL and pgvector
- Maven unit and integration testing
- Spring Boot Actuator and Micrometer metrics
- Prometheus registry integration

## Technology stack

| Layer | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4 |
| Persistence | PostgreSQL, Spring Data JPA, Flyway |
| Vector storage | pgvector |
| AI orchestration | LangChain4j |
| Local inference | Ollama |
| MCP server | Spring AI MCP |
| MCP client | LangChain4j MCP |
| Frontend | HTML, CSS, JavaScript |
| Streaming | Server-Sent Events |
| Observability | Micrometer, Actuator, Prometheus |
| Testing | JUnit, Mockito, Spring Boot Test, Testcontainers |
| Local database runtime | Docker Compose |
| Build | Maven Wrapper |

## Architecture

```mermaid
flowchart TD
    UI[Nexus browser dashboard] --> API[Spring Boot API]

    API --> TASKS[Task services]
    API --> ASSIST[Assistant service]
    API --> DOCS[Document services]
    API --> STREAM[Streaming service]

    ASSIST --> GATEWAY[AI gateway]
    GATEWAY --> PRIMARY[Primary Ollama model]
    GATEWAY --> FALLBACK[Fallback Ollama model]

    ASSIST --> TOOLS[Application tools]
    GATEWAY --> MCPCLIENT[Optional MCP client]
    MCPCLIENT --> EXTERNAL[External MCP server]

    DOCS --> HYBRID[Hybrid retrieval]
    STREAM --> HYBRID
    HYBRID --> VECTOR[Vector search]
    HYBRID --> KEYWORD[Full-text search]
    VECTOR --> RRF[Rank fusion]
    KEYWORD --> RRF
    RRF --> RANK[Configured ranking]
    RANK --> EVIDENCE[Document evidence]

    TASKS --> DB[(PostgreSQL and pgvector)]
    VECTOR --> DB
    KEYWORD --> DB
    DOCS --> DB

    API --> MCP[MCP server]
    MCP --> TOOLS
```

## Local prerequisites

- JDK 25
- Docker with Docker Compose
- Ollama
- Maven Wrapper included in the repository

## Local startup

Run these commands from the repository root.

### 1. Start PostgreSQL

```powershell
docker compose up -d postgres
docker compose ps
```

### 2. Check Ollama

```powershell
ollama list
```

The default model configuration uses

- `qwen3:4b-instruct-2507-q4_K_M` for primary chat
- `llama3.2:latest` for fallback chat
- `nomic-embed-text` for embeddings

Pull any missing models.

```powershell
ollama pull qwen3:4b-instruct-2507-q4_K_M
ollama pull llama3.2:latest
ollama pull nomic-embed-text
```

### 3. Select the LangChain4j HTTP client

The current dependency combination requires an explicit HTTP client
selection when LangChain4j discovers multiple factories.

For the current PowerShell session, preserve any existing JVM options and
select the Spring client.

```powershell
$previousJavaToolOptions = $env:JAVA_TOOL_OPTIONS
$env:JAVA_TOOL_OPTIONS = ("$previousJavaToolOptions -Dlangchain4j.http.clientBuilderFactory=dev.langchain4j.http.client.spring.restclient.SpringRestClientBuilderFactory").Trim()
```

Make the application's existing local configuration available to the
Spring Boot process.

### 4. Start the application

```powershell
.\mvnw.cmd spring-boot:run
```

Open `http://localhost:8080` in your browser.

After stopping the application, restore the previous JVM options.

```powershell
$env:JAVA_TOOL_OPTIONS = $previousJavaToolOptions
```

## Dashboard

The Nexus dashboard includes

- Task statistics and deadlines
- Task search and filters
- Task creation and editing
- Task assistant
- Document library
- Document questions and streaming answers
- Document references returned with streamed responses

## Main API areas

| Method | Path | Purpose |
|---|---|---|
| POST | `/register` | Create an account |
| POST | `/login` | Start a session |
| GET | `/Tasks` | List tasks |
| GET | `/Tasks/{id}` | Retrieve a task |
| POST | `/Tasks` | Create a task |
| PUT | `/Tasks/{id}` | Update a task |
| DELETE | `/Tasks/{id}` | Delete a task |
| POST | `/api/ai/chat` | Basic AI chat |
| POST | `/api/ai/assistant` | Task assistant |
| POST | `/api/ai/priority-suggestion` | Suggest a priority |
| POST | `/api/ai/task-plan` | Generate a task plan |
| POST | `/api/ai/stream` | Stream an AI response |
| GET | `/api/ai/health` | Check AI provider health |
| POST | `/api/rag/documents` | Upload a document |
| GET | `/api/rag/documents` | List documents |
| DELETE | `/api/rag/documents/{id}` | Delete a document |

## Tests

Run the Maven verification lifecycle with Docker available.

```powershell
.\mvnw.cmd clean verify
```

The project uses Surefire for ordinary tests and Failsafe for `*IT`
integration tests. PostgreSQL integration tests use Testcontainers.

Some live-model tests are opt-in and may be skipped during the default run.

### Recorded verification

The successful verification completed on 30 December 2026.

| Test phase | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| Surefire | 289 | 0 | 0 | 13 |
| Failsafe | 2 | 0 | 0 | 0 |

Result `BUILD SUCCESS`.

The two Failsafe tests covered pgvector document search and PostgreSQL
keyword search.

## Current limitations

- Local AI features depend on the configured Ollama runtime.
- ONNX reranking requires compatible local model and tokenizer files.
- External MCP is optional and requires its configured server process.
- The application uses SSE and vanilla JavaScript for streaming.
- Persistent conversation memory is outside the current release scope.
- The committed Compose setup currently starts PostgreSQL. Application
  container packaging and release deployment are Week 8 work.

## Documentation

Read the [documentation index](docs/README.md) for architecture decisions,
weekly engineering logs, and the release plan.

- [System overview](docs/architecture/system-overview.md)
- [Document Q&A and RAG](docs/architecture/document-qa-rag.md)
- [MCP integration](docs/architecture/mcp.md)
- [Week 8 release plan](docs/weekly/week-08.md)

## Release status

The application has completed its recorded Maven verification and the
reported local dashboard demonstrations.

Container packaging, CI, deployment, release screenshots, and the final
release demonstration remain tracked in Week 8.