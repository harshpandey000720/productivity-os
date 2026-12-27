package com.Harsh.Productivity.Os.integration;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.entity.User;
import com.Harsh.Productivity.Os.repository.TaskRepository;
import com.Harsh.Productivity.Os.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
@DataJpaTest
class TaskRepositoryTest {
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private UserRepository userRepository;
    private final LocalDate deadline = LocalDate.of(2026, 12, 31);
    private User userA;
    private User userB;
    private Task taskA;
    @BeforeEach
    void setUp() {
        userA = saveUser("a@example.com", "tenant-a");
        userB = saveUser("b@example.com", "tenant-b");
        taskA = saveTask(userA, "Task A");
        saveTask(userB, "Task B");
    }
    private User saveUser(String email, String tenantId) {
        User user = new User();
        user.setName("Test User");
        user.setEmail(email);
        user.setPassword("password");
        user.setTenantId(tenantId);
        return userRepository.save(user);
    }
    private Task saveTask(User user, String title) {
        Task task = new Task();
        task.setTitle(title);
        task.setDeadline(deadline);
        task.setUser(user);
        task.setTenantId(user.getTenantId());
        return taskRepository.save(task);
    }
    @Test
    void findAllReturnsOnlyOwnTasks() {
        List<Task> found = taskRepository.findAllByUser_IdAndTenantId(userA.getId(), "tenant-a");
        assertEquals(1, found.size());
        assertEquals(taskA.getId(), found.get(0).getId());
        assertTrue(taskRepository.findAllByUser_IdAndTenantId(userA.getId(), "tenant-b").isEmpty());
    }
    @Test
    void findByIdRequiresMatchingUserAndTenant() {
        assertTrue(taskRepository.findByIdAndUser_IdAndTenantId(taskA.getId(), userA.getId(), "tenant-a").isPresent());
        assertTrue(taskRepository.findByIdAndUser_IdAndTenantId(taskA.getId(), userB.getId(), "tenant-b").isEmpty());
        assertTrue(taskRepository.findByIdAndUser_IdAndTenantId(taskA.getId(), userA.getId(), "tenant-b").isEmpty());
        assertTrue(taskRepository.findByIdAndUser_IdAndTenantId(taskA.getId(), userB.getId(), "tenant-a").isEmpty());
    }
    @Test
    void duplicateCheckIsScopedToUserAndTenant() {
        assertTrue(taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(userA.getId(), "tenant-a", "Task A", deadline));
        assertFalse(taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(userB.getId(), "tenant-b", "Task A", deadline));
        assertFalse(taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(userA.getId(), "tenant-b", "Task A", deadline));
        assertFalse(taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(userA.getId(), "tenant-a", "Wrong Title", deadline));
    }
}