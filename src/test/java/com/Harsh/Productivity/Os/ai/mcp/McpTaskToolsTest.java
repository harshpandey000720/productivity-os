package com.Harsh.Productivity.Os.ai.mcp;
import com.Harsh.Productivity.Os.ai.tools.TaskListResult;
import com.Harsh.Productivity.Os.ai.tools.TaskQueryTools;
import com.Harsh.Productivity.Os.ai.tools.VisibleToolException;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
class McpTaskToolsTest {
    private final TaskQueryTools tasks = mock(TaskQueryTools.class);
    private final McpTaskTools tools = new McpTaskTools(
            new McpCaller(mock(PlatformTransactionManager.class), JsonMapper.builder().build()), tasks);
    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }
    private static McpSyncRequestContext contextFor(String user) {
        McpSyncRequestContext context = mock(McpSyncRequestContext.class);
        when(context.transportContext()).thenReturn(McpTransportContext.create(
                Map.of(McpCaller.AUTH_KEY, new UsernamePasswordAuthenticationToken(user, null, List.of()))));
        return context;
    }git
    private static String text(CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
    @Test
    void overdueTasksAreFetchedAsTheCallerAndReturnedAsJson() {
        AtomicReference<String> seenUser = new AtomicReference<>();
        when(tasks.getOverdueTasks()).thenAnswer(inv -> {
            seenUser.set(SecurityContextHolder.getContext().getAuthentication().getName());
            return new TaskListResult(0, 0, TaskListResult.NOTICE, List.of());
        });
        CallToolResult result = tools.getOverdueTasks(contextFor("alice@test.com"));
        assertEquals("alice@test.com", seenUser.get());
        assertTrue(text(result).contains("\"totalMatching\":0"));
    }
    @Test
    void filtersArePassedThrough() {
        when(tasks.getMyTasks("DONE", "HIGH")).thenReturn(new TaskListResult(0, 0, TaskListResult.NOTICE, List.of()));
        CallToolResult result = tools.getMyTasks(contextFor("alice@test.com"), "DONE", "HIGH");
        assertFalse(Boolean.TRUE.equals(result.isError()));
    }
    @Test
    void invalidArgumentsBecomeAnErrorResultWithAHelpfulMessage() {
        when(tasks.getMyTasks("finished", null)).thenThrow(new VisibleToolException("status must be one of: TODO, IN_PROGRESS, DONE."));
        CallToolResult result = tools.getMyTasks(contextFor("alice@test.com"), "finished", null);
        assertTrue(Boolean.TRUE.equals(result.isError()));
        assertTrue(text(result).contains("TODO"));
    }
}