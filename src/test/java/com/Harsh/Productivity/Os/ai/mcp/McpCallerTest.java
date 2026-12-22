package com.Harsh.Productivity.Os.ai.mcp;
import com.Harsh.Productivity.Os.ai.tools.VisibleToolException;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
class McpCallerTest {
    private final McpCaller caller = new McpCaller(mock(PlatformTransactionManager.class), JsonMapper.builder().build());
    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }
    private static Authentication auth(String name) {
        return new UsernamePasswordAuthenticationToken(name, null, List.of());
    }
    private static McpSyncRequestContext contextWith(Authentication auth) {
        McpSyncRequestContext context = mock(McpSyncRequestContext.class);
        when(context.transportContext()).thenReturn(
                auth == null ? McpTransportContext.EMPTY : McpTransportContext.create(Map.of(McpCaller.AUTH_KEY, auth)));
        return context;
    }
    private static String text(CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
    private static boolean isError(CallToolResult result) {
        return Boolean.TRUE.equals(result.isError());
    }
    @Test
    void theToolRunsAsTheCapturedCallerAndThePreviousContextIsRestored() {
        SecurityContextHolder.getContext().setAuthentication(auth("outer@test.com"));
        AtomicReference<String> seen = new AtomicReference<>();
        CallToolResult result = caller.run(contextWith(auth("alice@test.com")), () -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication().getName());
            return Map.of("ok", true);
        });
        assertEquals("alice@test.com", seen.get());
        assertFalse(isError(result));
        assertTrue(text(result).contains("\"ok\":true"));
        assertEquals("outer@test.com", SecurityContextHolder.getContext().getAuthentication().getName());
    }
    @Test
    void whenTheToolRunsOnTheRequestThreadTheThreadContextIsUsed() {
        SecurityContextHolder.getContext().setAuthentication(auth("bob@test.com"));
        AtomicReference<String> seen = new AtomicReference<>();
        caller.run(contextWith(null), () -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication().getName());
            return "x";
        });
        assertEquals("bob@test.com", seen.get());
    }
    @Test
    void withoutAnyIdentityTheActionNeverRuns() {
        AtomicBoolean ran = new AtomicBoolean();
        CallToolResult result = caller.run(contextWith(null), () -> {
            ran.set(true);
            return "secret";
        });
        assertTrue(isError(result));
        assertFalse(ran.get());
        assertFalse(text(result).contains("secret"));
    }
    @Test
    void anAnonymousTokenIsNotAnIdentity() {
        AtomicBoolean ran = new AtomicBoolean();
        Authentication anonymous = new AnonymousAuthenticationToken("key", "anonymous", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));

        CallToolResult result = caller.run(contextWith(anonymous), () -> {
            ran.set(true);
            return "x";
        });
        assertTrue(isError(result));
        assertFalse(ran.get());
    }
    @Test
    void aValidationMessageIsPassedToTheClient() {
        CallToolResult result = caller.run(contextWith(auth("alice@test.com")), () -> {
            throw new VisibleToolException("status must be one of: TODO, IN_PROGRESS, DONE.");
        });
        assertTrue(isError(result));
        assertEquals("status must be one of: TODO, IN_PROGRESS, DONE.", text(result));
    }
    @Test
    void anUnexpectedFailureNeverLeaksItsMessage() {
        CallToolResult result = caller.run(contextWith(auth("alice@test.com")), () -> {
            throw new IllegalStateException("jdbc:postgresql://secret-host password=hunter2");
        });
        assertTrue(isError(result));
        assertFalse(text(result).contains("hunter2"));
        assertFalse(text(result).contains("secret-host"));
    }
}