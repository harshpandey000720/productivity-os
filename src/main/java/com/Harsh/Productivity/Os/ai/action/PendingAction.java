package com.Harsh.Productivity.Os.ai.action;
import java.time.Instant;
import java.util.Map;
/** A change the assistant proposed. Nothing has been written until the user confirms it. */
public record PendingAction(String id, String owner, ActionType type, Map<String, String> payload, String summary,
                            Instant createdAt, Instant expiresAt, ActionState state, Integer resultTaskId) {
    public PendingAction {
        payload = Map.copyOf(payload);
    }
    PendingAction withState(ActionState newState, Integer taskId) {
        return new PendingAction(id, owner, type, payload, summary, createdAt, expiresAt, newState, taskId);
    }
}