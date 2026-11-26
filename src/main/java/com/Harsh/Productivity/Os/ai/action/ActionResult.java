package com.Harsh.Productivity.Os.ai.action;
public record ActionResult(String actionId, String status, Integer taskId, boolean alreadyConfirmed, String summary) {
}