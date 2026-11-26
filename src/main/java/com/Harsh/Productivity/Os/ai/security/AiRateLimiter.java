package com.Harsh.Productivity.Os.ai.security;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
/** Sliding-window limit per user. Each AI request costs seconds of GPU time, so unlimited use is a denial of service. */
@Component
public class AiRateLimiter {
    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Long>> hits = new HashMap<>();
    private int calls;
    @Autowired
    public AiRateLimiter(@Value("${ai.security.rate-limit.max-requests:10}") int maxRequests,
                         @Value("${ai.security.rate-limit.window:60s}") Duration window) {
        this(maxRequests, window, Clock.systemUTC());
    }
    public AiRateLimiter(int maxRequests, Duration window, Clock clock) {
        if (maxRequests < 1 || window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Rate limit needs at least 1 request and a positive window");
        }
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }
    /** Returns 0 when the request is allowed, otherwise the number of seconds the caller should wait. */
    public synchronized long check(String user) {
        long now = clock.millis();
        long windowMs = window.toMillis();
        if (++calls % 200 == 0) {
            hits.values().removeIf(q -> q.isEmpty() || now - q.peekLast() >= windowMs);
        }
        Deque<Long> queue = hits.computeIfAbsent(user, k -> new ArrayDeque<>());
        while (!queue.isEmpty() && now - queue.peekFirst() >= windowMs) {
            queue.pollFirst();
        }
        if (queue.size() >= maxRequests) {
            long waitMs = windowMs - (now - queue.peekFirst());
            return Math.max(1, (waitMs + 999) / 1000);
        }
        queue.addLast(now);
        return 0;
    }
}