package com.Harsh.Productivity.Os.ai.document;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface RagDocumentRepository extends JpaRepository<RagDocument, String> {
    List<RagDocument> findByTenantIdAndOwnerEmailOrderByCreatedAtDesc(String tenantId, String ownerEmail);
    List<RagDocument> findByTenantIdAndOwnerEmailAndStatusOrderByCreatedAtDesc(String tenantId, String ownerEmail, String status);
    Optional<RagDocument> findByIdAndTenantIdAndOwnerEmail(String id, String tenantId, String ownerEmail);
    Optional<RagDocument> findByTenantIdAndOwnerEmailAndContentHash(String tenantId, String ownerEmail, String contentHash);
}