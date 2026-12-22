package com.Harsh.Productivity.Os.ai.mcp;
import com.Harsh.Productivity.Os.ai.tools.VisibleToolException;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.util.function.Supplier;
/**
 * Runs an MCP tool as the authenticated caller: identity from the transport context (captured on the request
 * thread), a read-only transaction for lazy loading, and results that never carry raw exception text.
 * Fails closed: no identity means an error result and the action is never invoked.
 */
@Component
public class McpCaller {
    public static final String AUTH_KEY = "authentication";
    private static final Logger log = LoggerFactory.getLogger(McpCaller.class);
    private final TransactionTemplate tx;
    private final JsonMapper json;
    public McpCaller(PlatformTransactionManager transactionManager, JsonMapper json) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        this.tx = template;
        this.json = json;
    }
    public CallToolResult run(McpSyncRequestContext requestContext, Supplier<Object> action) {
        Authentication caller = resolveCaller(requestContext);
        if (caller == null) {
            log.warn("An MCP tool call without an authenticated caller was refused");
            return error("Authentication is required.");
        }
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext scoped = SecurityContextHolder.createEmptyContext();
        scoped.setAuthentication(caller);
        SecurityContextHolder.setContext(scoped);
        try {
            Object result = tx.execute(status -> action.get());
            return CallToolResult.builder().addTextContent(json.writeValueAsString(result)).build();
        } catch (VisibleToolException e) {
            return error(e.getMessage());
        } catch (RuntimeException e) {
            log.error("MCP tool failed: {}", e.getClass().getSimpleName());
            log.debug("MCP tool failure detail", e);
            return error("The tool failed. Please try again later.");
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
    private static Authentication resolveCaller(McpSyncRequestContext requestContext) {
        if (requestContext != null) {
            McpTransportContext transportContext = requestContext.transportContext();
            Object captured = transportContext == null ? null : transportContext.get(AUTH_KEY);
            if (captured instanceof Authentication auth && usable(auth)) {
                return auth;
            }
        }
        Authentication threadAuth = SecurityContextHolder.getContext().getAuthentication();//tool runs on the request thread
        return threadAuth != null && usable(threadAuth) ? threadAuth : null;
    }

    private static boolean usable(Authentication auth) {
        return auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getName() != null && !auth.getName().isBlank();
    }
    private static CallToolResult error(String message) {
        return CallToolResult.builder().addTextContent(message).isError(true).build();
    }
}