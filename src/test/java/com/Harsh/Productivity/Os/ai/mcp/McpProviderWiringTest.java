package com.Harsh.Productivity.Os.ai.mcp;
import com.Harsh.Productivity.Os.ai.config.AiConfiguration;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.config.AiReliabilityProperties;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.observability.AiMetrics;
import com.Harsh.Productivity.Os.ai.tools.ToolRegistry;
import dev.langchain4j.mcp.McpToolProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Duration;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
class McpProviderWiringTest {
    private AiProvidersProperties properties() {
        return new AiProvidersProperties(
                List.of("ollama", "fallback"),
                new AiProvidersProperties.Ollama(
                        "ollama",
                        "http://localhost:11434",
                        "primary-test",
                        Duration.ofSeconds(10),
                        0.0
                ),
                new AiProvidersProperties.Fallback(
                        "ollama",
                        "http://localhost:11434",
                        "fallback-test",
                        Duration.ofSeconds(10),
                        0.0
                ),
                null
        );
    }
    private AiGateway gateway(DefaultListableBeanFactory factory) {
        return new AiConfiguration().aiGateway(
                properties(),
                ToolRegistry.empty(),
                new AiReliabilityProperties(Duration.ofSeconds(30), true),
                AiMetrics.noop(),
                factory.getBeanProvider(McpToolProvider.class)
        );
    }
    @Test
    void bothProvidersReceiveExternalMcp() {
        McpToolProvider mcp = mock(McpToolProvider.class);
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("externalMcpToolProvider", mcp);
        AiGateway gateway = gateway(factory);
        assertEquals(2, gateway.providers().size());
        for (var provider : gateway.providers()) {
            assertSame(mcp, ReflectionTestUtils.getField(provider, "externalMcpToolProvider"));
        }
    }
    @Test
    void gatewayWorksWithoutExternalMcpBean() {
        AiGateway gateway = gateway(
                new DefaultListableBeanFactory()
        );
        assertEquals(2, gateway.providers().size());
        for (var provider : gateway.providers()) {
            assertNull(ReflectionTestUtils.getField(provider, "externalMcpToolProvider"));
        }
    }
}