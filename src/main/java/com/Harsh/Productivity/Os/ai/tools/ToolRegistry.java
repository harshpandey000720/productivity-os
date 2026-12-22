package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.assistant.ProductivityAssistant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;
@Component
public class ToolRegistry {
    private final Map<Class<?>, List<Object>> toolsBYService;
    @Autowired
    public ToolRegistry(TaskQueryTools taskQueryTools, TaskActionTools taskActionTools, DocumentSearchTools documentTools) {
        this(Map.of(ProductivityAssistant.class, List.of(taskQueryTools, taskActionTools, documentTools)));
    }

    public ToolRegistry(TaskQueryTools taskQueryTools, TaskActionTools taskActionTools) {
        this(Map.of(ProductivityAssistant.class, List.of(taskQueryTools, taskActionTools)));
    }
    private ToolRegistry(Map<Class<?>, List<Object>> toolsBYService) {
        this.toolsBYService = toolsBYService;
    }
    public static ToolRegistry empty() {
        return new ToolRegistry(Map.of());
    }
    public List<Object> toolsFor(Class<?> serviceType) {
        return toolsBYService.getOrDefault(serviceType, List.of());
    }
}
