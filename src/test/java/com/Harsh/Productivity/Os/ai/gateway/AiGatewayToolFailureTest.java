package com.Harsh.Productivity.Os.ai.gateway;

import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiGatewayToolFailureTest {

    private static final AiProvidersProperties.Resilience CFG =
            new AiProvidersProperties.Resilience(2, Duration.ofMillis(1), 4, 2, 50f, Duration.ofSeconds(30));

    private final ProductivityAssistant primary = mock(ProductivityAssistant.class);
    private final ProductivityAssistant secondary = mock(ProductivityAssistant.class);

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

    private AiGateway gateway() {
        return new AiGateway(List.of(new FakeProvider("primary", primary), new FakeProvider("secondary", secondary)), CFG);
    }

    @Test
    void aToolFailureIsNotRetriedAndDoesNotFallBack() {
        when(primary.chat(any(), any())).thenThrow(new RuntimeException("wrapped by the library", new AiToolFailureException("tool broke")));
        AiGateway gateway = gateway();

        assertThrows(AiToolFailureException.class,
                () -> gateway.call(ProductivityAssistant.class, ai -> ai.chat("q", "2026-11-10")));

        verify(primary, times(1)).chat(any(), any());
        verifyNoInteractions(secondary);
    }

    @Test
    void repeatedToolFailuresNeverOpenTheCircuit() {
        when(primary.chat(any(), any())).thenThrow(new AiToolFailureException("tool broke"));
        AiGateway gateway = gateway();

        for (int i = 0; i < 5; i++) {
            assertThrows(AiToolFailureException.class,
                    () -> gateway.call(ProductivityAssistant.class, ai -> ai.chat("q", "2026-11-10")));
        }

        assertEquals("CLOSED", gateway.circuitState("primary"));
    }

    @Test
    void classifierRecognisesAToolFailureAnywhereInTheCauseChain() {
        Throwable wrapped = new RuntimeException("outer", new IllegalStateException("middle", new AiToolFailureException("inner")));
        assertEquals(AiFailure.TOOL_FAILURE, AiFailureClassifier.classify(wrapped));
    }
}