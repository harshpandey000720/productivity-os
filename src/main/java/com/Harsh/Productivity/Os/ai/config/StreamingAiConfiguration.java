package com.Harsh.Productivity.Os.ai.config;

import com.Harsh.Productivity.Os.ai.assistant.StreamingAssistant;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;
import dev.langchain4j.service.AiServices;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class StreamingAiConfiguration {

    @Bean("productivityStreamingChatModel")
    public StreamingChatModel productivityStreamingChatModel(
            @Value("${ai.streaming.base-url}") String baseUrl,
            @Value("${ai.streaming.model}") String modelName,
            @Value("${ai.streaming.timeout:180s}") Duration timeout
    ) {
        return OllamaStreamingChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelName)
                .temperature(0.0)
                .timeout(timeout)
                .build();
    }

    @Bean
    public StreamingAssistant streamingAssistant(
            StreamingChatModel productivityStreamingChatModel
    ) {
        return AiServices.builder(StreamingAssistant.class)
                .streamingChatModel(productivityStreamingChatModel)
                .build();
    }
}