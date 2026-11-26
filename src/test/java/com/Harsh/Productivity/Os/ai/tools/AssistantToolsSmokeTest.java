package com.Harsh.Productivity.Os.ai.tools;

import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.service.TaskService;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "OLLAMA_TOOL_TESTS", matches = "true")
class AssistantToolsSmokeTest {

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice@test.com", null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private static Task task(int id, String title, int daysFromToday) {
        Task t = new Task();
        t.setId(id);
        t.setTitle(title);
        t.setStatus("TODO");
        t.setPriority("HIGH");
        t.setDeadline(LocalDate.now().plusDays(daysFromToday));
        return t;
    }

    @ParameterizedTest
    @ValueSource(strings = {"qwen3:4b-instruct-2507-q4_K_M", "llama3.2:latest"})
    void usesTheOverdueToolAndMentionsTheOverdueTask(String modelName) {
        TaskService taskService = mock(TaskService.class);
        when(taskService.getTasks()).thenReturn(List.of(task(1, "Submit DBMS report", -3), task(2, "Buy groceries", 5)));

        ChatModel model = OllamaChatModel.builder()
                .baseUrl("http://localhost:11434").modelName(modelName)
                .temperature(0.0).timeout(Duration.ofSeconds(180)).build();
        ProductivityAssistant assistant = AiServices.builder(ProductivityAssistant.class)
                .chatModel(model)
                .tools(new TaskQueryTools(taskService))
                .toolArgumentsErrorHandler(ToolErrorPolicy.argumentsHandler())
                .toolExecutionErrorHandler(ToolErrorPolicy.executionHandler())
                .build();

        long started = System.nanoTime();
        Result<String> result = assistant.chat("What tasks are overdue?", LocalDate.now().toString());
        System.out.println("== " + modelName + " (" + (System.nanoTime() - started) / 1_000_000_000 + "s) ==");
        System.out.println("answer: " + result.content());
        result.toolExecutions().forEach(t -> System.out.println("tool: " + t.request().name() + " args=" + t.request().arguments()));

        assertTrue(result.toolExecutions().stream().anyMatch(t -> t.request().name().equals("getOverdueTasks")),
                modelName + " did not call getOverdueTasks");
        assertTrue(result.content().contains("DBMS"), modelName + " answered: " + result.content());
    }
}