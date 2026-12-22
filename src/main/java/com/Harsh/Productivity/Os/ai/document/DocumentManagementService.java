package com.Harsh.Productivity.Os.ai.document;
import com.Harsh.Productivity.Os.ai.chunking.DocumentChunk;
import com.Harsh.Productivity.Os.ai.chunking.DocumentChunker;
import com.Harsh.Productivity.Os.ai.embedding.VectorDocumentService;
import com.Harsh.Productivity.Os.ai.exception.AiUnavailableException;
import com.Harsh.Productivity.Os.ai.exception.DocumentNotFoundException;
import com.Harsh.Productivity.Os.ai.exception.DuplicateDocumentException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
/**
 * Upload, list and delete, always for ONE owner. Registry rows decide ownership: an id that is not in
 * the caller's rows does not exist for them.
 */
@Service
public class DocumentManagementService {
    private static final Logger log = LoggerFactory.getLogger(DocumentManagementService.class);
    private final RagDocumentRepository documents;
    private final DocumentParser parser;
    private final DocumentChunker chunker;
    private final VectorDocumentService vectors;
    private final String tenantId;
    public DocumentManagementService(RagDocumentRepository documents, DocumentParser parser, DocumentChunker chunker,
                                     VectorDocumentService vectors,
                                     @Value("${ai.rag.default-tenant:default-tenant}") String tenantId) {
        this.documents = documents;
        this.parser = parser;
        this.chunker = chunker;
        this.vectors = vectors;
        this.tenantId = tenantId;
    }
    public RagDocument upload(String owner, String originalFilename, byte[] bytes) {
        String filename = DocumentParser.safeFilename(originalFilename);
        String text = parser.parse(filename, bytes);          // invalid files are rejected before anything is written
        String hash = sha256(bytes);
        Optional<RagDocument> existing = documents.findByTenantIdAndOwnerEmailAndContentHash(tenantId, owner, hash);
        if (existing.isPresent()) {
            if ("FAILED".equals(existing.get().getStatus())) {
                documents.delete(existing.get());              // a failed upload may be retried
                documents.flush();
            } else {
                throw new DuplicateDocumentException("This file was already uploaded");
            }
        }
        RagDocument doc = new RagDocument();
        doc.setId(UUID.randomUUID().toString());
        doc.setTenantId(tenantId);
        doc.setOwnerEmail(owner);
        doc.setFilename(filename);
        doc.setContentHash(hash);
        doc.setStatus("PROCESSING");
        doc.setChunkCount(0);
        doc.setCreatedAt(LocalDateTime.now());
        documents.save(doc);
        try {
            List<DocumentChunk> chunks = chunker.chunk(text, Map.of("source", filename));
            int indexed = vectors.indexChunks(tenantId, doc.getId(), chunks);
            doc.setChunkCount(indexed);
            doc.setStatus("READY");
            return documents.save(doc);
        } catch (RuntimeException e) {
            log.warn("Document indexing failed: {}", e.getClass().getSimpleName());
            try {
                vectors.deleteDocument(tenantId, doc.getId());
            } catch (RuntimeException cleanup) {
                log.warn("Cleanup after failed indexing also failed: {}", cleanup.getClass().getSimpleName());
            }
            doc.setStatus("FAILED");
            documents.save(doc);
            throw new AiUnavailableException("The document could not be indexed right now");
        }
    }
    public List<RagDocument> list(String owner) {
        return documents.findByTenantIdAndOwnerEmailOrderByCreatedAtDesc(tenantId, owner);
    }
    /** Someone else's document looks exactly like a missing one. */
    public void delete(String owner, String id) {
        RagDocument doc = documents.findByIdAndTenantIdAndOwnerEmail(id, tenantId, owner)
                .orElseThrow(() -> new DocumentNotFoundException("Document not found"));
        vectors.deleteDocument(tenantId, doc.getId());
        documents.delete(doc);
    }
    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}