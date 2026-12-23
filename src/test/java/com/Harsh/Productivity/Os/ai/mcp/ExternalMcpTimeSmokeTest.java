package com.Harsh.Productivity.Os.ai.mcp;

import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import com.Harsh.Productivity.Os.ai.tools.ToolErrorPolicy;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(
        named = "MCP_TIME_TESTS",
        matches = "true"
)
class ExternalMcpTimeSmokeTest {

    private ProductivityAssistant assistant(McpClient client) {
        String modelName = System.getenv().getOrDefault(
                "OLLAMA_TOOL_MODEL",
                "qwen3:4b-instruct-2507-q4_K_M"
        );

        ChatModel model = OllamaChatModel.builder()
                .baseUrl("http://localhost:11434")
                .modelName(modelName)
                .temperature(0.0)
                .timeout(Duration.ofSeconds(180))
                .maxRetries(0)
                .build();

        McpToolProvider provider = McpToolProvider.builder()
                .mcpClients(client)
                .filterToolNames("get_current_time")
                .build();

        return AiServices.builder(ProductivityAssistant.class)
                .chatModel(model)
                .toolProvider(provider)
                .toolArgumentsErrorHandler(
                        ToolErrorPolicy.argumentsHandler()
                )
                .toolExecutionErrorHandler(
                        ToolErrorPolicy.executionHandler()
                )
                .build();
    }

    private McpClient startTimeServer() {
        StdioMcpTransport transport = StdioMcpTransport.builder()
                .command(List.of(
                        "uvx",
                        "mcp-server-time",
                        "--local-timezone=Asia/Kolkata"
                ))
                .logEvents(false)
                .build();

        return DefaultMcpClient.builder()
                .key("external-time-test")
                .transport(transport)
                .build();
    }

    @Test
    void timeQuestionUsesTheAllowlistedExternalMcpTool() throws Exception {
        try (McpClient client = startTimeServer()) {
            Result<String> result = assistant(client).chat(
                    "What is the current time in Asia/Kolkata? Use the time tool.",
                    LocalDate.now().toString()
            );

            assertNotNull(result.content());
            assertTrue(
                    result.toolExecutions().stream()
                            .anyMatch(execution ->
                                    execution.request().name()
                                            .equals("get_current_time")),
                    "The model did not call the external MCP time tool"
            );
        }
    }

    @Test
    void unrelatedQuestionDoesNotNeedTheExternalTimeTool() throws Exception {
        try (McpClient client = startTimeServer()) {
            Result<String> result = assistant(client).chat(
                    "Reply with exactly OK. This question does not need the time.",
                    LocalDate.now().toString()
            );

            assertNotNull(result.content());
            assertFalse(
                    result.toolExecutions().stream()
                            .anyMatch(execution ->
                                    execution.request().name()
                                            .equals("get_current_time")),
                    "The model called the time tool for an unrelated question"
            );
        }
    }
}