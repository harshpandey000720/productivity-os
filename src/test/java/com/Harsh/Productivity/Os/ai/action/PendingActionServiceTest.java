package com.Harsh.Productivity.Os.ai.action;
import com.Harsh.Productivity.Os.ai.exception.*;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.exception.TaskAlreadyExistsException;
import com.Harsh.Productivity.Os.service.TaskService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
class PendingActionServiceTest {
    static final class MutableClock extends Clock{
        private Instant now=Instant.parse("2026-11-10T09:00:00.00Z");
        void advance(Duration d){
            now=now.plus(d);
        }
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }
        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
        @Override
        public Instant instant() {
            return now;
        }
    }
    private final TaskService taskService = mock(TaskService.class);
    private final MutableClock clock = new MutableClock();
    private final PendingActionService service = new PendingActionService(taskService, clock);
    private static final Map<String, String> CREATE=Map.of("title","Prepare slides","description","","priority","HIGH","deadline","2026-11-20");
    private PendingAction proposeCreate(){
        return service.propose("alice",ActionType.CREATE_TASK,CREATE,"Create task \"Prepare slides\"");
    }
    private void addTaskReturnsId(int id){
        when(taskService.addTask(any(Task.class))).thenAnswer(inv->{
            Task t=inv.getArgument(0);
            t.setId(id);
            return t;
        });
    }
    @Test
    void confirmCreatesTheTaskExactlyOnce(){
        addTaskReturnsId(42);
        PendingAction p=proposeCreate();
        ActionResult first = service.confirm("alice", p.id());
        ActionResult second = service.confirm("alice", p.id());
        assertEquals("CONFIRMED", first.status());
        assertEquals(42, first.taskId());
        assertFalse(first.alreadyConfirmed());
        assertTrue(second.alreadyConfirmed());
        assertEquals(first.taskId(), second.taskId());
        verify(taskService, times(1)).addTask(any(Task.class));
    }
    @Test
    void theCreatedTaskCarriesTheValidatedPayload(){
        addTaskReturnsId(1);
        service.confirm("alice",proposeCreate().id());
        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
        verify(taskService).addTask(captor.capture());
        assertEquals("Prepare slides", captor.getValue().getTitle());
        assertEquals("HIGH", captor.getValue().getPriority());
        assertEquals("TODO", captor.getValue().getStatus());
        assertEquals(LocalDate.of(2026, 11, 20), captor.getValue().getDeadline());
    }
    @Test
    void anotherUserCannotConfirmOrCancel(){
        PendingAction p=proposeCreate();
        assertThrows(PendingActionNotFoundException.class, () -> service.confirm("mallory", p.id()));
        assertThrows(PendingActionNotFoundException.class, () -> service.cancel("mallory", p.id()));
        verify(taskService, never()).addTask(any());
        assertEquals(1, service.listPending("alice").size());
    }
    @Test
    void unknownIdsLookLikeMissingActions(){
        assertThrows(PendingActionNotFoundException.class, () -> service.confirm("alice", "not-a-real-id"));
    }
    @Test
    void anExpiredActionCannotBeConfirmed() {
        PendingAction p = proposeCreate();
        clock.advance(Duration.ofMinutes(11));
        assertThrows(PendingActionExpiredException.class, () -> service.confirm("alice", p.id()));
        verify(taskService, never()).addTask(any());
        assertTrue(service.listPending("alice").isEmpty());
    }
    @Test
    void aCancelledActionCannotBeConfirmed() {
        PendingAction p = proposeCreate();
        service.cancel("alice", p.id());
        service.cancel("alice", p.id());   // cancelling twice is harmless
        assertThrows(PendingActionStateException.class, () -> service.confirm("alice", p.id()));
        verify(taskService, never()).addTask(any());
    }
    @Test
    void aConfirmedActionCannotBeCancelled() {
        addTaskReturnsId(7);
        PendingAction p = proposeCreate();
        service.confirm("alice", p.id());
        assertThrows(PendingActionStateException.class, () -> service.cancel("alice", p.id()));
    }
    @Test
    void aFailedExecutionLeavesTheActionPending() {
        when(taskService.addTask(any(Task.class))).thenThrow(new TaskAlreadyExistsException("Task already exists"));
        PendingAction p = proposeCreate();
        assertThrows(TaskAlreadyExistsException.class, () -> service.confirm("alice", p.id()));
        assertEquals(1, service.listPending("alice").size());
    }
    @Test
    void proposingTheSameThingTwiceReturnsTheSameProposal() {
        PendingAction first = proposeCreate();
        PendingAction second = proposeCreate();
        assertEquals(first.id(), second.id());
        assertEquals(1, service.listPending("alice").size());
    }
    @Test
    void thereIsALimitOnUnconfirmedProposals() {
        for (int i = 0; i < PendingActionService.MAX_PENDING_PER_USER; i++) {
            service.propose("alice", ActionType.CREATE_TASK, Map.of("title", "t" + i), "s" + i);
        }
        assertThrows(ActionLimitExceededException.class,
                () -> service.propose("alice", ActionType.CREATE_TASK, Map.of("title", "one too many"), "s"));
        // another user is unaffected
        assertDoesNotThrow(() -> service.propose("bob", ActionType.CREATE_TASK, Map.of("title", "x"), "s"));
    }
    @Test
    void listShowsOnlyMyLivePendingActions() {
        PendingAction mine = proposeCreate();
        service.propose("bob", ActionType.CREATE_TASK, Map.of("title", "bob's"), "s");
        PendingAction cancelled = service.propose("alice", ActionType.CREATE_TASK, Map.of("title", "cancel me"), "s");
        service.cancel("alice", cancelled.id());
        assertEquals(1, service.listPending("alice").size());
        assertEquals(mine.id(), service.listPending("alice").get(0).id());
    }
    @Test
    void updateChangesOnlyTheProposedFields() {
        Task current = new Task();
        current.setId(3);
        current.setTitle("Report");
        current.setDescription("Final report");
        current.setStatus("TODO");
        current.setPriority("MEDIUM");
        current.setDeadline(LocalDate.of(2026, 12, 1));
        when(taskService.getTaskById(3)).thenReturn(current);
        PendingAction p = service.propose("alice", ActionType.UPDATE_TASK,
                Map.of("taskId", "3", "status", "DONE"), "Update task #3");
        ActionResult result = service.confirm("alice", p.id());
        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
        verify(taskService).updateTask(eq(3), captor.capture());
        assertEquals(3, result.taskId());
        assertEquals("Report", captor.getValue().getTitle());
        assertEquals("Final report", captor.getValue().getDescription());
        assertEquals("DONE", captor.getValue().getStatus());
        assertEquals("MEDIUM", captor.getValue().getPriority());
        assertEquals(LocalDate.of(2026, 12, 1), captor.getValue().getDeadline());
    }
}
