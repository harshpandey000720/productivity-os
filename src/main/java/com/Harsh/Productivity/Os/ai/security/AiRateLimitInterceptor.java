package com.Harsh.Productivity.Os.ai.security;
import com.Harsh.Productivity.Os.ai.observability.AiMetrics;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
@Component
public class AiRateLimitInterceptor implements HandlerInterceptor {
    private final AiRateLimiter limiter;
    private final AiMetrics metrics;
    public AiRateLimitInterceptor(AiRateLimiter limiter,AiMetrics metrics) {
        this.limiter = limiter;
        this.metrics = metrics;
    }
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (request.getDispatcherType() == DispatcherType.ASYNC) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return true;   // Spring Security already decides about unauthenticated requests
        }
        long retryAfter = limiter.check(auth.getName());
        if (retryAfter == 0) {
            return true;
        }
        metrics.rateLimited();
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfter));
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"RATE_LIMITED\",\"message\":\"Too many AI requests. Please wait and try again.\"}");
        return false;
    }
}