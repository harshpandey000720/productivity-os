package com.Harsh.Productivity.Os.security;
import com.Harsh.Productivity.Os.entity.User;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
@Component
public class TenantContext {
    private final UserRepository userRepository;
    public TenantContext(UserRepository userRepository) {
        this.userRepository = userRepository;
    }
    public User requireCurrentUser() {
        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || "anonymousUser".equals(authentication.getName())) {
            throw new IllegalStateException("Authentication is required");
        }
        User user = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));
        if (user.getTenantId() == null || user.getTenantId().isBlank()) {
            throw new IllegalStateException(
                    "Authenticated user has no tenant assignment"
            );
        }
        return user;
    }
}