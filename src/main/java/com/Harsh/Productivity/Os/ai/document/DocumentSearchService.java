package com.Harsh.Productivity.Os.ai.document;
import com.Harsh.Productivity.Os.ai.document.DocumentSearchResult.DocumentHit;
import com.Harsh.Productivity.Os.ai.embedding.HybridDocumentSearchService;
import com.Harsh.Productivity.Os.ai.embedding.HybridSearchCandidate;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.security.UntrustedText;
import com.Harsh.Productivity.Os.ai.tools.VisibleToolException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
/**
 * Searches ONLY the documents the registry says this owner has. A documentId argument can only narrow that
 * set. A foreign id is not "forbidden": it simply does not exist for the caller, and nothing is searched for it.
 */
@Service
public class DocumentSearchService {
    static final int MAX_DOCUMENTS_SEARCHED = 10;
    static final int DEFAULT_TOP_K = 5;
    static final int MAX_TOP_K = 10;
    static final int MAX_QUERY_CHARS = 500;
    static final int EXCERPT_CHARS = 500;
    private record Scored(RagDocument document, HybridSearchCandidate candidate) {
    }
    private final RagDocumentRepository documents;
    private final HybridDocumentSearchService hybrid;
    private final String tenantId;
    public DocumentSearchService(RagDocumentRepository documents, HybridDocumentSearchService hybrid,
                                 @Value("${ai.rag.default-tenant:default-tenant}") String tenantId) {
        this.documents = documents;
        this.hybrid = hybrid;
        this.tenantId = tenantId;
    }
    public DocumentSearchResult search(String owner, String query, Integer topK, String documentId) {
        if (owner == null || owner.isBlank()) {
            throw new AiToolFailureException("A document search was attempted without an owner");
        }
        String cleanQuery = UntrustedText.normalizeLine(query);
        if (cleanQuery.isEmpty()) {
            throw new VisibleToolException("The query must not be empty.");
        }
        if (cleanQuery.length() > MAX_QUERY_CHARS) {
            throw new VisibleToolException("The query must be at most " + MAX_QUERY_CHARS + " characters.");
        }
        int k = topK == null ? DEFAULT_TOP_K : topK;
        if (k < 1 || k > MAX_TOP_K) {
            throw new VisibleToolException("topK must be a whole number between 1 and " + MAX_TOP_K + ".");
        }
        List<RagDocument> mine = documents.findByTenantIdAndOwnerEmailAndStatusOrderByCreatedAtDesc(tenantId, owner, "READY");
        if (documentId != null && !documentId.isBlank()) {
            String wanted = documentId.trim();
            mine = mine.stream().filter(d -> d.getId().equals(wanted)).toList();
            if (mine.isEmpty()) {
                throw new VisibleToolException("You have no searchable document with that id.");
            }
        }
        List<RagDocument> searched = mine.stream().limit(MAX_DOCUMENTS_SEARCHED).toList();
        List<Scored> scored = new ArrayList<>();
        for (RagDocument doc : searched) {
            for (HybridSearchCandidate candidate : hybrid.search(tenantId, doc.getId(), cleanQuery, k)) {
                scored.add(new Scored(doc, candidate));
            }
        }
        scored.sort(Comparator.<Scored>comparingDouble(s -> s.candidate().rrfScore()).reversed()
                .thenComparing(s -> s.document().getId())
                .thenComparingInt(s -> chunkIndex(s.candidate())));
        List<DocumentHit> hits = scored.stream().limit(k)
                .map(s -> new DocumentHit(s.document().getId(), s.document().getFilename(), chunkIndex(s.candidate()),
                        UntrustedText.defang(UntrustedText.block(s.candidate().content(), EXCERPT_CHARS))))
                .toList();
        return new DocumentSearchResult(searched.size(), mine.size() > searched.size(), DocumentSearchResult.NOTICE, hits);
    }
    private static int chunkIndex(HybridSearchCandidate candidate) {
        Object value = candidate.metadata().get("chunkIndex");
        return value instanceof Number n ? n.intValue() : -1;
    }
}