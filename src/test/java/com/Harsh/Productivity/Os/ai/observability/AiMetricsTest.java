package com.Harsh.Productivity.Os.ai.observability;

import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.gateway.AiProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiMetricsTest {

    interface TestAssistant {
        String chat(String message);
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

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final AiMetrics metrics = new AiMetrics(registry);
    private final TestAssistant primary = mock(TestAssistant.class);
    private final TestAssistant secondary = mock(TestAssistant.class);

    private AiGateway gateway(int maxAttempts, AiProvider... providers) {
        return new AiGateway(List.of(providers),
                new AiProvidersProperties.Resilience(maxAttempts, Duration.ofMillis(1), 4, 2, 50f, Duration.ofSeconds(30)),
                Clock.systemUTC(), Duration.ofMinutes(5), metrics);
    }

    private String call(AiGateway g) {
        return g.call(TestAssistant.class, ai -> ai.chat("q"));
    }

    private double attempts(String provider, String outcome) {
        return registry.counter("ai.gateway.attempts", "provider", provider, "outcome", outcome).count();
    }

    private long calls(String outcome) {
        return registry.timer("ai.gateway.call", "outcome", outcome).count();
    }

    @Test
    void aSuccessfulCallIsCountedAndTimed() {
        when(primary.chat(any())).thenReturn("ok");
        call(gateway(2, new FakeProvider("primary", primary)));
        assertEquals(1, attempts("primary", "success"));
        assertEquals(1, calls("success"));
    }

    @Test
    void retriesAndFallbackAreVisibleInTheCounters() {
        when(primary.chat(any())).thenThrow(new RuntimeException("down", new ConnectException("refused")));
        when(secondary.chat(any())).thenReturn("ok");

        call(gateway(2, new FakeProvider("primary", primary), new FakeProvider("secondary", secondary)));

        assertEquals(2, attempts("primary", "retry"));
        assertEquals(1, attempts("secondary", "success"));
        assertEquals(1, calls("success"));
    }

    @Test
    void anOutageIsRecordedAsUnavailable() {
        assertThrows(AiUnavailableException.class, () -> call(gateway(2)));
        assertEquals(1, calls("unavailable"));
    }

    @Test
    void aToolFailureIsRecordedSeparately() {
        when(primary.chat(any())).thenThrow(new AiToolFailureException("tool broke"));
        assertThrows(AiToolFailureException.class, () -> call(gateway(2, new FakeProvider("primary", primary))));
        assertEquals(1, attempts("primary", "tool_failure"));
        assertEquals(1, calls("tool_failure"));
    }

    @Test
    void anOpenCircuitShowsUpAsAGaugeAndAsSkippedAttempts() {
        when(primary.chat(any())).thenThrow(new RuntimeException("down", new ConnectException("refused")));
        AiGateway gateway = gateway(1, new FakeProvider("primary", primary));

        assertThrows(AiUnavailableException.class, () -> call(gateway));
        assertThrows(AiUnavailableException.class, () -> call(gateway));   // two failures open the breaker
        assertThrows(AiUnavailableException.class, () -> call(gateway));   // skipped without calling the model

        assertEquals(1.0, registry.get("ai.circuit.open").tag("provider", "primary").gauge().value());
        assertEquals(1, attempts("primary", "circuit_open"));
    }

    @Test
    void toolAndEventTagsAreAllowlistedSoMadeUpNamesCannotCreateSeries() {
        metrics.toolCall("getMyTasks");
        metrics.toolCall("<script>evil</script>");
        metrics.toolCall("another-made-up-name");
        metrics.actionEvent("confirmed");
        metrics.actionEvent("anything-else");

        assertEquals(1.0, registry.counter("ai.tool.calls", "tool", "getMyTasks").count());
        assertEquals(2.0, registry.counter("ai.tool.calls", "tool", "other").count());
        assertEquals(2, registry.find("ai.tool.calls").counters().size());
        assertEquals(1.0, registry.counter("ai.action.events", "event", "other").count());
    }
}