package com.Harsh.Productivity.Os.ai.document;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;
/** The registry of who owns which document id. The embedding store only knows ids; this table knows owners. */
@Entity
@Table(name = "rag_document")
@Getter
@Setter
@NoArgsConstructor
public class RagDocument {
    @Id
    @Column(length = 36)
    private String id;
    @Column(name = "tenant_id", nullable = false, length = 36)
    private String tenantId;
    @Column(name = "owner_email", nullable = false)
    private String ownerEmail;
    @Column(nullable = false)
    private String filename;
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;
    @Column(nullable = false, length = 20)
    private String status;           // PROCESSING, READY, FAILED
    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}