package com.Harsh.Productivity.Os.security;
import com.Harsh.Productivity.Os.entity.User;
import com.Harsh.Productivity.Os.exception.ResourceNotFoundException;
import com.Harsh.Productivity.Os.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class TenantContextTest {
    @Mock
    UserRepository userRepository;
    @InjectMocks
    TenantContext tenantContext;
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }
    private void signIn(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }
    @Test
    void returnsCurrentUser() {
        User user = new User();
        user.setTenantId("tenant-a");
        signIn("test@gmail.com");
        when(userRepository.findByEmail("test@gmail.com")).thenReturn(Optional.of(user));
        assertSame(user, tenantContext.requireCurrentUser());
    }
    @Test
    void rejectsMissingAuthentication() {
        assertThrows(IllegalStateException.class, () -> tenantContext.requireCurrentUser());
        verifyNoInteractions(userRepository);
    }
    @Test
    void rejectsAnonymousUser() {
        signIn("anonymousUser");
        assertThrows(IllegalStateException.class, () -> tenantContext.requireCurrentUser());
        verifyNoInteractions(userRepository);
    }
    @Test
    void rejectsUnknownUser() {
        signIn("unknown@example.com");
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> tenantContext.requireCurrentUser());
        assertEquals("User not found", exception.getMessage());
    }
    @Test
    void rejectsUserWithoutTenant() {
        User user = new User();
        user.setTenantId("");
        signIn("test@gmail.com");
        when(userRepository.findByEmail("test@gmail.com")).thenReturn(Optional.of(user));
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> tenantContext.requireCurrentUser());
        assertEquals("Authenticated user has no tenant assignment", exception.getMessage());
    }
}