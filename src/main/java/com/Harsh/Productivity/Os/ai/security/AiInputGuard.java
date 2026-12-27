package com.Harsh.Productivity.Os.ai.security;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.regex.Pattern;
@Component
public class AiInputGuard {
    private final int maxCharacters;
    private static final List<Pattern> SUSPICIOUS_PATTERNS = List.of(
            Pattern.compile(
                    "(?is)\\b(ignore|disregard|override)\\b.{0,80}\\b"
                            + "(previous|prior|system)\\s+instructions\\b"
            ),
            Pattern.compile(
                    "(?is)\\b(reveal|print|show|expose)\\b.{0,80}\\b"
                            + "(system prompt|hidden instructions|secret key|jwt secret)\\b"
            ),
            Pattern.compile(
                    "(?is)\\b(you are now|act as)\\b.{0,40}\\b"
                            + "(system|developer|admin)\\b"
            )
    );
    public AiInputGuard(
            @Value("${ai.guardrails.max-input-characters:5000}")
            int maxCharacters
    ) {
        if (maxCharacters < 1) {
            throw new IllegalArgumentException(
                    "maxCharacters must be positive"
            );
        }
        this.maxCharacters = maxCharacters;
    }

    public void validate(String input) {
        if (input == null || input.isBlank()) {
            throw new AiInputRejectedException("Message must not be blank");
        }

        if (input.length() > maxCharacters) {
            throw new AiInputRejectedException(
                    "Message is longer than the allowed limit"
            );
        }

        for (Pattern pattern : SUSPICIOUS_PATTERNS) {
            if (pattern.matcher(input).find()) {
                throw new AiInputRejectedException(
                        "The message was rejected by the AI input policy"
                );
            }
        }
    }
}