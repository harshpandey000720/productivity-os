package com.Harsh.Productivity.Os.ai.exception;
public class AiCapacityExceededException extends RuntimeException {
    public AiCapacityExceededException() {
        super("Too many AI streams are running");
    }
}