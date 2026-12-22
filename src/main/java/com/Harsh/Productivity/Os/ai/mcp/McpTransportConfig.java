package com.Harsh.Productivity.Os.ai.mcp;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

@Configuration
public class McpTransportConfig {

    /**
     * The extractor runs on the HTTP request thread, after Spring Security validated the JWT. It captures the
     * authenticated caller so tools can run as that caller no matter which thread executes them.
     */
    @Bean
    public WebMvcStreamableServerTransportProvider transport() {
        return WebMvcStreamableServerTransportProvider.builder()
                .contextExtractor(request -> {
                    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
                        return McpTransportContext.EMPTY;
                    }
                    return McpTransportContext.create(Map.of(McpCaller.AUTH_KEY, auth));
                })
                .build();
    }
}