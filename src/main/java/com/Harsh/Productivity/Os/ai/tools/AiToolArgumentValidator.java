package com.Harsh.Productivity.Os.ai.tools;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
@Component
public class AiToolArgumentValidator {
    private static final List<String> STATUSES = List.of("TODO", "IN_PROGRESS", "DONE");
    private static final List<String> PRIORITIES = List.of("LOW", "MEDIUM", "HIGH");
    public String requiredText(String value, String name, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new VisibleToolException("The " + name + " must not be empty.");
        }
        return optionalText(value, name, maxLength);
    }
    public String optionalText(String value, String name, int maxLength) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > maxLength) {
            throw new VisibleToolException("The " + name + " must be at most " + maxLength + " characters.");
        }
        return normalized;
    }
    public int positiveId(Integer value, String name) {
        if (value == null || value < 1) {
            throw new VisibleToolException(name + " must be a positive whole number taken from a task list.");
        }
        return value;
    }
    public int intInRange(int value, String name, int min, int max) {
        if (value < min || value > max) {
            throw new VisibleToolException(name + " must be a whole number between " + min + " and " + max + ".");
        }
        return value;
    }
    public String taskStatus(String value) {
        return oneOf(value, STATUSES, "status");
    }
    public String taskPriority(String value) {
        return oneOf(value, PRIORITIES, "priority");
    }
    public String optionalStatus(String value) {
        return value == null || value.isBlank() ? null : taskStatus(value);
    }
    public String optionalPriority(String value) {
        return value == null || value.isBlank() ? null : taskPriority(value);
    }
    public LocalDate deadline(String value) {
        try {
            return LocalDate.parse(value == null ? "" : value.strip());
        } catch (DateTimeParseException invalidDate) {
            throw new VisibleToolException("The deadline must be written as yyyy-MM-dd, for example 2026-12-31. Omit it if there is none.");
        }
    }
    private String oneOf(String value, List<String> allowed, String name) {
        String cleaned = value == null ? "" : value.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (!allowed.contains(cleaned)) {
            throw new VisibleToolException(name + " must be one of: " + String.join(", ", allowed) + ".");
        }
        return cleaned;
    }
}