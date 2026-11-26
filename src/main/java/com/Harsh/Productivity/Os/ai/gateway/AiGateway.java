package com.Harsh.Productivity.Os.ai.gateway;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.exception.AiResponseException;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.observability.AiMetrics;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Clock;
import java.time.Duration;
import java.util.*;
import java.util.function.Function;
public class AiGateway {
    private static final Logger log= LoggerFactory.getLogger(AiGateway.class);
    private static final long MAX_BACKOFF_MS=5_000;
    private final List<AiProvider> providers;
    private final Map<String, CircuitBreaker> breakers=new LinkedHashMap<>();
    private final int maxAttempts;
    private final Duration retryBackoff;
    private final Duration overallTimeout;
    private final Clock clock;
    private final AiMetrics metrics;
    public AiGateway(List<AiProvider> providers, AiProvidersProperties.Resilience cfg) {
        this(providers, cfg, Clock.systemUTC(), Duration.ofMinutes(30), AiMetrics.noop());
    }
    public AiGateway(List<AiProvider> providers, AiProvidersProperties.Resilience cfg, Clock clock, Duration overallTimeout) {
        this(providers, cfg, clock, overallTimeout, AiMetrics.noop());
    }
    public AiGateway(List<AiProvider> providers, AiProvidersProperties.Resilience cfg, Clock clock, Duration overallTimeout, AiMetrics metrics) {
        this.providers = List.copyOf(providers);
        this.maxAttempts=Math.max(1, cfg.maxAttempts());
        this.retryBackoff = cfg.retryBackoff() == null ? Duration.ofMillis(300) : cfg.retryBackoff();
        this.clock=clock;
        this.overallTimeout=overallTimeout;
        this.metrics=metrics;
        float failureRate = cfg.breakerFailureRate() > 0 ? cfg.breakerFailureRate() : 50f;
        CircuitBreakerConfig breakerConfig=CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(cfg.breakerWindowSize())
                .minimumNumberOfCalls(cfg.breakerMinimumCalls())
//                .failureRateThreshold(cfg.breakerFailureRate())
//                .failureRateThreshold(50)
                .failureRateThreshold(failureRate)
                .waitDurationInOpenState(cfg.breakerOpenDuration())
                .permittedNumberOfCallsInHalfOpenState(1)
                .recordException(e -> {
                    AiFailure kind = AiFailureClassifier.classify(e);
                    return kind != AiFailure.BAD_OUTPUT && kind != AiFailure.TOOL_FAILURE;
                })
                .build();
        for (AiProvider provider : this.providers) {
            CircuitBreaker breaker = CircuitBreaker.of(provider.id(), breakerConfig);
            breakers.put(provider.id(), breaker);
            metrics.registerCircuit(provider.id(), () -> breaker.getState() == CircuitBreaker.State.OPEN ? 1 : 0);
        }
    }
    /**
     * The deadline is checked BEFORE each attempt and before each retry pause. It never interrupts a call that is
     * already running, because the call runs on the request thread (tools need its security context).
     */
    public <S,R> R call(Class<S> serviceType, Function<S, R> operation) {
        long started=System.nanoTime();
        String outcome="error";
        try{
            R result=execute(serviceType,operation);
            outcome="success";
            return result;
        }catch(AiToolFailureException e){
            outcome="tool_failure";
            throw e;
        }catch (AiResponseException e){
            outcome="bad_output";
            throw e;
        }catch (AiUnavailableException e){
            outcome="unavailable";
            throw e;
        }finally {
            metrics.gatewayCall(started, outcome);
        }
    }
    private  <S,R> R execute(Class<S>serviceType, Function<S,R> operation){
        if (providers.isEmpty()){
            throw new AiUnavailableException("No AI provider is configured");
        }
        long deadline = clock.millis() + overallTimeout.toMillis();
        List<String> failures=new ArrayList<>();
        boolean sawBadOutput=false;
        boolean deadlineHit=false;
        providerLoop:
        for (AiProvider provider : providers) {
            CircuitBreaker breaker = breakers.get(provider.id());
            for(int attempt=1;attempt<=maxAttempts;attempt++){
                if(clock.millis() >= deadline){
                    deadlineHit=true;
                    failures.add("deadline");
                    metrics.gatewayAttempt("none","deadline");
                    break providerLoop;
                }
                try {
                    R result=breaker.executeSupplier(()->operation.apply(provider.service(serviceType)));
                    metrics.gatewayAttempt(provider.id(),"success");
                    log.info("AI call served by provider={} model={} attempt={}",provider.id(),provider.modelName(),attempt);
                    return result;
                }catch(CallNotPermittedException e){
                    metrics.gatewayAttempt(provider.id(), "circuit_open");
                    log.warn("AI provider {} skipped:circuit breaker is open",provider.id());
                    failures.add(provider.id()+"=circuit-open");
                    break;
                }catch(RuntimeException e){
                    AiFailure kind=AiFailureClassifier.classify(e);
                    metrics.gatewayAttempt(provider.id(), kind.name().toLowerCase(Locale.ROOT));
                    if (kind == AiFailure.TOOL_FAILURE) {
                        log.error("AI call aborted by a tool failure ({}): not retrying, not falling back", e.getClass().getSimpleName());
                        log.debug("Tool failure detail", e);
                        throw AiFailureClassifier.toolFailureOf(e);
                    }
                    log.warn("AI provider {} failed on attempt {}/{} ({}): {}", provider.id(), attempt, maxAttempts, kind, e.getClass().getSimpleName());
                    log.debug("AI failure detail", e);
                    failures.add(provider.id()+"="+kind);
                    if(kind==AiFailure.BAD_OUTPUT){
                        sawBadOutput=true;
                    }
                    if(kind!=AiFailure.RETRY||attempt==maxAttempts){
                        break;
                    }
                    long wait=backoffMillis(retryBackoff,attempt);
                    if(clock.millis()+wait>=deadline){
                        failures.add(provider.id()+"=no-time-for-retry");
                        break;
                    }
                    pause(wait);
                }
            }
        }
        log.error("All AI providers failed:{}",failures);
        if (deadlineHit) {
            throw new AiUnavailableException("The AI took too long to respond");
        }
        if(sawBadOutput){
            throw new AiResponseException("The AI returned an unusable response");
        }
        throw new AiUnavailableException("The AI service is temporarily unavailable");
    }
    public List<AiProvider> providers() {
        return providers;
    }
    public String circuitState(String providerId){
        CircuitBreaker breaker=breakers.get(providerId);
        return breaker==null?"UNKNOWN":breaker.getState().name();
    }
    static long backoffMillis(Duration base, int attempt){
        long factor=1L<<Math.min(Math.max(attempt-1,0),10);
        return Math.min(base.toMillis()*factor,MAX_BACKOFF_MS);
    }
    private void pause(long millis){
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("The AI request was interrupted");
        }
    }
}
