package com.Harsh.Productivity.Os.ai.provider;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.gateway.ProviderProbe;
import com.Harsh.Productivity.Os.ai.tools.ToolRegistry;
import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.ollama.OllamaChatModel;
public class OllamaProvider extends ChatModelProvider {
    private final String baseUrl;
    public OllamaProvider(AiProvidersProperties.Ollama cfg) {
        this(cfg, ToolRegistry.empty(), null);
    }
    public OllamaProvider(
            AiProvidersProperties.Ollama cfg,
            ToolRegistry tools
    ) {
        this(cfg, tools, null);
    }
    public OllamaProvider(
            AiProvidersProperties.Ollama cfg,
            ToolRegistry tools,
            McpToolProvider mcp
    ) {
        super(
                "ollama",
                cfg.model(),
                OllamaChatModel.builder()
                        .baseUrl(cfg.baseUrl())
                        .modelName(cfg.model())
                        .temperature(cfg.temperature())
                        .timeout(cfg.timeout())
                        .maxRetries(0)
                        .supportedCapabilities(
                                Capability.RESPONSE_FORMAT_JSON_SCHEMA
                        )
                        .build(),
                tools,
                mcp
        );
        this.baseUrl = stripTailingSlash(cfg.baseUrl());
    }
    @Override
    public ProviderProbe probe() {
        return httpGet(baseUrl + "/api/tags", null, modelName());
    }
}