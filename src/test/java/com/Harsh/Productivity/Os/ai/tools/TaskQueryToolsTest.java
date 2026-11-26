package com.Harsh.Productivity.Os.ai.tools;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.entity.Task;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
        import static org.mockito.Mockito.*;
public class TaskQueryToolsTest {
    private final TaskService taskService = mock(TaskService.class);
    private final Clock clock=Clock.fixed(Instant.parse("2026-11-10T00:00:00Z"),ZoneOffset.UTC);
    private final TaskQueryTools tools = new TaskQueryTools(taskService,clock);
    @BeforeEach
    void signIn(){
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("y453@gmail.com", null,List.of()));
    }
    @AfterEach
    void signOut(){
        SecurityContextHolder.clearContext();
    }
    private static Task task(int id, String title, String status, String priority, String deadline) {
        Task t=new Task();
        t.setId(id);
        t.setTitle(title);
        t.setStatus(status);
        t.setPriority(priority);
        t.setDeadline(deadline==null?null:LocalDate.parse(deadline));
        return t;
    }
    private void given(Task... tasks){
        when(taskService.getTasks()).thenReturn(List.of(tasks));
    }
    private static List<Integer> ids(TaskListResult result){
        return result.tasks().stream().map(TaskView::id).toList();
    }
    @Test
    void overdueExcludesDoneFutureTodayAndUndatedTasks() {
        given(task(1, "overdue", "TODO", "HIGH", "2026-11-01"),
                task(2, "overdue but done", "DONE", "LOW", "2026-11-02"),
                task(3, "due today", "TODO", "LOW", "2026-11-10"),
                task(4, "future", "TODO", "LOW", "2026-11-20"),
                task(5, "no deadline", "TODO", "LOW", null));
        TaskListResult result = tools.getOverdueTasks();
        assertEquals(List.of(1), ids(result));
        assertEquals(-9L, result.tasks().get(0).daysUntilDeadLine());
    }
    @Test
    void overdueTasksAreSortedMostOverdueFirst() {
        given(task(1, "a", "TODO", "LOW", "2026-11-08"), task(2, "b", "TODO", "LOW", "2026-10-01"));
        assertEquals(List.of(2, 1), ids(tools.getOverdueTasks()));
    }
    @Test
    void dueSoonDefaultsToSevenDaysIncludesTodayAndSkipsDoneAndOverdue() {
        given(task(1, "today", "TODO", "LOW", "2026-11-10"),
                task(2, "day seven", "IN_PROGRESS", "LOW", "2026-11-17"),
                task(3, "day eight", "TODO", "LOW", "2026-11-18"),
                task(4, "overdue", "TODO", "LOW", "2026-11-09"),
                task(5, "done", "DONE", "LOW", "2026-11-12"));

        assertEquals(List.of(1, 2), ids(tools.getTasksDueSoon(null)));
    }
    @Test
    void dueSoonHonoursTheRequestedWindow() {
        given(task(1, "in three", "TODO", "LOW", "2026-11-13"), task(2, "in ten", "TODO", "LOW", "2026-11-20"));
        assertEquals(List.of(1), ids(tools.getTasksDueSoon(3)));
        assertEquals(List.of(1, 2), ids(tools.getTasksDueSoon(30)));
    }
    @Test
    void dueSoonRejectsAnOutOfRangeWindow() {
        assertThrows(VisibleToolException.class, () -> tools.getTasksDueSoon(0));
        assertThrows(VisibleToolException.class, () -> tools.getTasksDueSoon(91));
        verifyNoInteractions(taskService);
    }
    @Test
    void filtersByStatusAndPriorityIgnoringCaseAndSpaces() {
        given(task(1, "a", "IN_PROGRESS", "HIGH", null),
                task(2, "b", "IN_PROGRESS", "LOW", null),
                task(3, "c", "TODO", "HIGH", null));
        assertEquals(List.of(1), ids(tools.getMyTasks("in progress", "high")));
        assertEquals(List.of(1, 3), ids(tools.getMyTasks(null, "HIGH")));
        assertEquals(3, tools.getMyTasks(" ", "").totalMatching());
    }
    @Test
    void aMissingStatusCountsAsTodoAndAMissingPriorityAsMedium() {
        given(task(1, "no status", null, null, null));
        TaskListResult result = tools.getMyTasks("TODO", "MEDIUM");
        assertEquals(1, result.totalMatching());
        assertEquals("TODO", result.tasks().get(0).status());
    }
    @Test
    void invalidFilterValuesGetAHelpfulMessage() {
        VisibleToolException ex = assertThrows(VisibleToolException.class, () -> tools.getMyTasks("finished", null));
        assertTrue(ex.getMessage().contains("TODO"));
        assertThrows(VisibleToolException.class, () -> tools.getMyTasks(null, "urgent"));
    }
    @Test
    void longListsAreCappedButReportTheTotal() {
        List<Task> many = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            many.add(task(i, "t" + i, "TODO", "LOW", null));
        }
        when(taskService.getTasks()).thenReturn(many);

        TaskListResult result = tools.getMyTasks(null, null);

        assertEquals(25, result.totalMatching());
        assertEquals(20, result.returned());
    }
    @Test
    void longDescriptionsAreTruncated() {
        Task t = task(1, "a", "TODO", "LOW", null);
        t.setDescription("x".repeat(500));
        given(t);
        assertTrue(tools.getMyTasks(null, null).tasks().get(0).description().length() <= 203);
    }

    @Test
    void callingWithoutAnAuthenticatedUserFailsAndReadsNothing() {
        SecurityContextHolder.clearContext();
        assertThrows(AiToolFailureException.class, () -> tools.getOverdueTasks());
        verifyNoInteractions(taskService);
    }

    @Test
    void noToolParameterCanCarryAUserIdentity() {
        for (Method m : TaskQueryTools.class.getDeclaredMethods()) {
            if (m.isAnnotationPresent(Tool.class)) {
                boolean identityParameter = Arrays.stream(m.getParameters())
                        .anyMatch(p -> p.getName().toLowerCase().matches(".*(user|email|owner|tenant).*"));
                assertFalse(identityParameter, m.getName() + " must not accept a user identity from the model");
            }
        }
    }
}
