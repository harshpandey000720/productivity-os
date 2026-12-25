package com.Harsh.Productivity.Os.ai.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record AiStreamRequest(
        @NotBlank
        @Size(max = 5000)
        String message,
        @Size(max = 100)
        String documentId
) {
}