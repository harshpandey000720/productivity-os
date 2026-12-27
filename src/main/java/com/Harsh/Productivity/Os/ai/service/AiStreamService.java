package com.Harsh.Productivity.Os.ai.service;
import com.Harsh.Productivity.Os.ai.assistant.StreamingAssistant;
import com.Harsh.Productivity.Os.ai.dto.AiStreamEvent;
import com.Harsh.Productivity.Os.ai.dto.AiStreamRequest;
import com.Harsh.Productivity.Os.ai.dto.PreparedAiStream;
import com.Harsh.Productivity.Os.ai.exception.AiCapacityExceededException;
import com.Harsh.Productivity.Os.ai.rag.StreamingRagPromptService;
import com.Harsh.Productivity.Os.ai.security.AiConcurrencyGate;
import dev.langchain4j.model.chat.response.StreamingHandle;
import dev.langchain4j.service.TokenStream;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
@Service
public class AiStreamService {
    private static final Logger log = LoggerFactory.getLogger(AiStreamService.class);
    private static final long EMITTER_TIMEOUT_MS = 240_000L;
    private final StreamingAssistant assistant;
    private final StreamingRagPromptService promptService;
    private final MeterRegistry meterRegistry;
    private final AiConcurrencyGate concurrencyGate;
    public AiStreamService(StreamingAssistant assistant, StreamingRagPromptService promptService, MeterRegistry meterRegistry,
                           AiConcurrencyGate concurrencyGate) {
        this.assistant = assistant;
        this.promptService = promptService;
        this.meterRegistry = meterRegistry;
        this.concurrencyGate = concurrencyGate;
    }
    public SseEmitter stream(AiStreamRequest request) {
        if (!concurrencyGate.tryAcquire()) {
            throw new AiCapacityExceededException();
        }
        AtomicBoolean released = new AtomicBoolean(false);
        Runnable releasePermit = () -> {
            if (released.compareAndSet(false, true)) {
                concurrencyGate.release();
            }
        };
        try {
            return openStream(request, releasePermit);
        } catch (RuntimeException | Error failure) {
            releasePermit.run();
            throw failure;
        }
    }
    private SseEmitter openStream(AiStreamRequest request, Runnable releasePermit) {
        String requestId = UUID.randomUUID().toString();
        Timer.Sample totalTimer = Timer.start(meterRegistry);
        PreparedAiStream prepared;
        TokenStream tokenStream;
        try {
            prepared = promptService.prepare(request);
            tokenStream = assistant.answer(prepared.prompt());
        } catch (RuntimeException error) {
            // Count the request, then let Spring return its usual HTTP error
            recordOutcome(totalTimer, "error");
            throw error;
        }
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        // true once the request has ended, for any reason
        AtomicBoolean finished = new AtomicBoolean(false);
        AtomicBoolean firstToken = new AtomicBoolean(true);
        // stays null until the first token arrives
        AtomicReference<StreamingHandle> handle = new AtomicReference<>();
        Timer.Sample firstTokenTimer = Timer.start(meterRegistry);
        // Client disconnected or timed out: record once and stop the model
        Runnable abort = () -> {
            if (finished.compareAndSet(false, true)) {
                recordOutcome(totalTimer, "cancelled");
                StreamingHandle current = handle.get();
                // Release only once the model has stopped. Otherwise a later model callback releases.
                if (current != null && cancel(current)) {
                    releasePermit.run();
                }
            }
        };
        emitter.onCompletion(abort);
        emitter.onError(error -> abort.run());
        emitter.onTimeout(() -> {
            abort.run();
            emitter.complete();
        });
        try {
            tokenStream
                    .onPartialResponseWithContext((partial, context) -> {
                        handle.set(context.streamingHandle());
                        // The client may have left before the first token
                        if (finished.get()) {
                            if (cancel(context.streamingHandle())) {
                                releasePermit.run();
                            }
                            return;
                        }
                        if (firstToken.compareAndSet(true, false)) {
                            firstTokenTimer.stop(
                                    Timer.builder("productivity.ai.stream.time-to-first-token")
                                            .register(meterRegistry)
                            );
                        }
                        if (!send(emitter, "token",
                                new AiStreamEvent.Token(requestId, partial.text()))) {
                            abort.run();
                        }
                    })
                    .onCompleteResponse(response -> {
                        releasePermit.run();
                        // Claim the ending first, so a disconnect cannot record it too
                        if (!finished.compareAndSet(false, true)) {
                            return;
                        }
                        boolean sent =
                                send(emitter, "citations",
                                        new AiStreamEvent.Citations(requestId, prepared.citations()))
                                        && send(emitter, "done",
                                        new AiStreamEvent.Done(requestId));
                        recordOutcome(totalTimer, sent ? "success" : "cancelled");
                        if (sent) {
                            log.info("AI stream completed requestId={} outcome=success", requestId);
                        }
                        emitter.complete();
                    })
                    .onError(error -> {
                        releasePermit.run();
                        if (finished.compareAndSet(false, true)) {
                            recordOutcome(totalTimer, "error");
                            log.warn("AI stream failed requestId={} errorType={}",
                                    requestId, error.getClass().getSimpleName());
                            send(emitter, "error", new AiStreamEvent.Error(
                                    requestId,
                                    "AI_STREAM_FAILED",
                                    "The AI response could not be completed. Please retry."));
                            emitter.complete();
                        }
                    })
                    .start();
        } catch (RuntimeException error) {
            releasePermit.run();
            if (finished.compareAndSet(false, true)) {
                recordOutcome(totalTimer, "error");
                log.warn("AI stream not started requestId={} errorType={}",
                        requestId, error.getClass().getSimpleName());
                send(emitter, "error", new AiStreamEvent.Error(
                        requestId,
                        "AI_STREAM_FAILED",
                        "The AI response could not be started. Please retry."));
                emitter.complete();
            }
        }
        return emitter;
    }
    private boolean send(SseEmitter emitter, String event, Object payload) {
        try {
            emitter.send(
                    SseEmitter.event()
                            .name(event)
                            .data(payload, MediaType.APPLICATION_JSON)
            );
            return true;
        } catch (IOException disconnected) {
            return false;
        } catch (IllegalStateException failure) {
            // Already completed, or the payload could not be written.
            // Log the cause's type only, so no response text reaches the logs.
            Throwable cause = failure.getCause();
            log.warn("SSE send failed event={} cause={}", event,
                    cause == null ? "emitter completed" : cause.getClass().getSimpleName());
            return false;
        }
    }
    private boolean cancel(StreamingHandle handle) {
        try {
            handle.cancel();
            return true;
        } catch (RuntimeException failure) {
            // For example, a provider that does not support cancellation
            log.debug("Could not cancel stream errorType={}", failure.getClass().getSimpleName());
            return false;
        }
    }
    private void recordOutcome(Timer.Sample timer, String outcome) {
        timer.stop(
                Timer.builder("productivity.ai.stream.request")
                        .tag("outcome", outcome)
                        .register(meterRegistry)
        );
    }
}