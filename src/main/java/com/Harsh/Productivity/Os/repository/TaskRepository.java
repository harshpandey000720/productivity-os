package com.Harsh.Productivity.Os.repository;
import com.Harsh.Productivity.Os.entity.Task;
import com.Harsh.Productivity.Os.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
@Repository
public interface TaskRepository extends JpaRepository<Task,Integer> {
    List<Task> findAllByUser_IdAndTenantId(Integer userId, String tenantId);
    boolean existsByUser_IdAndTenantIdAndTitleAndDeadline(Integer userId, String tenantId, String title, LocalDate deadline);
    Optional<Task> findByIdAndUser_IdAndTenantId(Integer id, Integer userId, String tenantId);
}
