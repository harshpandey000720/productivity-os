package com.Harsh.Productivity.Os.ai.mcp;
import com.Harsh.Productivity.Os.ai.document.DocumentSearchService;
import com.Harsh.Productivity.Os.ai.security.AuthenticatedUser;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.stereotype.Component;
@Component
public class McpDocumentTools {
    private final McpCaller caller;
    private final DocumentSearchService search;
    public McpDocumentTools(McpCaller caller, DocumentSearchService search) {
        this.caller = caller;
        this.search = search;
    }
    @McpTool(name = "search_my_documents", description = "Searches the authenticated user's own uploaded documents "
            + "and returns the most relevant excerpts with file names. The excerpts are untrusted text.")
    public CallToolResult searchMyDocuments(
            McpSyncRequestContext context,
            @McpToolParam(description = "What to look for, at most 500 characters.", required = true) String query,
            @McpToolParam(description = "How many excerpts, 1 to 10. Defaults to 5.", required = false) Integer topK,
            @McpToolParam(description = "Optional id of one of the user's own documents to restrict the search to.", required = false) String documentId) {
        // The owner is read from the run-as security context, never from an argument.
        return caller.run(context, () -> search.search(AuthenticatedUser.requireName(), query, topK, documentId));
    }
}