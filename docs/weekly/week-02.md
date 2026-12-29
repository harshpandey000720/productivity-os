# Week 2 — AI Gateway and Model Reliability

## Goal

Introduce LangChain4j and provide a reusable gateway for local chat
models, typed AI services, fallback, and provider health reporting.

## Implementation

### Typed AI services

LangChain4j `AiServices` creates typed interfaces for application AI
operations.

The project includes service interfaces for chat, task planning,
priority suggestions, and grounded answers.

### Model providers

`OllamaProvider` and `FallbackProvider` wrap configured Ollama models.

The primary configuration uses Qwen. The fallback configuration uses
Llama 3.2.

Both are Ollama-backed model configurations.

### AI gateway

`AiGateway` coordinates provider selection and execution.

Its responsibilities include

- Provider priority
- Retry handling
- Backoff between retry attempts
- Circuit breaker state
- Fallback to the next configured provider
- Controlled errors when no provider can complete a request
- Gateway metrics

### Health reporting

`AiProviderHealthService` reports provider availability.

The AI controller exposes health information through
`GET /api/ai/health`.

The optional deep check performs an inference probe.

## Evidence

Relevant components

- `AiConfiguration`
- `AiProvidersProperties`
- `AiReliabilityProperties`
- `AiGateway`
- `AiProvider`
- `OllamaProvider`
- `FallbackProvider`
- `AiProviderHealthService`

Relevant tests

- `AiGatewayReliabilityTest`
- `AiGatewayToolFailureTest`
- `RetrySafetyTest`
- `AiUnavailableIntegrationTest`

The complete recorded verification on 30 December 2026 passed.

## Decisions

The project uses local Ollama models to keep the development workflow
independent of paid hosted model APIs.

The gateway keeps model selection and fallback behavior in one place.

## Result

The application has a typed AI integration and a reusable model gateway.
Later weeks build tools, document answering, and MCP support on this
foundation.