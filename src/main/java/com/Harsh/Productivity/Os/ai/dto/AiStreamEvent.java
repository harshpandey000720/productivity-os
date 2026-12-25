package com.Harsh.Productivity.Os.ai.dto;
import java.util.List;
public final class AiStreamEvent {
    private AiStreamEvent() {
    }
    public record Token(String requestId, String text) {
    }
    public record Citations(String requestId, List<AiCitationView> citations) {
        public Citations {
            citations = citations == null ? List.of() : List.copyOf(citations);
        }
    }
    public record Done(String requestId) {
    }
    public record Error(String requestId, String code, String message) {
    }
    public record Cancelled(String requestId) {
    }
}