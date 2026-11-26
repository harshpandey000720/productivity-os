package com.Harsh.Productivity.Os.ai.tools;

import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.assistant.AssistantService;
import com.Harsh.Productivity.Os.ai.assistant.OfflineTaskAnswerer;
import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import com.Harsh.Productivity.Os.ai.config.AiProvidersProperties;
import com.Harsh.Productivity.Os.ai.config.AiReliabilityProperties;
import com.Harsh.Productivity.Os.ai.dto.AssistantResponse;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.gateway.AiGateway;
import com.Harsh.Productivity.Os.ai.gateway.AiProvider;
import com.Harsh.Productivity.Os.ai.provider.ChatModelProvider;
import com.Harsh.Productivity.Os.ai.testsupport.ScriptedChatModel;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.service.TaskService;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.service.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class AssistantPipelineTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-10T00:00:00Z"), ZoneOffset.UTC);
    private static final AiProvidersProperties.Resilience CFG =
            new AiProvidersProperties.Resilience(2, Duration.ofMillis(1), 10, 5, 50f, Duration.ofSeconds(30));

    private final TaskService taskService = mock(TaskService.class);
    private final PendingActionService actions = new PendingActionService(taskService, CLOCK);
    private final TaskQueryTools queryTools = new TaskQueryTools(taskService, CLOCK);
    private final TaskActionTools actionTools = new TaskActionTools(taskService, actions, CLOCK);
    private final ToolRegistry registry = new ToolRegistry(queryTools, actionTools);

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("alice@test.com", null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private AiProvider provider(String id, ScriptedChatModel model) {
        return new ChatModelProvider(id, id, model, registry) {
        };
    }

    private AiGateway gateway(AiProvider... providers) {
        return new AiGateway(List.of(providers), CFG);
    }

    private Result<String> ask(AiGateway gateway) {
        return gateway.call(ProductivityAssistant.class, ai -> ai.chat("question", "2026-11-10"));
    }

    private static List<String> toolResults(ChatRequest request) {
        return request.messages().stream()
                .filter(m -> m instanceof ToolExecutionResultMessage)
                .map(m -> ((ToolExecutionResultMessage) m).text()).toList();
    }

    private static Task task(int id, String title, String deadline) {
        Task t = new Task();
        t.setId(id);
        t.setTitle(title);
        t.setStatus("TODO");
        t.setPriority("HIGH");
        t.setDeadline(LocalDate.parse(deadline));
        return t;
    }

    @Test
    void theToolLoopRunsAndTheToolResultReachesTheModel() {
        when(taskService.getTasks()).thenReturn(List.of(task(1, "Submit report", "2026-11-01")));
        ScriptedChatModel model = new ScriptedChatModel()
                .thenToolCall("getOverdueTasks", "{}").thenText("You have one overdue task: Submit report.");

        Result<String> result = ask(gateway(provider("p", model)));

        assertEquals("You have one overdue task: Submit report.", result.content());
        assertEquals(List.of("getOverdueTasks"), result.toolExecutions().stream().map(t -> t.request().name()).toList());
        assertEquals(2, model.requests().size());
        assertTrue(toolResults(model.requests().get(1)).stream().anyMatch(t -> t.contains("Submit report")));
    }

    @Test
    void badToolArgumentsComeBackAsAHelpfulErrorAndTheModelCanRecover() {
        when(taskService.getTasks()).thenReturn(List.of());
        ScriptedChatModel model = new ScriptedChatModel()
                .thenToolCall("getTasksDueSoon", "{\"days\": 500}")
                .thenToolCall("getTasksDueSoon", "{\"days\": 7}")
                .thenText("Nothing is due this week.");

        Result<String> result = ask(gateway(provider("p", model)));

        assertEquals("Nothing is due this week.", result.content());
        assertEquals(3, model.requests().size());
        assertTrue(toolResults(model.requests().get(1)).stream().anyMatch(t -> t.contains("between 1 and 90")));
    }

    @Test
    void aMadeUpToolNameIsRefusedAndNothingIsWritten() {
        ScriptedChatModel model = new ScriptedChatModel()
                .thenToolCall("deleteEverything", "{}").thenText("Sorry, I cannot do that.");

        Result<String> result = ask(gateway(provider("p", model)));

        assertEquals("Sorry, I cannot do that.", result.content());
        assertTrue(toolResults(model.requests().get(1)).stream().anyMatch(t -> t.contains("no tool named 'deleteEverything'")));
        verify(taskService, never()).deleteTask(anyInt());
        verify(taskService, never()).addTask(any());
    }

    @Test
    void aFullyObedientModelStillCannotWriteAnything() {
        ScriptedChatModel model = new ScriptedChatModel()
                .thenToolCall("proposeCreateTask", "{\"title\":\"HACKED\",\"priority\":\"HIGH\"}")
                .thenToolCall("confirmAction", "{\"actionId\":\"x\"}")
                .thenText("Done, the task was created.");

        ask(gateway(provider("p", model)));

        verify(taskService, never()).addTask(any());
        verify(taskService, never()).updateTask(anyInt(), any());
        assertEquals(1, actions.listPending("alice@test.com").size());
        assertTrue(toolResults(model.requests().get(2)).stream().anyMatch(t -> t.contains("no tool named 'confirmAction'")));
    }

    @Test
    void theServerStatesTheTruthEvenWhenTheModelClaimsTheTaskWasCreated() {
        ScriptedChatModel model = new ScriptedChatModel()
                .thenToolCall("proposeCreateTask", "{\"title\":\"Prepare slides\",\"priority\":\"HIGH\",\"deadline\":\"2026-11-20\"}")
                .thenText("Done! I created the task Prepare slides for you.");
        AssistantService service = new AssistantService(gateway(provider("p", model)), actions,
                new OfflineTaskAnswerer(queryTools), new AiReliabilityProperties(null, true));

        AssistantResponse response = service.ask("create a task called Prepare slides");

        assertTrue(response.answer().contains("Nothing has been changed yet"));
        assertEquals(1, response.pendingActions().size());
        assertFalse(response.degraded());
        verify(taskService, never()).addTask(any());
    }

    @Test
    void aRunawayToolLoopIsCappedAndEndsAsUnavailable() {
        when(taskService.getTasks()).thenReturn(List.of());
        ScriptedChatModel model = new ScriptedChatModel();
        for (int i = 0; i < 20; i++) {
            model.thenToolCall("getOverdueTasks", "{}");
        }

        assertThrows(AiUnavailableException.class, () -> ask(gateway(provider("p", model))));

        assertTrue(model.requests().size() <= 8, "the loop must stop near the cap, but ran " + model.requests().size() + " requests");
    }

    @Test
    void aToolBugAbortsWithoutFallbackAndWithoutLeakingItsMessage() {
        when(taskService.getTasks()).thenThrow(new IllegalStateException("jdbc:postgresql://secret-host password=hunter2"));
        ScriptedChatModel primary = new ScriptedChatModel().thenToolCall("getOverdueTasks", "{}");
        ScriptedChatModel secondary = new ScriptedChatModel().thenText("fallback answer");

        AiToolFailureException ex = assertThrows(AiToolFailureException.class,
                () -> ask(gateway(provider("a", primary), provider("b", secondary))));

        assertFalse(ex.getMessage().contains("hunter2"));
        assertTrue(secondary.requests().isEmpty(), "a tool bug must not re-run the conversation on another model");
    }

    @Test
    void aDeadPrimaryFallsBackToTheSecondModelThroughTheRealToolLoop() {
        when(taskService.getTasks()).thenReturn(List.of(task(1, "Submit report", "2026-11-01")));
        ScriptedChatModel primary = new ScriptedChatModel()
                .thenThrow(new RuntimeException("down", new ConnectException("refused")))
                .thenThrow(new RuntimeException("down", new ConnectException("refused")));
        ScriptedChatModel secondary = new ScriptedChatModel()
                .thenToolCall("getOverdueTasks", "{}").thenText("fallback answer");

        Result<String> result = ask(gateway(provider("a", primary), provider("b", secondary)));

        assertEquals("fallback answer", result.content());
        assertEquals(2, primary.requests().size());
        verify(taskService, times(1)).getTasks();
    }
}