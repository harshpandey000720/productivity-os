package com.Harsh.Productivity.Os.ai.assistant;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.service.AiServices;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
class StreamingAssistantTest {
    @Test
    void streamsSeveralPartialResponsesInOrder() throws Exception {
        StreamingChatModel model = fakeModel(handler -> {
            handler.onPartialResponse("Hello ");
            handler.onPartialResponse("from ");
            handler.onPartialResponse("a stream.");
            handler.onCompleteResponse(ChatResponse.builder()
                    .aiMessage(AiMessage.from("Hello from a stream."))
                    .build());
        });
        List<String> partials = new ArrayList<>();
        CompletableFuture<ChatResponse> completed = new CompletableFuture<>();
        assistantFor(model).answer("Say hello.")
                .onPartialResponse(partials::add)
                .onCompleteResponse(completed::complete)
                .onError(completed::completeExceptionally)
                .start();
        ChatResponse response = completed.get(5, TimeUnit.SECONDS);
        assertEquals(List.of("Hello ", "from ", "a stream."), partials);
        assertEquals("Hello from a stream.", response.aiMessage().text());
    }
    @Test
    void reportsAStreamFailureAfterPartialOutput() throws Exception {
        StreamingChatModel model = fakeModel(handler -> {
            handler.onPartialResponse("Partial answer ");
            handler.onError(new IllegalStateException("simulated disconnect"));
        });

        List<String> partials = new ArrayList<>();
        CompletableFuture<Throwable> failed = new CompletableFuture<>();
        assistantFor(model).answer("Test a failure.")
                .onPartialResponse(partials::add)
                .onCompleteResponse(response -> failed.completeExceptionally(
                        new AssertionError("Expected the model stream to fail")))
                .onError(failed::complete)
                .start();
        Throwable error = failed.get(5, TimeUnit.SECONDS);
        assertEquals(List.of("Partial answer "), partials);
        assertInstanceOf(IllegalStateException.class, error);
    }
    private static StreamingAssistant assistantFor(StreamingChatModel model) {
        return AiServices.builder(StreamingAssistant.class)
                .streamingChatModel(model)
                .build();
    }
    private static StreamingChatModel fakeModel(Consumer<StreamingChatResponseHandler> script) {
        return new StreamingChatModel() {
            @Override
            public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
                script.accept(handler);
            }
        };
    }
}