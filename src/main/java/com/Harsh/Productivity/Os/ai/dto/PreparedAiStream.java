package com.Harsh.Productivity.Os.ai.dto;
import java.util.List;
public record PreparedAiStream(
        String prompt,
        List<AiCitationView> citations
) {
}