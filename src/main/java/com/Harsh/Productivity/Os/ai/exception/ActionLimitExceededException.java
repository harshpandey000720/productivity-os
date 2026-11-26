package com.Harsh.Productivity.Os.ai.exception;

public class ActionLimitExceededException extends RuntimeException {
    public ActionLimitExceededException(String message) {
        super(message);
    }
}
