# Week 6 — Streaming Dashboard and Observability

## Goal

Deliver a usable browser dashboard with incremental AI responses and
application metrics.

## Nexus dashboard

The frontend is served by Spring Boot static resources.

The dashboard includes

- Task statistics
- Upcoming deadlines
- Task search and filtering
- Task creation and editing
- Task assistant
- Document library
- Document Q&A
- Light and dark themes

The dashboard uses HTML, CSS, and JavaScript.

The updated frontend includes `nexus-dashboard.css` and
`nexus-dashboard.js`.

## Streaming

`AiStreamController` exposes `POST /api/ai/stream`.

`AiStreamService` coordinates the response stream.

`StreamingAiConfiguration` creates the Ollama streaming model and
LangChain4j streaming assistant.

The browser consumes Server-Sent Events.

The stream includes token, citation, completion, and error events.

## Document context

`StreamingRagPromptService` obtains document search results and prepares
the evidence supplied to the streaming assistant.

The browser receives document references and excerpts with the stream.

## Observability

`AiMetrics` records operational measurements including

- Gateway attempts
- Gateway call duration
- Assistant outcomes
- Tool calls
- Action events
- Rate-limit events
- Circuit state

The application includes Actuator and the Prometheus Micrometer
registry.

## Verification

The user manually confirmed all four dashboard workflows.

| Workflow | Result |
|---|---|
| Dashboard statistics and task CRUD | Confirmed |
| Task assistant | Confirmed |
| Document upload and Q&A | Confirmed |
| Streaming responses and citations | Confirmed |

Relevant automated tests include `AiStreamServiceTest`,
`StreamingAssistantTest`, `AiMetricsTest`, and
`ActuatorMetricsIntegrationTest`.

The final Maven verification passed on 30 December 2026.

## Result

The Nexus dashboard connects the task workspace, document library,
assistant, and streaming responses in one browser interface.