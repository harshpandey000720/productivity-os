package com.Harsh.Productivity.Os.ai.mcp;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.List;
import java.util.Set;
@ConfigurationProperties(prefix = "ai.mcp.external")
public record ExternalMcpProperties(
        boolean enabled,
        String command,
        List<String> args,
        List<String> allowedTools,
        String clientKey
) {
    private static final Set<String> SUPPORTED_TOOLS = Set.of("get_current_time");
    public ExternalMcpProperties {
        command = command == null || command.isBlank()
                ? "uvx"
                : command.trim();
        args = args == null
                ? List.of("mcp-server-time", "--local-timezone=Asia/Kolkata")
                : List.copyOf(args);
        allowedTools = allowedTools == null
                ? List.of("get_current_time")
                : List.copyOf(allowedTools);
        clientKey = clientKey == null || clientKey.isBlank()
                ? "external-time"
                : clientKey.trim();
        if (args.isEmpty()) {
            throw new IllegalArgumentException(
                    "ai.mcp.external.args must not be empty"
            );
        }
        if (allowedTools.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one external MCP tool must be allowlisted"
            );
        }
        if (!SUPPORTED_TOOLS.containsAll(allowedTools)) {
            throw new IllegalArgumentException(
                    "Unsupported external MCP tool in allowlist"
            );
        }
        if (allowedTools.stream().distinct().count() != allowedTools.size()) {
            throw new IllegalArgumentException(
                    "External MCP allowlist contains duplicate tool names"
            );
        }
    }
}