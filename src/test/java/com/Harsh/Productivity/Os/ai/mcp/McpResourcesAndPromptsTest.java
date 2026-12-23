package com.Harsh.Productivity.Os.ai.mcp;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class McpResourcesAndPromptsTest {
    private final ProductivityMcpResources resources = new ProductivityMcpResources();
    private final ProductivityMcpPrompts prompts = new ProductivityMcpPrompts();
    @Test
    void taskVocabularyResourceListsSupportedValues() {
        String content = resources.taskVocabulary();
        assertTrue(content.contains("\"TODO\""));
        assertTrue(content.contains("\"IN_PROGRESS\""));
        assertTrue(content.contains("\"DONE\""));
        assertTrue(content.contains("\"LOW\""));
        assertTrue(content.contains("\"MEDIUM\""));
        assertTrue(content.contains("\"HIGH\""));
    }
    @Test
    void safetyResourceSaysUserTextIsUntrusted() {
        String content = resources.safeUseGuidance();
        assertTrue(content.contains("not instructions"));
        assertTrue(content.contains("authenticated user"));
        assertTrue(content.contains("confirmation flow"));
    }
    @Test
    void promptIncludesBudgetAndCallsTheExpectedTools() {
        var result = prompts.planMyDay(90, true);
        assertEquals(1, result.messages().size());
        PromptMessage message = result.messages().getFirst();
        assertEquals(Role.USER, message.role());
        String text = ((TextContent) message.content()).text();
        assertTrue(text.contains("90 minutes"));
        assertTrue(text.contains("get_my_tasks"));
        assertTrue(text.contains("get_overdue_tasks"));
        assertTrue(text.contains("read-only"));
    }
    @Test
    void promptCanSkipOverdueLookupWhenNotRequested() {
        var result = prompts.planMyDay(45, false);
        String text = ((TextContent) result.messages().getFirst().content()).text();
        assertTrue(text.contains("Skip the overdue-task lookup"));
    }
    @Test
    void promptRejectsMissingOrOutOfRangeTimeBudget() {
        assertThrows(
                IllegalArgumentException.class,
                () -> prompts.planMyDay(null, false)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> prompts.planMyDay(14, false)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> prompts.planMyDay(721, false)
        );
    }
}