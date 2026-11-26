package com.Harsh.Productivity.Os.ai.security;
import java.util.regex.Pattern;
/**
 * Cleans what the model says before it reaches the user. Heuristics, so defense in depth and not a guarantee:
 * removes zero-click data exfiltration (markdown images), HTML, token-like strings and obvious secrets.
 */
public final class AssistantOutputGuard {
    static final int MAX_CHARS = 4000;
    private static final Pattern MARKDOWN_IMAGE = Pattern.compile("!\\[[^\\]]*\\]\\([^)]*\\)");
    private static final Pattern MARKDOWN_LINK = Pattern.compile("\\[([^\\]]*)\\]\\(([^)]*)\\)");
    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z][^>]*>");
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}");
    private static final Pattern BEARER = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/=-]{10,}");
    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile("(?i)\\b(api[_-]?key|secret|password|token)\\s*[:=]\\s*\\S+");
    private AssistantOutputGuard() {
    }
    public static String sanitize(String answer) {
        if (answer == null) {
            return "";
        }
        String s = UntrustedText.normalizeBlock(answer);
        s = MARKDOWN_IMAGE.matcher(s).replaceAll("");
        s = MARKDOWN_LINK.matcher(s).replaceAll("$1 ($2)");   // the link target stays visible as plain text
        s = HTML_TAG.matcher(s).replaceAll("");
        s = JWT.matcher(s).replaceAll("[redacted token]");
        s = BEARER.matcher(s).replaceAll("Bearer [redacted]");
        s = SECRET_ASSIGNMENT.matcher(s).replaceAll("$1: [redacted]");
        return UntrustedText.truncate(s.strip(), MAX_CHARS);
    }
}