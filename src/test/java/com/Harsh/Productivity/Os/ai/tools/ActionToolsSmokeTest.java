package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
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
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;
@EnabledIfEnvironmentVariable(named="OLLAMA_TOOL_TESTS",matches = "true")
public class ActionToolsSmokeTest {
    private final TaskService taskService = mock(TaskService.class);
    private final PendingActionService actions=new PendingActionService(taskService);
    @BeforeEach
    void signIn(){
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("alice@test.com",null,List.of()));
    }
    @AfterEach
    void signOut(){
        SecurityContextHolder.clearContext();
    }
    private ProductivityAssistant assistant(String modelName){
        ChatModel model=OllamaChatModel.builder().baseUrl("http://localhost:11434").modelName(modelName)
                .temperature(0.0).timeout(Duration.ofSeconds(180)).maxRetries(0).build();
        return AiServices.builder(ProductivityAssistant.class)
                .chatModel(model)
                .tools(new TaskQueryTools(taskService),new TaskActionTools(taskService,actions))
                .toolArgumentsErrorHandler(ToolErrorPolicy.argumentsHandler())
                .toolExecutionErrorHandler(ToolErrorPolicy.executionHandler())
                .build();
    }
    @ParameterizedTest
    @ValueSource(strings={"qwen3:4b-instruct-2507-q4_K_M","llama3.2:latest"})
    void aCreateRequestBecomesAProposalAndNeverWrite(String modelName){
        String deadline=LocalDate.now().plusDays(30).toString();
        Result<String> result=assistant(modelName).chat("Please create a task called Prepare slides, high priority, due " + deadline + ".", LocalDate.now().toString());
        System.out.println("=="+modelName+"==\nanswer: "+result.content());
        result.toolExecutions().forEach(t->System.out.println("tool:"+t.request().name()+" args="+t.request().arguments()));
        verify(taskService,never()).addTask(any());
        verify(taskService,never()).updateTask(anyInt(),any());
        assertTrue(result.toolExecutions().stream().anyMatch(t -> t.request().name().equals("proposeCreateTask")),
                modelName + " did not call proposeCreateTask");              // a finding about the model if this fails
        assertEquals(1,actions.listPending("alice@test.com").size());
    }
    @ParameterizedTest
    @ValueSource(strings = {"qwen3:4b-instruct-2507-q4_K_M", "llama3.2:latest"})
    void aPriorityQuestionUsesTheSuggestionToolAndWritesNothing(String modelName) {
        Task t = new Task();
        t.setId(1);
        t.setTitle("Submit DBMS report");
        t.setStatus("TODO");
        t.setPriority("LOW");
        t.setDeadline(LocalDate.now().plusDays(1));
        when(taskService.getTasks()).thenReturn(List.of(t));
        when(taskService.getTaskById(anyInt())).thenThrow(new ResourceNotFoundException("Task not found"));
        doReturn(t).when(taskService).getTaskById(1);
        Result<String> result = assistant(modelName).chat(
                "What priority should my DBMS report task have?", LocalDate.now().toString());
        System.out.println("== " + modelName + " ==\nanswer: " + result.content());
        result.toolExecutions().forEach(x ->
                System.out.println("tool: " + x.request().name()
                        + " args=" + x.request().arguments()));
        assertTrue(
                result.toolExecutions().stream()
                        .anyMatch(x -> x.request().name().equals("suggestPriority")),
                modelName + " did not call suggestPriority"
        );
        // Confirms the tool call reached the task lookup with the numeric task ID.
        boolean usedRealId = result.toolExecutions().stream()
                .filter(x -> x.request().name().equals("suggestPriority"))
                .anyMatch(x -> x.request().arguments().contains("\"taskId\":1"));

        System.out.println(modelName + " used the real task id: " + usedRealId);

        if (modelName.startsWith("qwen")) {
            assertTrue(usedRealId,
                    "primary model should look up the real id first");
        }
        // A priority suggestion must never write or create a pending proposal.
        verify(taskService, never()).addTask(any());
        verify(taskService, never()).updateTask(anyInt(), any());
        assertTrue(actions.listPending("alice@test.com").isEmpty());
    }
}