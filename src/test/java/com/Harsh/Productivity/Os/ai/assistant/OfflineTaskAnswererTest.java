package com.Harsh.Productivity.Os.ai.assistant;

import com.Harsh.Productivity.Os.ai.tools.TaskListResult;
import com.Harsh.Productivity.Os.ai.tools.TaskQueryTools;
import com.Harsh.Productivity.Os.ai.tools.TaskView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineTaskAnswererTest {

    private final TaskQueryTools tools = mock(TaskQueryTools.class);
    private final OfflineTaskAnswerer answerer = new OfflineTaskAnswerer(tools);

    private static TaskView view(int id, String title, long days) {
        return new TaskView(id, title, "TODO", "HIGH", "2026-11-10", days, "");
    }

    private static TaskListResult result(int total, TaskView... views) {
        return new TaskListResult(total, views.length, TaskListResult.NOTICE, List.of(views));
    }

    @Test
    void overdueQuestionsUseTheOverdueTool() {
        when(tools.getOverdueTasks()).thenReturn(result(1, view(1, "Report", -9)));

        String answer = answerer.answer("What tasks are overdue?").orElseThrow();

        assertTrue(answer.startsWith("Your overdue tasks (1):"));
        assertTrue(answer.contains("Report [TODO, HIGH], due 2026-11-10 (9 days overdue)"));
    }

    @Test
    void emptyResultsAreStatedPlainly() {
        when(tools.getOverdueTasks()).thenReturn(result(0));
        assertEquals("You have no overdue tasks.", answerer.answer("any overdue tasks?").orElseThrow());
    }

    @Test
    void thisWeekMeansSevenDays() {
        when(tools.getTasksDueSoon(7)).thenReturn(result(1, view(1, "Slides", 3)));
        String answer = answerer.answer("what is due this week").orElseThrow();
        assertTrue(answer.contains("tasks due in the next 7 days (1)"));
        assertTrue(answer.contains("(in 3 days)"));
    }

    @Test
    void dueTodayKeepsOnlyTodaysTasks() {
        when(tools.getTasksDueSoon(2)).thenReturn(result(3, view(1, "today", 0), view(2, "tomorrow", 1), view(3, "later", 2)));
        String answer = answerer.answer("what is due today?").orElseThrow();
        assertTrue(answer.contains("today"));
        assertFalse(answer.contains("tomorrow"));
        assertTrue(answer.contains("(1):"));
    }

    @Test
    void nextNDaysIsHonouredAndOutOfRangeIsRefused() {
        when(tools.getTasksDueSoon(14)).thenReturn(result(0));
        assertTrue(answerer.answer("show tasks in the next 14 days").isPresent());
        assertTrue(answerer.answer("what is due in the next 500 days").isEmpty());
    }

    @Test
    void listQuestionsPassStatusAndPriorityFilters() {
        when(tools.getMyTasks(null, "HIGH")).thenReturn(result(0));
        when(tools.getMyTasks("IN_PROGRESS", null)).thenReturn(result(0));
        assertEquals("You have no HIGH priority tasks.", answerer.answer("show my high priority tasks").orElseThrow());
        assertEquals("You have no IN PROGRESS tasks.", answerer.answer("list my in progress tasks").orElseThrow());
    }

    @Test
    void longListsMentionHowManyMoreExist() {
        when(tools.getMyTasks(null, null)).thenReturn(new TaskListResult(25, 1, TaskListResult.NOTICE, List.of(view(1, "one", 1))));
        assertTrue(answerer.answer("show my tasks").orElseThrow().contains("...and 24 more."));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Create a task due tomorrow",
            "delete my overdue tasks",
            "mark my overdue task as done",
            "which overdue task should I do first",
            "what priority should my report have",
            "write me a poem",
            "hello"})
    void writesAdviceAndOffTopicQuestionsAreNeverAnsweredOffline(String message) {
        assertEquals(Optional.empty(), answerer.answer(message));
        verifyNoInteractions(tools);
    }

    @Test
    void blankNullAndVeryLongMessagesAreRefused() {
        assertTrue(answerer.answer(null).isEmpty());
        assertTrue(answerer.answer("   ").isEmpty());
        assertTrue(answerer.answer("show my tasks " + "x".repeat(400)).isEmpty());
    }
}