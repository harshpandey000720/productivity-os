package com.Harsh.Productivity.Os.service;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.entity.User;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.exception.TaskAlreadyExistsException;
import com.Harsh.Productivity.Os.repository.TaskRepository;
import com.Harsh.Productivity.Os.security.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class TaskServiceTest {
    @Mock
    TaskRepository taskRepository;
    @Mock
    TenantContext tenantContext;
    @InjectMocks
    TaskService taskService;
    private User user;
    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1);
        user.setTenantId("tenant-a");
        when(tenantContext.requireCurrentUser()).thenReturn(user);
    }
    @Test
    void getTasksUsesCurrentUserAndTenant() {
        List<Task> tasks = List.of(new Task());
        when(taskRepository.findAllByUser_IdAndTenantId(1, "tenant-a")).thenReturn(tasks);
        assertSame(tasks, taskService.getTasks());
    }
    @Test
    void getTaskByIdFound() {
        Task task = new Task();
        when(taskRepository.findByIdAndUser_IdAndTenantId(10, 1, "tenant-a")).thenReturn(Optional.of(task));
        assertSame(task, taskService.getTaskById(10));
    }
    @Test
    void getTaskByIdNotOwnedOrMissing() {
        when(taskRepository.findByIdAndUser_IdAndTenantId(10, 1, "tenant-a")).thenReturn(Optional.empty());
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> taskService.getTaskById(10));
        assertEquals("Task not found", exception.getMessage());
    }
    @Test
    void addTaskIgnoresClientIdOwnerAndTenant() {
        Task requested = new Task();
        requested.setId(99);
        requested.setUser(new User());
        requested.setTenantId("tenant-b");
        requested.setTitle("Title");
        requested.setDescription("Description");
        requested.setDeadline(LocalDate.of(2027, 1, 15));
        when(taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(1, "tenant-a", "Title", requested.getDeadline())).thenReturn(false);
        when(taskRepository.save(any(Task.class))).thenAnswer(call -> call.getArgument(0));
        Task result = taskService.addTask(requested);
        assertNotSame(requested, result);
        assertNull(result.getId());
        assertSame(user, result.getUser());
        assertEquals("tenant-a", result.getTenantId());
        assertEquals("Title", result.getTitle());
        assertEquals("Description", result.getDescription());
        assertEquals(requested.getDeadline(), result.getDeadline());
    }
    @Test
    void addTaskFailsDueToDuplicate() {
        Task requested = new Task();
        requested.setTitle("Title");
        requested.setDeadline(LocalDate.of(2027, 1, 15));
        when(taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(1, "tenant-a", "Title", requested.getDeadline())).thenReturn(true);
        TaskAlreadyExistsException exception = assertThrows(TaskAlreadyExistsException.class, () -> taskService.addTask(requested));
        assertEquals("Task already exists", exception.getMessage());
        verify(taskRepository, never()).save(any());
    }
    @Test
    void updateTaskCopiesOnlyEditableFields() {
        LocalDateTime oldUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        Task existing = new Task();
        existing.setId(10);
        existing.setUser(user);
        existing.setTenantId("tenant-a");
        existing.setUpdatedAt(oldUpdatedAt);
        Task requested = new Task();
        requested.setId(99);
        requested.setUser(new User());
        requested.setTenantId("tenant-b");
        requested.setTitle("Updated Title");
        requested.setDescription("Updated Description");
        requested.setDeadline(LocalDate.of(2027, 2, 1));
        when(taskRepository.findByIdAndUser_IdAndTenantId(10, 1, "tenant-a")).thenReturn(Optional.of(existing));
        when(taskRepository.save(existing)).thenReturn(existing);
        Task result = taskService.updateTask(10, requested);
        assertSame(existing, result);
        assertEquals(Integer.valueOf(10), result.getId());
        assertSame(user, result.getUser());
        assertEquals("tenant-a", result.getTenantId());
        assertEquals("Updated Title", result.getTitle());
        assertEquals("Updated Description", result.getDescription());
        assertEquals(requested.getDeadline(), result.getDeadline());
        assertTrue(result.getUpdatedAt().isAfter(oldUpdatedAt));
    }
    @Test
    void updateTaskNotOwnedOrMissing() {
        when(taskRepository.findByIdAndUser_IdAndTenantId(10, 1, "tenant-a")).thenReturn(Optional.empty());
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> taskService.updateTask(10, new Task()));
        assertEquals("Task not found", exception.getMessage());
        verify(taskRepository, never()).save(any());
    }
    @Test
    void deleteTask() {
        Task task = new Task();
        when(taskRepository.findByIdAndUser_IdAndTenantId(10, 1, "tenant-a")).thenReturn(Optional.of(task));
        taskService.deleteTask(10);
        verify(taskRepository).delete(task);
    }
    @Test
    void deleteTaskNotOwnedOrMissing() {
        when(taskRepository.findByIdAndUser_IdAndTenantId(10, 1, "tenant-a")).thenReturn(Optional.empty());
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> taskService.deleteTask(10));
        assertEquals("Task not found", exception.getMessage());
        verify(taskRepository, never()).delete(any());
    }
}