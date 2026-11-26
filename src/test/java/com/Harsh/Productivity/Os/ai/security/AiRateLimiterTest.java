package com.Harsh.Productivity.Os.ai.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class AiRateLimiterTest {

    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-10T09:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MutableClock clock = new MutableClock();
    private final AiRateLimiter limiter = new AiRateLimiter(3, Duration.ofSeconds(60), clock);

    @Test
    void allowsUpToTheLimitThenBlocks() {
        for (int i = 0; i < 3; i++) {
            assertEquals(0, limiter.check("alice"));
        }
        assertTrue(limiter.check("alice") > 0);
    }

    @Test
    void retryAfterReflectsWhenTheOldestRequestExpires() {
        assertEquals(0, limiter.check("alice"));   // t = 0
        clock.advance(Duration.ofSeconds(10));
        assertEquals(0, limiter.check("alice"));
        assertEquals(0, limiter.check("alice"));
        clock.advance(Duration.ofSeconds(10));     // t = 20s: the oldest request leaves the window at 60s
        assertEquals(40, limiter.check("alice"));
    }

    @Test
    void theWindowSlides() {
        for (int i = 0; i < 3; i++) {
            limiter.check("alice");
        }
        assertTrue(limiter.check("alice") > 0);
        clock.advance(Duration.ofSeconds(61));
        assertEquals(0, limiter.check("alice"));
    }

    @Test
    void usersAreIndependent() {
        for (int i = 0; i < 3; i++) {
            limiter.check("alice");
        }
        assertTrue(limiter.check("alice") > 0);
        assertEquals(0, limiter.check("bob"));
    }

    @Test
    void invalidConfigurationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AiRateLimiter(0, Duration.ofSeconds(60), clock));
        assertThrows(IllegalArgumentException.class, () -> new AiRateLimiter(3, Duration.ZERO, clock));
        assertThrows(IllegalArgumentException.class, () -> new AiRateLimiter(3, null, clock));
    }
}