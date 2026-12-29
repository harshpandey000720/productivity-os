# Productivity OS — MCP Integration

## Purpose

The Model Context Protocol integration lets Productivity OS expose
application capabilities and lets the Nexus assistant consume an
external MCP server.

## Architecture

```mermaid
flowchart LR
    C[External MCP client] --> S[Productivity OS MCP server]
    S --> T[Task and document adapters]
    T --> A[Application services]
    A --> D[(PostgreSQL)]

    N[Nexus assistant] --> G[AI gateway]
    G --> L[LangChain4j MCP provider]
    L --> E[External MCP time server]
```

## Server

The application uses Spring AI MCP with the Streamable HTTP transport.

The server includes these tools.

| Tool | Input | Output |
|---|---|---|
| `get_my_tasks` | Optional status and priority | Task list |
| `get_overdue_tasks` | None | Overdue task list |
| `search_my_documents` | Query, optional topK and document ID | Document excerpts |

The MCP adapters reuse existing application services.

## Resources

`ProductivityMcpResources` provides

- `productivity://reference/task-vocabulary`
- `productivity://reference/safe-use`

The task vocabulary resource describes supported task statuses,
priorities, and date formatting.

## Prompts

`ProductivityMcpPrompts` provides the `plan-my-day` prompt.

The prompt accepts available minutes and an optional overdue-task
preference.

## External client

`ExternalMcpClientConfiguration` creates an optional LangChain4j MCP
client using stdio transport.

The default external server configuration refers to the MCP time server.

`ExternalMcpProperties` contains the process command, arguments, client
key, and selected tool names.

## Assistant integration

`AiConfiguration` passes the optional MCP tool provider to the primary
and fallback model wrappers.

`ChatModelProvider` attaches the provider to the Nexus assistant.

The application can operate without an external MCP provider.

## Verification

`McpProviderWiringTest` checks provider construction with and without
the optional MCP bean.

`ExternalMcpTimeSmokeTest` provides an opt-in live time-server test.

The application-level demonstration returned `get_current_time` in
`toolsUsed`.

The final Maven verification passed on 30 December 2026.

## Runtime requirements

The external time integration requires the configured MCP server process
to be available.

The local assistant also requires a reachable Ollama model.

The external client is disabled by default.