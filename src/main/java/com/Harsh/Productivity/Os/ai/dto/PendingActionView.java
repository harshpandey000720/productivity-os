package com.Harsh.Productivity.Os.ai.dto;

import com.Harsh.Productivity.Os.ai.action.PendingAction;

import java.time.Instant;

/** What the user sees. The summary is written by the server from validated data, never by the model. */
public record PendingActionView(String id, String type, String summary, Instant createdAt, Instant expiresAt) {

    public static PendingActionView from(PendingAction a) {
        return new PendingActionView(a.id(), a.type().name(), a.summary(), a.createdAt(), a.expiresAt());
    }
}