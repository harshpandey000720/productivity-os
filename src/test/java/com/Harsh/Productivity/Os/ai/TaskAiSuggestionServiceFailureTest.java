package com.Harsh.Productivity.Os.ai;

import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.dto.PriorityRequest;
import com.Harsh.Productivity.Os.ai.exception.AiResponseException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.provider.ChatModelProvider;
import com.Harsh.Productivity.Os.ai.testsupport.ScriptedChatModel;
import com.Harsh.Productivity.Os.ai.tools.ToolRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskAiSuggestionServiceFailureTest {

    private static final AiProvidersProperties.Resilience CFG =
            new AiProvidersProperties.Resilience(2, Duration.ofMillis(1), 10, 5, 50f, Duration.ofSeconds(30));
    private static final PriorityRequest REQUEST = new PriorityRequest("Submit report", "details", LocalDate.of(2026, 11, 12));

    @Test
    void whenNoProviderIsAvailableTheAnswerIsServiceUnavailableNotBadOutput() {
        TaskAiSuggestionService service = new TaskAiSuggestionService(new AiGateway(List.of(), CFG));
        assertThrows(AiUnavailableException.class, () -> service.suggestPriority(REQUEST));
    }

    @Test
    void aModelThatAnswersWithGarbageGivesAnUnusableResponseError() {
        ChatModelProvider a = new ChatModelProvider("a", "a", new ScriptedChatModel().thenText("this is not json at all"), ToolRegistry.empty()) {
        };
        ChatModelProvider b = new ChatModelProvider("b", "b", new ScriptedChatModel().thenText("still not json"), ToolRegistry.empty()) {
        };
        TaskAiSuggestionService service = new TaskAiSuggestionService(new AiGateway(List.of(a, b), CFG));

        // If this reports AiUnavailableException instead, the parse failure is not classified as BAD_OUTPUT: paste me the exception.
        assertThrows(AiResponseException.class, () -> service.suggestPriority(REQUEST));
    }
}