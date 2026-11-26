package com.Harsh.Productivity.Os.ai.security;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
@Configuration
public class AiSecurityWebConfig implements WebMvcConfigurer {
    private final AiRateLimitInterceptor rateLimit;
    public AiSecurityWebConfig(AiRateLimitInterceptor rateLimit) {
        this.rateLimit = rateLimit;
    }
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Confirm, cancel and list are cheap and are the user's safety valve, so they are not rate limited.
        registry.addInterceptor(rateLimit).addPathPatterns("/api/ai/**").excludePathPatterns("/api/ai/actions/**");
    }
}