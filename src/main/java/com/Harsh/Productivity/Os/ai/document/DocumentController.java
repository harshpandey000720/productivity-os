package com.Harsh.Productivity.Os.ai.document;
import com.Harsh.Productivity.Os.ai.dto.DocumentView;
import com.Harsh.Productivity.Os.ai.exception.InvalidDocumentException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
@RestController
@RequestMapping("/api/rag/documents")
public class DocumentController {
    private final DocumentManagementService service;
    public DocumentController(DocumentManagementService service) {
        this.service = service;
    }
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentView> upload(@RequestParam("file") MultipartFile file, Authentication authentication) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new InvalidDocumentException("The uploaded file could not be read");
        }
        RagDocument doc = service.upload(authentication.getName(), file.getOriginalFilename(), bytes);
        return ResponseEntity.status(HttpStatus.CREATED).body(view(doc));
    }
    @GetMapping
    public List<DocumentView> list(Authentication authentication) {
        return service.list(authentication.getName()).stream().map(DocumentController::view).toList();
    }
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id, Authentication authentication) {
        service.delete(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
    private static DocumentView view(RagDocument d) {
        return new DocumentView(d.getId(), d.getFilename(), d.getStatus(), d.getChunkCount(), d.getCreatedAt());
    }
}