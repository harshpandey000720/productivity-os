package com.Harsh.Productivity.Os.ai.dto;
public record AiCitationView(
        int number,
        String documentId,
        String title,
        Integer chunkIndex,
        String excerpt
) {
}