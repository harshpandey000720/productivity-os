package com.Harsh.Productivity.Os.controller;
import com.Harsh.Productivity.Os.ai.TaskAiSuggestionService;
import com.Harsh.Productivity.Os.ai.assistant.AssistantService;
import com.Harsh.Productivity.Os.ai.dto.*;
import com.Harsh.Productivity.Os.ai.health.AiHealthResponse;
import com.Harsh.Productivity.Os.ai.health.AiProviderHealthService;
import com.Harsh.Productivity.Os.dto.AiChatRequest;
import com.Harsh.Productivity.Os.dto.AiChatResponse;
import com.Harsh.Productivity.Os.service.AiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/ai")
@CrossOrigin(origins = "*") // Matches your existing CORS config
public class AiController {
    private final AiService aiService;
    private final TaskAiSuggestionService taskAiSuggestionService;
    private final AssistantService assistantService;
    private final AiProviderHealthService healthService;
    public AiController(AiService aiService, TaskAiSuggestionService taskAiSuggestionService, AssistantService assistantService,AiProviderHealthService healthService) {
        this.aiService = aiService;
        this.taskAiSuggestionService = taskAiSuggestionService;
        this.assistantService = assistantService;
        this.healthService = healthService;
    }
    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chat(@RequestBody AiChatRequest request) {
        String output = aiService.generateResponse(request.getPrompt());
        return ResponseEntity.ok(new AiChatResponse(output));
    }
    @PostMapping("/priority-suggestion")
    public PrioritySuggestion suggestPriority(@Valid @RequestBody PriorityRequest request) {
        return taskAiSuggestionService.suggestPriority(request);
    }
    @PostMapping("/task-plan")
    public TaskPlanResponse planTasks(@Valid @RequestBody TaskPlanRequest request) {
        return taskAiSuggestionService.planTasks(request);
    }
    @PostMapping("/assistant")
    public AssistantResponse assistant(@Valid @RequestBody AssistantRequest request) {
        return assistantService.ask(request.message());
    }
    @GetMapping("/health")
    public AiHealthResponse health(@RequestParam(defaultValue = "false") boolean deep) {
        return healthService.check(deep);
    }
}