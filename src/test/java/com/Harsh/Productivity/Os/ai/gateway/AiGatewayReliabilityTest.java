package com.Harsh.Productivity.Os.ai.gateway;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import org.junit.jupiter.api.Test;
import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
class AiGatewayReliabilityTest {
    interface TestAssistant {
        String chat(String message);
    }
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
    private record FakeProvider(String id, Object ai) implements AiProvider {
        @Override
        public String modelName() {
            return "fake";
        }
        @Override
        public <S> S service(Class<S> type) {
            return type.cast(ai);
        }
    }
    private final MutableClock clock = new MutableClock();
    private final TestAssistant primary = mock(TestAssistant.class);
    private final TestAssistant secondary = mock(TestAssistant.class);
    private AiGateway gateway(Duration backoff, Duration overall) {
        AiProvidersProperties.Resilience cfg = new AiProvidersProperties.Resilience(3, backoff, 10, 5, 50f, Duration.ofSeconds(30));
        return new AiGateway(List.of(new FakeProvider("primary", primary), new FakeProvider("secondary", secondary)),
                cfg, clock, overall);
    }
    private String call(AiGateway g) {
        return g.call(TestAssistant.class, ai -> ai.chat("q"));
    }
    @Test
    void noNewAttemptStartsAfterTheDeadline() {
        when(primary.chat(any())).thenAnswer(inv -> {
            clock.advance(Duration.ofSeconds(11));
            throw new dev.langchain4j.exception.TimeoutException("slow");
        });
        AiGateway gateway = gateway(Duration.ofMillis(1), Duration.ofSeconds(10));
        assertThrows(AiUnavailableException.class, () -> call(gateway));
        verifyNoInteractions(secondary);
    }
    @Test
    void aSlowButSuccessfulCallIsStillReturned() {
        when(primary.chat(any())).thenAnswer(inv -> {
            clock.advance(Duration.ofSeconds(20));
            return "ok";
        });
        assertEquals("ok", call(gateway(Duration.ofMillis(1), Duration.ofSeconds(10))));
    }
    @Test
    void connectionFailuresAreRetriedUpToTheLimitThenFallBack() {
        when(primary.chat(any())).thenThrow(new RuntimeException("down", new ConnectException("refused")));
        when(secondary.chat(any())).thenReturn("from secondary");
        assertEquals("from secondary", call(gateway(Duration.ofMillis(1), Duration.ofSeconds(60))));
        verify(primary, times(3)).chat(any());
        verify(secondary, times(1)).chat(any());
    }
    @Test
    void aRetryIsSkippedWhenItsBackoffWouldPassTheDeadline() {
        when(primary.chat(any())).thenThrow(new RuntimeException("down", new ConnectException("refused")));
        when(secondary.chat(any())).thenReturn("from secondary");
        // backoff is capped at 5 s, which is longer than the 3 s budget: the retry is skipped and no sleep happens
        assertEquals("from secondary", call(gateway(Duration.ofSeconds(20), Duration.ofSeconds(3))));
        verify(primary, times(1)).chat(any());
    }
    @Test
    void backoffGrowsExponentiallyAndIsCapped() {
        Duration base = Duration.ofMillis(300);
        assertEquals(300, AiGateway.backoffMillis(base, 1));
        assertEquals(600, AiGateway.backoffMillis(base, 2));
        assertEquals(1200, AiGateway.backoffMillis(base, 3));
        assertEquals(5000, AiGateway.backoffMillis(base, 10));
        assertEquals(5000, AiGateway.backoffMillis(Duration.ofSeconds(20), 1));
    }
}