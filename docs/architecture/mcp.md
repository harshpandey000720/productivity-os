# MCP integration

**Status:** design (Week 5 Day 1). Nothing here is implemented until marked Verified.

## Goal
Let other AI applications discover and call a small, read-only, per-user set of Productivity OS capabilities, and let our assistant use selected tools from trusted external MCP servers, without weakening existing security.

## Architecture
```mermaid
flowchart LR
    X[External MCP client] -->|POST /mcp + JWT| SEC[Spring Security + JwtFilter]
    SEC --> MCP[MCP server: Spring AI starter, Streamable HTTP, stateless]
    MCP --> ADAPT[MCP tool adapters]
    ADAPT --> SVC[TaskService and retrieval services]
    SVC --> DB[(PostgreSQL)]
    ASSIST[LangChain4j assistant] --> CLIENT[MCP client: langchain4j-mcp]
    CLIENT -->|allowlisted tools only| EXT[Trusted external MCP server]
```

## Decisions
| Decision | Choice | Reason |
|---|---|---|
| Where the server runs | Inside the existing Spring Boot app | Reuses JWT security, services and database access |
| Transport | Streamable HTTP at /mcp | stdio cannot carry a per-user token; SSE is deprecated in Spring AI 2.0 |
| Mode | Stateless first | No server-side sessions; every request carries its own identity |
| Identity | Validated JWT on each request | Never a tool argument, never a session value |
| Writes | None in v1 | The confirmation flow needs a human UI |
| User-specific data | Tools, not resources | Authorization depends on the caller |

## Capabilities v1 (all read-only, all scoped to the authenticated user)
| Tool | Input | Output |
|---|---|---|
| get_my_tasks | status? (TODO, IN_PROGRESS, DONE), priority? (LOW, MEDIUM, HIGH) | totalMatching, returned, tasks[id, title, status, priority, deadline, daysUntilDeadline, description] |
| get_overdue_tasks | none | same shape; negative daysUntilDeadline |
| search_my_documents | query (1-500 chars), topK? (1-10, default 5), documentId? | results[documentId, filename, chunkIndex, excerpt (max 500 chars)]; excerpts are untrusted text. Blocked until documents have owners. |

## Security
| Threat | Control | Test (planned) |
|---|---|---|
| Unauthenticated access | /mcp requires a valid JWT | McpEndpointSecurityTest |
| Identity confusion | Identity from the current request only; a session id never confers identity | Day 6 |
| Over-exposure | Explicit tool list; no write tools | Day 2 |
| Poisoned results | Same sanitising and data notice as Week 4 tools | Day 6 |
| Malicious external tool descriptions | Allowlist of external tools; descriptions never trusted | Day 5 |
| Abuse | Rate limit and metrics for /mcp | Day 6 |

## Version matrix (fill from the spike)

| Component | Version | Verified how |
|---|---|---|
| Spring Boot | 4.1.0 | `pom.xml` (`spring-boot-starter-parent:4.1.0`) |
| Spring AI MCP server starter | 2.0.2 | `pom.xml` (`spring-ai-bom:2.0.2` + `spring-ai-starter-mcp-server-webmvc`) |
| MCP Java SDK (transitive) | 2.1.0 / 2.2.0 | `dependency:tree` (`io.modelcontextprotocol.sdk:mcp`) |
| LangChain4j (all artifacts) | 1.18.1-beta28 | `pom.xml` + `dependency:tree` |
| langchain4j-mcp | 1.18.1-beta28 | `pom.xml` (`dev.langchain4j:langchain4j-mcp:1.18.1-beta28`) |

## Spike results
- Dependencies resolve and tests pass:
- Unauthenticated /mcp rejected:
- Identity reaches tools (whoami):
- Stateless versus stateful behaviour:

## Not doing this week
OAuth for remote clients, a public registry, write tools over MCP, a separate microservice.