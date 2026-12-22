package com.Harsh.Productivity.Os.ai.document;
import com.Harsh.Productivity.Os.ai.exception.InvalidDocumentException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
/** Turns uploaded bytes into clean text, or rejects them with a safe message. Only .txt and .md for now. */
@Component
public class DocumentParser {
    private static final Set<String> SUPPORTED = Set.of("txt", "md", "markdown");
    private final long maxBytes;
    public DocumentParser(@Value("${ai.rag.max-document-bytes:1048576}") long maxBytes) {
        this.maxBytes = maxBytes;
    }
    public String parse(String filename, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new InvalidDocumentException("The file is empty");
        }
        if (bytes.length > maxBytes) {
            throw new InvalidDocumentException("The file is larger than the allowed " + (maxBytes / 1024) + " KB");
        }
        int dot = filename.lastIndexOf('.');
        String extension = dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!SUPPORTED.contains(extension)) {
            throw new InvalidDocumentException("Only .txt and .md files are supported for now");
        }
        for (byte b : bytes) {
            if (b == 0) {
                throw new InvalidDocumentException("The file looks binary, not text");
            }
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new InvalidDocumentException("The file is not valid UTF-8 text");
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        text = text.replace("\r\n", "\n").strip();
        if (text.isBlank()) {
            throw new InvalidDocumentException("The file contains no text");
        }
        return text;
    }
    /** Keeps only the file name: no directories, no control characters. */
    public static String safeFilename(String original) {
        String name = original == null ? "" : original;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("\\p{Cntrl}", "").strip();
        if (name.isEmpty()) {
            throw new InvalidDocumentException("The file has no name");
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}