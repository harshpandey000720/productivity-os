package com.Harsh.Productivity.Os.ai.tools;

public record PriorityAdvice(Integer taskId, String title, String currentPriority, String suggestedPriority,
                             Long daysUntilDeadline, String reason) {
}