package com.Harsh.Productivity.Os.ai.tools;

import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.service.TaskService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Rules every tool the model can see must follow. Add new tool classes to toolObjects. */
class ToolContractTest {

    private record ToolMethod(Object target, Method method) {
    }

    private List<ToolMethod> tools;

    @BeforeEach
    void collect() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-10T00:00:00Z"), ZoneOffset.UTC);
        TaskService taskService = mock(TaskService.class);
        PendingActionService actions = new PendingActionService(taskService, clock);
        List<Object> toolObjects = List.of(new TaskQueryTools(taskService, clock), new TaskActionTools(taskService, actions, clock));
        tools = new ArrayList<>();
        for (Object target : toolObjects) {
            for (Method m : target.getClass().getDeclaredMethods()) {
                if (m.isAnnotationPresent(Tool.class)) {
                    tools.add(new ToolMethod(target, m));
                }
            }
        }
        SecurityContextHolder.clearContext();
    }

    @Test
    void thereAreToolsToCheck() {
        assertTrue(tools.size() >= 6);
    }

    @Test
    void everyToolHasADescriptionThatSaysWhenToUseIt() {
        for (ToolMethod t : tools) {
            String description = String.join(" ", t.method().getAnnotation(Tool.class).value());
            assertTrue(description.length() >= 40, t.method().getName() + " needs a real description");
        }
    }

    @Test
    void everyParameterIsDescribedAndNoneCarriesAnIdentity() {
        for (ToolMethod t : tools) {
            for (Parameter p : t.method().getParameters()) {
                P described = p.getAnnotation(P.class);
                assertNotNull(described, t.method().getName() + "." + p.getName() + " needs @P");
                assertFalse(described.value().isBlank(), t.method().getName() + "." + p.getName() + " needs a description");
                assertFalse(p.getName().toLowerCase().matches(".*(user|email|owner|tenant).*"),
                        t.method().getName() + "." + p.getName() + " must not accept an identity from the model");
            }
        }
    }

    @Test
    void everyToolRefusesToRunWithoutAnAuthenticatedUser() {
        for (ToolMethod t : tools) {
            Object[] allNulls = new Object[t.method().getParameterCount()];
            InvocationTargetException ex = assertThrows(InvocationTargetException.class,
                    () -> t.method().invoke(t.target(), allNulls), t.method().getName());
            assertInstanceOf(AiToolFailureException.class, ex.getCause(),
                    t.method().getName() + " must fail when nobody is signed in");
        }
    }
}