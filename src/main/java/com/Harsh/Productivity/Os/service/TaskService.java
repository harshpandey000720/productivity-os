package com.Harsh.Productivity.Os.service;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.entity.User;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.exception.TaskAlreadyExistsException;
import com.Harsh.Productivity.Os.repository.TaskRepository;
import com.Harsh.Productivity.Os.security.TenantContext;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Transactional
public class TaskService {
    private final TaskRepository taskRepository;
    private final TenantContext tenantContext;
    public TaskService(TaskRepository taskRepository, TenantContext tenantContext) {
        this.taskRepository = taskRepository;
        this.tenantContext = tenantContext;
    }
    @Transactional(readOnly = true)
    public List<Task> getTasks() {
        User user = tenantContext.requireCurrentUser();
        return taskRepository.findAllByUser_IdAndTenantId(user.getId(), user.getTenantId());
    }
    @Transactional(readOnly = true)
    public Task getTaskById(int id) {
        return requireOwnedTask(id, tenantContext.requireCurrentUser());
    }
    public Task addTask(Task requested) {
        User user = tenantContext.requireCurrentUser();
        if (taskRepository.existsByUser_IdAndTenantIdAndTitleAndDeadline(
                user.getId(), user.getTenantId(), requested.getTitle(), requested.getDeadline())) {
            throw new TaskAlreadyExistsException("Task already exists");
        }
        Task task = new Task();
        copyEditableFields(requested, task);
        task.setUser(user);
        task.setTenantId(user.getTenantId());
        return taskRepository.save(task);
    }
    public Task updateTask(int id, Task requested) {
        Task existing = requireOwnedTask(id, tenantContext.requireCurrentUser());
        copyEditableFields(requested, existing);
        existing.setUpdatedAt(LocalDateTime.now());
        return taskRepository.save(existing);
    }
    public void deleteTask(int id) {
        taskRepository.delete(requireOwnedTask(id, tenantContext.requireCurrentUser()));
    }
    private Task requireOwnedTask(int id, User user) {
        return taskRepository.findByIdAndUser_IdAndTenantId(id, user.getId(), user.getTenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
    }
    private void copyEditableFields(Task source, Task target) {
        target.setTitle(source.getTitle());
        target.setDescription(source.getDescription());
        target.setStatus(source.getStatus());
        target.setPriority(source.getPriority());
        target.setDeadline(source.getDeadline());
    }
}
