package com.Harsh.Productivity.Os.ai.security;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
public final class AuthenticatedUser {
    public static String requireName(){
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth==null||!auth.isAuthenticated()||auth instanceof AnonymousAuthenticationToken||auth.getName()==null||auth.getName().isBlank()){
            throw new AiToolFailureException("An assistant action was attempted without an authenticated User");
        }
        return auth.getName();
    }
}
