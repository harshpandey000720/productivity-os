package com.Harsh.Productivity.Os.ai.controller;
import com.Harsh.Productivity.Os.ai.dto.AiStreamRequest;
import com.Harsh.Productivity.Os.ai.service.AiStreamService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
@RestController
@RequestMapping("/api/ai")
public class AiStreamController {
    private final AiStreamService aiStreamService;
    public AiStreamController(AiStreamService aiStreamService) {
        this.aiStreamService = aiStreamService;
    }
    @PostMapping(value = "/stream", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody AiStreamRequest request) {
        return aiStreamService.stream(request);
    }
}