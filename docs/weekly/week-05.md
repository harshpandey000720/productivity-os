# Week 5 — MCP Integration

## Goal

Expose selected Productivity OS capabilities through MCP and connect
an external MCP server to the Nexus assistant.

## Server

Spring AI MCP provides the server integration.

The application uses the Streamable HTTP transport.

The MCP adapters reuse application services.

| Tool | Purpose |
|---|---|
| `get_my_tasks` | Retrieve task lists |
| `get_overdue_tasks` | Retrieve overdue tasks |
| `search_my_documents` | Retrieve relevant document excerpts |

The server also includes reference resources and a planning prompt.

`ProductivityMcpResources` provides task vocabulary and assistant
guidance.

`ProductivityMcpPrompts` provides the `plan-my-day` prompt.

## Client

`ExternalMcpClientConfiguration` constructs the optional LangChain4j MCP
client using stdio transport.

`ExternalMcpProperties` contains the external client configuration.

The configured time-server integration exposes `get_current_time` to
the assistant when enabled.

## Assistant integration

`AiConfiguration` obtains the optional `McpToolProvider`.

The primary and fallback model wrappers receive the provider through
their constructors.

`ChatModelProvider` attaches the external MCP provider to the
`ProductivityAssistant` service.

The external provider is optional. The gateway can also be constructed
without it.

## Verification

| Check | Evidence |
|---|---|
| MCP task adapters | `McpTaskToolsTest` |
| Resources and prompts | `McpResourcesAndPromptsTest` |
| Client configuration | `ExternalMcpPropertiesTest` |
| MCP caller | `McpCallerTest` |
| Provider construction | `McpProviderWiringTest` |
| Live external tool | `toolsUsed` included `get_current_time` in the reported assistant response |

The live application-level invocation was manually confirmed.

The final Maven verification passed on 30 December 2026.

## Result

The application contains an MCP server and an optional external MCP
client connected to the assistant.

The external time tool was observed in the assistant's tool usage.