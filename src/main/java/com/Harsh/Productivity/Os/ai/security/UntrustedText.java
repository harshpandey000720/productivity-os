package com.Harsh.Productivity.Os.ai.security;
import java.util.regex.Pattern;
/**
 * Cleaning for text written by users or found in documents before it reaches a prompt, a tool result or a tool call.
 * Removes invisible characters (zero-width and bidi tricks used to hide instructions) and control characters.
 */
public final class UntrustedText {
    private static final Pattern FORMAT_CHARS = Pattern.compile("\\p{Cf}");
    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cc}");
    private static final Pattern CONTROL_EXCEPT_NEWLINE_TAB = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]");
    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");
    private static final Pattern SPACE_TAB_RUN = Pattern.compile("[ \\t]+");
    private static final Pattern BLANK_LINES = Pattern.compile("\\n{3,}");
    private static final Pattern RULE_RUN = Pattern.compile("([-=_*#~])\\1{2,}");

    private UntrustedText() {
    }
    /**
     * One line: invisible characters removed, control characters and newlines become spaces. No truncation.
     */
    public static String normalizeLine(String text) {
        if (text == null) {
            return "";
        }
        String s = FORMAT_CHARS.matcher(text).replaceAll("");
        s = CONTROL_CHARS.matcher(s).replaceAll(" ");
        return WHITESPACE_RUN.matcher(s).replaceAll(" ").strip();
    }
    /**
     * Several lines: invisible and control characters removed, newlines kept, blank-line runs collapsed. No truncation.
     */
    public static String normalizeBlock(String text) {
        if (text == null) {
            return "";
        }
        String s = FORMAT_CHARS.matcher(text).replaceAll("");
        s = CONTROL_EXCEPT_NEWLINE_TAB.matcher(s).replaceAll("");
        s = SPACE_TAB_RUN.matcher(s).replaceAll(" ");
        return BLANK_LINES.matcher(s).replaceAll("\n\n").strip();
    }
    public static String singleLine(String text, int maxChars) {
        return truncate(normalizeLine(text), maxChars);
    }
    public static String block(String text, int maxChars) {
        return truncate(normalizeBlock(text), maxChars);
    }
    public static String truncate(String text, int maxChars) {
        return text.length() <= maxChars ? text : text.substring(0, maxChars) + "...";
    }
    /** Collapses runs like ---, === or ### so document text cannot forge the separators used in our prompts. */
    public static String defang(String text) {
        return text == null ? "" : RULE_RUN.matcher(text).replaceAll("$1");
    }
}