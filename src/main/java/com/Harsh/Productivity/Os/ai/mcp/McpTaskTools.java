package com.Harsh.Productivity.Os.ai.mcp;
import com.Harsh.Productivity.Os.ai.tools.TaskQueryTools;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.stereotype.Component;
/** Thin MCP adapters over the task logic: same validation, same sanitising, same data notice. Read-only. */
@Component
public class McpTaskTools {
    private final McpCaller caller;
    private final TaskQueryTools tasks;
    public McpTaskTools(McpCaller caller, TaskQueryTools tasks) {
        this.caller = caller;
        this.tasks = tasks;
    }
    @McpTool(name = "get_my_tasks", description = "Lists the authenticated user's own tasks, soonest deadline first, "
            + "at most 20. Optionally filter by status and priority. Use it for general questions about the user's tasks.")
    public CallToolResult getMyTasks(
            McpSyncRequestContext context,
            @McpToolParam(description = "Status filter: TODO, IN_PROGRESS or DONE. Omit for all.", required = false) String status,
            @McpToolParam(description = "Priority filter: LOW, MEDIUM or HIGH. Omit for all.", required = false) String priority) {
        return caller.run(context, () -> tasks.getMyTasks(status, priority));
    }
    @McpTool(name = "get_overdue_tasks", description = "Lists the authenticated user's overdue tasks: deadline before "
            + "today and not DONE, most overdue first. daysUntilDeadline is negative. Use it for 'what is overdue'.")
    public CallToolResult getOverdueTasks(McpSyncRequestContext context) {
        return caller.run(context, tasks::getOverdueTasks);
    }
}