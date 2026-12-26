package com.Harsh.Productivity.Os.ai.service;
import com.Harsh.Productivity.Os.ai.assistant.StreamingAssistant;
import com.Harsh.Productivity.Os.ai.dto.AiStreamRequest;
import com.Harsh.Productivity.Os.ai.dto.PreparedAiStream;
import com.Harsh.Productivity.Os.ai.rag.StreamingRagPromptService;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.StreamingHandle;
import dev.langchain4j.service.TokenStream;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
@SuppressWarnings("unchecked")
class AiStreamServiceTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final StreamingAssistant assistant = mock(StreamingAssistant.class);
    private final StreamingRagPromptService prompts = mock(StreamingRagPromptService.class);
    private final AiStreamRequest request = mock(AiStreamRequest.class);
    private final PreparedAiStream prepared = mock(PreparedAiStream.class);
    private final TokenStream tokens = mock(TokenStream.class, RETURNS_SELF);
    private final StreamingHandle handle = mock(StreamingHandle.class);
    private final AiStreamService service = new AiStreamService(assistant, prompts, registry);
    private final List<String> sent = new ArrayList<>();
    private boolean disconnected;
    private MockedConstruction<SseEmitter> emitters;
    // captured by start()
    private SseEmitter emitter;
    private BiConsumer<PartialResponse, PartialResponseContext> onToken;
    private Consumer<ChatResponse> onComplete;
    private Consumer<Throwable> onModelError;
    private Runnable onEmitterCompletion;
    private Runnable onEmitterTimeout;
    @BeforeEach
    void setUp() {
        when(prompts.prepare(request)).thenReturn(prepared);
        when(prepared.prompt()).thenReturn("question");
        when(prepared.citations()).thenReturn(List.of());
        when(assistant.answer("question")).thenReturn(tokens);
        emitters = mockConstruction(SseEmitter.class, (mock, context) ->
                doAnswer(call -> {
                    if (disconnected) {
                        throw new IOException("client closed");
                    }
                    SseEmitter.SseEventBuilder event = call.getArgument(0);
                    String text = event.build().iterator().next().getData().toString();
                    sent.add(text.lines().findFirst().orElse("").replace("event:", ""));
                    return null;
                }).when(mock).send(any(SseEmitter.SseEventBuilder.class)));
    }
    @AfterEach
    void tearDown() {
        emitters.close();
    }
    // 1. Normal response
    @Test
    void normalResponseEndsWithCitationsAndDone() {
        start();
        token("Hi");
        onComplete.accept(null);
        assertEquals(List.of("token", "citations", "done"), sent);
        verify(emitter).complete();
        assertOneOutcome("success");
    }
    // 2. Client closes mid-stream
    @Test
    void disconnectMidStreamStopsOutput() {
        start();
        token("one");
        disconnected = true;
        token("two");
        disconnected = false; // even a writable emitter must get nothing now
        token("three");
        onComplete.accept(null);
        assertEquals(List.of("token"), sent);
        verify(handle, atLeastOnce()).cancel();
        assertOneOutcome("cancelled");
    }
    // 3a. Disconnect found by the first write
    @Test
    void disconnectFoundOnFirstTokenCancels() {
        start();
        disconnected = true;
        token("first");
        assertEquals(List.of(), sent);
        verify(handle).cancel();
        assertOneOutcome("cancelled");
    }
    // 3b. Container reports the disconnect before any token
    @Test
    void disconnectReportedBeforeFirstTokenCancelsWhenItArrives() {
        start();
        onEmitterCompletion.run();
        verify(handle, never()).cancel(); // no handle yet
        token("late");
        assertEquals(List.of(), sent);
        verify(handle).cancel();
        assertOneOutcome("cancelled");
    }
    // 4. Model failure
    @Test
    void modelFailureSendsErrorEvent() {
        start();
        token("partial");
        onModelError.accept(new RuntimeException("boom"));
        assertEquals(List.of("token", "error"), sent);
        verify(emitter).complete();
        assertOneOutcome("error");
    }
    // 5. One outcome, whatever fires afterwards
    @Test
    void lateCallbacksDoNotRecordAgain() {
        start();
        onComplete.accept(null);
        onEmitterTimeout.run();
        onEmitterCompletion.run();
        onModelError.accept(new RuntimeException("late"));
        assertOneOutcome("success");
    }
    @Test
    void timeoutRecordsOnce() {
        start();
        onEmitterTimeout.run();
        onEmitterCompletion.run();
        assertOneOutcome("cancelled");
    }
    @Test
    void retrievalFailureRecordsOnce() {
        when(prompts.prepare(request)).thenThrow(new IllegalStateException("retrieval down"));
        assertThrows(IllegalStateException.class, () -> service.stream(request));
        assertOneOutcome("error");
    }
    @Test
    void startFailureSendsErrorAndRecordsOnce() {
        doThrow(new IllegalStateException("cannot start")).when(tokens).start();
        service.stream(request);
        assertEquals(List.of("error"), sent);
        assertOneOutcome("error");
    }
    private void start() {
        emitter = service.stream(request);
        ArgumentCaptor<BiConsumer<PartialResponse, PartialResponseContext>> partial = ArgumentCaptor.forClass(BiConsumer.class);
        ArgumentCaptor<Consumer<ChatResponse>> complete = ArgumentCaptor.forClass(Consumer.class);
        ArgumentCaptor<Consumer<Throwable>> error = ArgumentCaptor.forClass(Consumer.class);
        ArgumentCaptor<Runnable> completion = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Runnable> timeout = ArgumentCaptor.forClass(Runnable.class);
        verify(tokens).onPartialResponseWithContext(partial.capture());
        verify(tokens).onCompleteResponse(complete.capture());
        verify(tokens).onError(error.capture());
        verify(emitter).onCompletion(completion.capture());
        verify(emitter).onTimeout(timeout.capture());
        onToken = partial.getValue();
        onComplete = complete.getValue();
        onModelError = error.getValue();
        onEmitterCompletion = completion.getValue();
        onEmitterTimeout = timeout.getValue();
    }
    private void token(String text) {
        onToken.accept(new PartialResponse(text), new PartialResponseContext(handle));
    }
    private void assertOneOutcome(String outcome) {
        var timers = registry.find("productivity.ai.stream.request").timers();
        assertEquals(1, timers.stream().mapToLong(Timer::count).sum());
        assertEquals(1, registry.get("productivity.ai.stream.request")
                .tag("outcome", outcome).timer().count());
    }
}