package com.Harsh.Productivity.Os.ai.assistant;

import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.config.AiReliabilityProperties;
import com.Harsh.Productivity.Os.ai.dto.AssistantResponse;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.gateway.AiProvider;
import com.Harsh.Productivity.Os.ai.tools.TaskListResult;
import com.Harsh.Productivity.Os.ai.tools.TaskQueryTools;
import com.Harsh.Productivity.Os.ai.tools.TaskView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AssistantServiceFallbackTest {

    private static final AiProvidersProperties.Resilience CFG =
            new AiProvidersProperties.Resilience(2, Duration.ofMillis(1), 4, 2, 50f, Duration.ofSeconds(30));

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

    private final PendingActionService pending = mock(PendingActionService.class);
    private final TaskQueryTools queryTools = mock(TaskQueryTools.class);
    private final OfflineTaskAnswerer offline = new OfflineTaskAnswerer(queryTools);

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("alice@test.com", null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private AssistantService service(AiGateway gateway, boolean fallbackEnabled) {
        return new AssistantService(gateway, pending, offline, new AiReliabilityProperties(null, fallbackEnabled));
    }

    @Test
    void simpleReadQuestionsAreAnsweredByRulesWhenTheAiIsDown() {
        when(queryTools.getOverdueTasks()).thenReturn(new TaskListResult(1, 1, TaskListResult.NOTICE,
                List.of(new TaskView(1, "Report", "TODO", "HIGH", "2026-11-01", -9L, ""))));

        AssistantResponse response = service(new AiGateway(List.of(), CFG), true).ask("What tasks are overdue?");

        assertTrue(response.degraded());
        assertTrue(response.answer().contains("simple rules"));
        assertTrue(response.answer().contains("Report"));
        assertEquals(List.of("offline-rules"), response.toolsUsed());
    }

    @Test
    void otherQuestionsStillGetTheControlledUnavailableError() {
        assertThrows(AiUnavailableException.class, () -> service(new AiGateway(List.of(), CFG), true).ask("write me a poem"));
        verifyNoInteractions(queryTools);
    }

    @Test
    void theFallbackCanBeSwitchedOff() {
        assertThrows(AiUnavailableException.class, () -> service(new AiGateway(List.of(), CFG), false).ask("What tasks are overdue?"));
        verifyNoInteractions(queryTools);
    }

    @Test
    void aToolBugIsNeverHiddenBehindAnOfflineAnswer() {
        ProductivityAssistant broken = mock(ProductivityAssistant.class);
        when(broken.chat(any(), any())).thenThrow(new AiToolFailureException("tool broke"));
        AiGateway gateway = new AiGateway(List.of(new FakeProvider("p", broken)), CFG);

        assertThrows(AiToolFailureException.class, () -> service(gateway, true).ask("What tasks are overdue?"));
        verifyNoInteractions(queryTools);
    }
}