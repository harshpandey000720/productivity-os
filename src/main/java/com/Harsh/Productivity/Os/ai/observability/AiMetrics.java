package com.Harsh.Productivity.Os.ai.observability;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.stereotype.Component;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
/**
 * Every tag value is either a constant we control or checked against an allowlist. Tags are never built from user
 * input or from text the model wrote, because each new value creates a new time series.
 */
@Component
public class AiMetrics {
    private static final Set<String> KNOWN_TOOLS = Set.of("getMyTasks", "getOverdueTasks", "getTasksDueSoon", "proposeCreateTask", "proposeUpdateTask", "suggestPriority", "daysUntil","searchMyDocuments");
    private static final Set<String> KNOWN_EVENTS = Set.of("proposed", "confirmed", "cancelled", "expired");
    private final MeterRegistry registry;
    public AiMetrics(MeterRegistry registry) {
        this.registry = registry;
    }
    /** For tests and plain constructors: records into a private registry nobody reads. */
    public static AiMetrics noop(){
        return new AiMetrics(new SimpleMeterRegistry());
    }
    public void gatewayAttempt(String provider,String outcome){
        registry.counter("ai.gateway.attempts","provider",provider,"outcome",outcome).increment();
    }
    public void gatewayCall(long startNanos,String outcome){
        Timer.builder("ai.gateway.call")
                .description("One gateway call, including retries and fallback")
                .tag("outcome",outcome)
                .publishPercentiles(0.5,0.95,0.99)
                .register(registry)
                .record(System.nanoTime()-startNanos,TimeUnit.NANOSECONDS);
    }
    public void toolCall(String tool){
        registry.counter("ai.tool.calls","tool",KNOWN_TOOLS.contains(tool)?tool:"other").increment();
    }
    public void assistantRequest(String outcome){
        registry.counter("ai.assistant.requests","outcome",outcome).increment();
    }
    public void actionEvent(String event) {
        registry.counter("ai.action.events", "event", KNOWN_EVENTS.contains(event) ? event : "other").increment();
    }
    public void rateLimited() {
        registry.counter("ai.ratelimit.rejected").increment();
    }
    public void registerCircuit(String provider,Supplier<Number> open){
        Gauge.builder("ai.circuit.open",open)
                .description("1 while the provider's circuit breaker is open")
                .tag("provider",provider)
                .register(registry);
    }
}
