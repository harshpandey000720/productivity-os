package com.Harsh.Productivity.Os.ai.mcp;
import org.springframework.ai.mcp.annotation.McpTool;   // if red, Alt+Enter: the package depends on the Spring AI version
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
@Component
public class McpSpikeTools {
    @McpTool(name = "whoami", description = "Spike only: reports whether the caller's identity reaches this tool")
    public String whoami() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        boolean known = a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
        return "identity=" + (known ? a.getName() : "NONE") + " thread=" + Thread.currentThread().getName();
    }
}