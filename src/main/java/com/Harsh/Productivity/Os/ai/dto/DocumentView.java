package com.Harsh.Productivity.Os.ai.dto;
import java.time.LocalDateTime;
public record DocumentView(String id, String filename, String status, int chunkCount, LocalDateTime createdAt) {
}