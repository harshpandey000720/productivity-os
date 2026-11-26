package com.Harsh.Productivity.Os.ai.tools;

/** What the model gets back after proposing. The note tells it, in words, that nothing has happened yet. */
public record ActionProposal(String actionId, String status, String summary, int expiresInMinutes, String note) {
}