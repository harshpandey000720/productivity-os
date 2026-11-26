package com.Harsh.Productivity.Os.ai.gateway;

import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.tools.TaskActionTools;
import com.Harsh.Productivity.Os.service.TaskService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RetrySafetyTest {

    interface Assistant {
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

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("alice@test.com", null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aGatewayRetryNeverStacksProposalsAndNeverWrites() {
        TaskService taskService = mock(TaskService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-10T00:00:00Z"), ZoneOffset.UTC);
        PendingActionService actions = new PendingActionService(taskService, clock);
        TaskActionTools tools = new TaskActionTools(taskService, actions, clock);

        AtomicInteger calls = new AtomicInteger();
        Assistant assistant = mock(Assistant.class);
        when(assistant.chat(any())).thenAnswer(inv -> {
            tools.proposeCreateTask("Prepare slides", null, "HIGH", "2026-11-20");   // the model proposes again on every attempt
            if (calls.incrementAndGet() == 1) {
                throw new RuntimeException("connection dropped", new ConnectException("refused"));
            }
            return "proposed";
        });
        AiGateway gateway = new AiGateway(List.of(new FakeProvider("p", assistant)),
                new AiProvidersProperties.Resilience(2, Duration.ofMillis(1), 10, 5, 50f, Duration.ofSeconds(30)));

        assertEquals("proposed", gateway.call(Assistant.class, ai -> ai.chat("create it")));

        assertEquals(2, calls.get());                                          // it really was retried
        assertEquals(1, actions.listPending("alice@test.com").size());         // but there is still one proposal
        verify(taskService, never()).addTask(any());                           // and nothing was written
    }
}