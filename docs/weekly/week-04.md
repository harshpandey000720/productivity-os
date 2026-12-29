# Week 4 — AI Task Assistant

## Goal

Extend Nexus with task-aware tool calling, priority suggestions, and
proposed task changes that the user can confirm in the application.

## Implementation

### Task query tools

`TaskQueryTools` exposes task retrieval operations to the assistant.

`DeadlineTools` provides deadline-related calculations.

Tool results use structured task views and list results.

### Proposed actions

`TaskActionTools` creates proposals for task creation and updates.

`PendingActionService` manages pending actions.

`PendingActionController` exposes the application confirmation flow.

The assistant can propose a change. The application applies the change
after the user confirms it.

### Assistant orchestration

`ProductivityAssistant` defines the LangChain4j assistant interface.

`AssistantService` routes requests through `AiGateway` and returns the
answer, tools used, and pending actions.

`ToolRegistry` associates application tools with the assistant.

`OfflineTaskAnswerer` provides limited rule-based responses when the
configured offline fallback is enabled and AI is unavailable.

### Planning

The application includes typed task-planning and priority-suggestion
services.

These operations use structured responses that the application can
process independently of the model's conversational wording.

## Main endpoint

`POST /api/ai/assistant`

The response includes

- `answer`
- `toolsUsed`
- `pendingActions`
- `degraded`

## Evidence

Relevant tests

- `TaskQueryToolsTest`
- `TaskActionToolsTest`
- `PendingActionServiceTest`
- `AssistantPipelineTest`
- `AssistantServiceFallbackTest`
- `PendingActionIntegrationTest`

Live-model tool tests are available separately.

The recorded final Maven verification passed with 13 skipped tests
across the default Surefire run.

## Result

The assistant can retrieve task information, suggest priorities, and
propose task changes for confirmation through the application.