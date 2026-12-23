package com.Harsh.Productivity.Os.ai.mcp;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.List;
import java.util.stream.Stream;
@Configuration
@EnableConfigurationProperties(ExternalMcpProperties.class)
public class ExternalMcpClientConfiguration {
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(
            prefix = "ai.mcp.external",
            name = "enabled",
            havingValue = "true"
    )
    public McpClient externalMcpClient(ExternalMcpProperties properties) {
        List<String> command = Stream.concat(
                Stream.of(properties.command()),
                properties.args().stream()
        ).toList();
        StdioMcpTransport transport = StdioMcpTransport.builder()
                .command(command)
                .logEvents(false)
                .build();
        return DefaultMcpClient.builder()
                .key(properties.clientKey())
                .transport(transport)
                .build();
    }
    @Bean
    @ConditionalOnProperty(
            prefix = "ai.mcp.external",
            name = "enabled",
            havingValue = "true"
    )
    public McpToolProvider externalMcpToolProvider(
            McpClient externalMcpClient,
            ExternalMcpProperties properties
    ) {
        return McpToolProvider.builder()
                .mcpClients(externalMcpClient)
                .filterToolNames(
                        properties.allowedTools().toArray(String[]::new)
                )
                .build();
    }
}