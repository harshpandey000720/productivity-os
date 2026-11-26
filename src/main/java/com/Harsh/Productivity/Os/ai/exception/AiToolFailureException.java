package com.Harsh.Productivity.Os.ai.exception;

public class AiToolFailureException extends RuntimeException{
    public AiToolFailureException(String message) {
        super(message);
    }
    public AiToolFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
