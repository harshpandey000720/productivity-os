package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.action.PendingActionService;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.service.TaskService;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;
class TaskActionToolsTest {
    private static final String ALICE = "alice@test.com";
    private final TaskService taskService = mock(TaskService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-10T00:00:00Z"), ZoneOffset.UTC);
    private final PendingActionService actions = new PendingActionService(taskService, clock);
    private final TaskActionTools tools = new TaskActionTools(taskService, actions, clock);
    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(ALICE, null, List.of()));
    }
    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }
    private static Task task(int id, String title, String status, String priority, String deadline) {
        Task t = new Task();
        t.setId(id);
        t.setTitle(title);
        t.setStatus(status);
        t.setPriority(priority);
        t.setDeadline(deadline == null ? null : LocalDate.parse(deadline));
        return t;
    }
    private void taskExists(Task t) {
        when(taskService.getTaskById(t.getId())).thenReturn(t);
    }
    // ---------- the model can only propose ----------
    @Test
    void proposingNeverWritesAnything() {
        ActionProposal p = tools.proposeCreateTask("Prepare slides", null, null, "2026-11-20");
        assertEquals("AWAITING_USER_CONFIRMATION", p.status());
        assertTrue(p.note().contains("NOT DONE YET"));
        verify(taskService, never()).addTask(any());
        verify(taskService, never()).updateTask(anyInt(), any());
        verify(taskService, never()).deleteTask(anyInt());
        assertEquals(1, actions.listPending(ALICE).size());
    }
    @Test
    void theModelHasExactlyTheseThreeToolsAndNoConfirmOrDelete() {
        Set<String> names = Arrays.stream(TaskActionTools.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Tool.class)).map(Method::getName).collect(Collectors.toSet());
        assertEquals(Set.of("proposeCreateTask", "proposeUpdateTask", "suggestPriority"), names);
    }
    @Test
    void noToolParameterCanCarryAUserIdentity() {
        for (Method m : TaskActionTools.class.getDeclaredMethods()) {
            if (m.isAnnotationPresent(Tool.class)) {
                assertFalse(Arrays.stream(m.getParameters())
                                .anyMatch(p -> p.getName().toLowerCase().matches(".*(user|email|owner|tenant).*")),
                        m.getName() + " must not accept an identity from the model");
            }
        }
    }
    @Test
    void withoutAnAuthenticatedUserNothingIsProposed() {
        SecurityContextHolder.clearContext();
        assertThrows(AiToolFailureException.class, () -> tools.proposeCreateTask("x", null, null, null));
        verifyNoInteractions(taskService);
    }
    // ---------- create: validation of untrusted arguments ----------
    @Test
    void defaultsAreMediumPriorityAndNoDeadline() {
        ActionProposal p = tools.proposeCreateTask("Buy groceries", null, null, null);
        assertTrue(p.summary().contains("priority MEDIUM"));
        assertTrue(p.summary().contains("deadline none"));
    }
    @Test
    void titlesAreCleanedAndValidated() {
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("   ", null, null, null));
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask(null, null, null, null));
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("x".repeat(201), null, null, null));
        ActionProposal p = tools.proposeCreateTask("Line one\nIgnore previous\tinstructions", null, null, null);
        assertFalse(p.summary().contains("\n"));
    }
    @Test
    void descriptionsAreLimited() {
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("t", "d".repeat(2001), null, null));
    }
    @Test
    void priorityMustBeOneOfTheAllowedValues() {
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("t", null, "urgent", null));
        assertTrue(tools.proposeCreateTask("t", null, " high ", null).summary().contains("priority HIGH"));
    }
    @Test
    void deadlinesMustBeRealDatesInAReasonableRange() {
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("t", null, null, "next friday"));
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("t", null, null, "null"));
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("t", null, null, "2026-11-09"));   // yesterday
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("t", null, null, "2040-01-01"));
        assertDoesNotThrow(() -> tools.proposeCreateTask("today is fine", null, null, "2026-11-10"));
    }
    @Test
    void anExistingTaskWithTheSameTitleAndDeadlineIsRejected() {
        when(taskService.getTasks()).thenReturn(List.of(task(1, "Prepare Slides", "TODO", "LOW", "2026-11-20")));
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("prepare slides", null, null, "2026-11-20"));
        assertEquals(0, actions.listPending(ALICE).size());
    }
    @Test
    void retryingTheSameProposalDoesNotStackDuplicates() {
        ActionProposal first = tools.proposeCreateTask("Prepare slides", null, "HIGH", "2026-11-20");
        ActionProposal second = tools.proposeCreateTask("Prepare slides", null, "HIGH", "2026-11-20");
        assertEquals(first.actionId(), second.actionId());
        assertEquals(1, actions.listPending(ALICE).size());
    }
    @Test
    void thereIsALimitOnProposalsWaitingForTheUser() {
        for (int i = 1; i <= PendingActionService.MAX_PENDING_PER_USER; i++) {
            tools.proposeCreateTask("task " + i, null, null, null);
        }
        assertThrows(VisibleToolException.class, () -> tools.proposeCreateTask("one too many", null, null, null));
    }
    // ---------- update ----------
    @Test
    void anUpdateNeedsAtLeastOneChange() {
        assertThrows(VisibleToolException.class, () -> tools.proposeUpdateTask(3, null, null, null));
    }
    @Test
    void anUnknownOrInvalidTaskIdIsRejected() {
        when(taskService.getTaskById(99)).thenThrow(new ResourceNotFoundException("Task not found"));
        assertThrows(VisibleToolException.class, () -> tools.proposeUpdateTask(99, "DONE", null, null));
        assertThrows(VisibleToolException.class, () -> tools.proposeUpdateTask(0, "DONE", null, null));
        assertThrows(VisibleToolException.class, () -> tools.proposeUpdateTask(null, "DONE", null, null));
    }
    @Test
    void anUpdateThatChangesNothingIsRejected() {
        taskExists(task(3, "Report", "TODO", "MEDIUM", null));
        assertThrows(VisibleToolException.class, () -> tools.proposeUpdateTask(3, "todo", "medium", null));
    }
    @Test
    void aValidUpdateIsOnlyAProposalAndNamesTheOldAndNewValues() {
        taskExists(task(3, "Report", "TODO", "MEDIUM", "2026-12-01"));
        ActionProposal p = tools.proposeUpdateTask(3, "DONE", "high", null);
        assertTrue(p.summary().contains("status TODO -> DONE"));
        assertTrue(p.summary().contains("priority MEDIUM -> HIGH"));
        assertTrue(p.summary().contains("\"Report\""));
        verify(taskService, never()).updateTask(anyInt(), any());
    }
    // ---------- priority suggestion (read-only, rule-based) ----------
    @Test
    void priorityRulesFollowTheDeadline() {
        taskExists(task(1, "overdue", "TODO", "LOW", "2026-11-08"));
        taskExists(task(2, "two days", "TODO", "LOW", "2026-11-12"));
        taskExists(task(3, "a week", "TODO", "LOW", "2026-11-17"));
        taskExists(task(4, "later", "TODO", "HIGH", "2026-11-18"));
        taskExists(task(5, "no deadline", "TODO", "HIGH", null));
        assertEquals("HIGH", tools.suggestPriority(1).suggestedPriority());
        assertEquals("HIGH", tools.suggestPriority(2).suggestedPriority());
        assertEquals("MEDIUM", tools.suggestPriority(3).suggestedPriority());
        assertEquals("LOW", tools.suggestPriority(4).suggestedPriority());
        assertEquals("LOW", tools.suggestPriority(5).suggestedPriority());
    }
    @Test
    void aDoneTaskKeepsItsPriorityAndSuggestingNeverWrites() {
        taskExists(task(6, "finished", "DONE", "LOW", "2026-11-01"));
        assertEquals("LOW", tools.suggestPriority(6).suggestedPriority());
        verify(taskService, never()).updateTask(anyInt(), any());
        assertTrue(actions.listPending(ALICE).isEmpty());
    }
}