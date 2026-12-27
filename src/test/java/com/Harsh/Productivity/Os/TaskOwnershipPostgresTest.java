package com.Harsh.Productivity.Os;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.entity.User;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.repository.TaskRepository;
import com.Harsh.Productivity.Os.repository.UserRepository;
import com.Harsh.Productivity.Os.service.TaskService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@Testcontainers
class TaskOwnershipPostgresTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16");
    @Autowired
    private TaskService taskService;
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private UserRepository userRepository;
    private Task task1;
    @BeforeEach
    void setUp() {
        taskRepository.deleteAll();
        userRepository.deleteAll();
        User user1 = saveUser("user1@test.com");
        saveUser("user2@test.com");
        Task task = new Task();
        task.setUser(user1);
        task.setTenantId("default-tenant");
        task.setTitle("Task owned by user1");
        task.setDescription("Test task");
        task.setStatus("TODO");
        task.setPriority("LOW");
        task.setDeadline(LocalDate.of(2029, 9, 1));
        task1 = taskRepository.save(task);
    }
    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }
    private User saveUser(String email) {
        User user = new User();
        user.setName("Test User");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole("USER");
        user.setTenantId("default-tenant");
        return userRepository.save(user);
    }
    private void signIn(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }
    private Task change() {
        Task change = new Task();
        change.setTitle("Updated task");
        change.setDescription("Changed");
        change.setStatus("DONE");
        change.setPriority("HIGH");
        change.setDeadline(LocalDate.of(2030, 1, 1));
        return change;
    }
    @Test
    void ownerCanUpdateOwnTask() {
        signIn("user1@test.com");
        assertEquals("Updated task", taskService.updateTask(task1.getId(), change()).getTitle());
    }
    @Test
    void otherUserInSameTenantCannotReadUpdateOrDelete() {
        signIn("user2@test.com");
        int id = task1.getId();
        assertThrows(ResourceNotFoundException.class, () -> taskService.getTaskById(id));
        assertThrows(ResourceNotFoundException.class, () -> taskService.updateTask(id, change()));
        assertThrows(ResourceNotFoundException.class, () -> taskService.deleteTask(id));
        assertEquals("Task owned by user1", taskRepository.findById(id).orElseThrow().getTitle());
    }
}