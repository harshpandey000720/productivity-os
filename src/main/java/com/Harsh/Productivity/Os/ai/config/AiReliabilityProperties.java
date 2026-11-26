package com.Harsh.Productivity.Os.ai.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
@ConfigurationProperties(prefix = "ai.reliability")
public record AiReliabilityProperties(Duration overallTimeout,Boolean offlineFallbackEnabled) {
    public AiReliabilityProperties{
        if(overallTimeout==null||overallTimeout.isZero()||overallTimeout.isNegative()){
            overallTimeout = Duration.ofSeconds(150);
        }
        if (offlineFallbackEnabled == null) {
            offlineFallbackEnabled = true;
        }
    }
}
