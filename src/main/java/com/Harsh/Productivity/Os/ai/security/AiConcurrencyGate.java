package com.Harsh.Productivity.Os.ai.security;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.concurrent.Semaphore;
@Component
public class AiConcurrencyGate {
    private final Semaphore permits;
    public AiConcurrencyGate(@Value("${ai.concurrency.max-streams:3}") int maxStreams) {
        if (maxStreams < 1) {
            throw new IllegalArgumentException("ai.concurrency.max-streams must be positive");
        }
        this.permits = new Semaphore(maxStreams);
    }
    public boolean tryAcquire() {
        return permits.tryAcquire();
    }
    public void release() {
        permits.release();
    }
}