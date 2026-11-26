package com.Harsh.Productivity.Os.ai.exception;

public class PendingActionExpiredException extends RuntimeException {
    public PendingActionExpiredException(String message) {
        super(message);
    }
}
