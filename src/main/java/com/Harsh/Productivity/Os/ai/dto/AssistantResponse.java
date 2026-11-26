package com.Harsh.Productivity.Os.ai.dto;

import java.util.List;
/** degraded = true means the answer came from fixed rules, not from the AI. */
public record AssistantResponse(String answer, List<String> toolsUsed, List<PendingActionView> pendingActions, boolean degraded) {
}