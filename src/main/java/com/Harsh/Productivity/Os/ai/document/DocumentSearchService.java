package com.Harsh.Productivity.Os.ai.document;
import com.Harsh.Productivity.Os.ai.document.DocumentSearchResult.DocumentHit;
import com.Harsh.Productivity.Os.ai.embedding.HybridDocumentSearchService;
import com.Harsh.Productivity.Os.ai.embedding.HybridSearchCandidate;
import com.Harsh.Productivity.Os.ai.exception.AiToolFailureException;
import com.Harsh.Productivity.Os.ai.security.UntrustedText;
import com.Harsh.Productivity.Os.ai.tools.VisibleToolException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.List;
import com.Harsh.Productivity.Os.ai.embedding.CandidateRankingService;
import java.util.LinkedHashMap;
import java.util.Map;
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
    private final CandidateRankingService ranking;
    private record Scored(RagDocument document, HybridSearchCandidate candidate) {
    }
    private final RagDocumentRepository documents;
    private final HybridDocumentSearchService hybrid;
    private final String tenantId;
    public DocumentSearchService(RagDocumentRepository documents, HybridDocumentSearchService hybrid,CandidateRankingService ranking,
                                 @Value("${ai.rag.default-tenant:default-tenant}") String tenantId) {
        this.documents = documents;
        this.hybrid = hybrid;
        this.tenantId = tenantId;
        this.ranking = ranking;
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
        int candidateCount = Math.min(20, Math.max(12, k * 3));
        Map<String, Scored> byId = new LinkedHashMap<>();
        for (RagDocument doc : searched) {
            List<HybridSearchCandidate> candidates =
                    hybrid.search(
                            tenantId,
                            doc.getId(),
                            cleanQuery,
                            candidateCount
                    );
            for (HybridSearchCandidate candidate : candidates) {
                byId.putIfAbsent(
                        candidate.embeddingId(),
                        new Scored(doc, candidate)
                );
            }
        }
        List<HybridSearchCandidate> ranked = ranking.rank(
                cleanQuery,
                byId.values().stream()
                        .map(Scored::candidate)
                        .toList(),
                k
        );
        List<DocumentHit> hits = ranked.stream()
                .map(candidate -> {
                    Scored item = byId.get(candidate.embeddingId());
                    return new DocumentHit(
                            item.document().getId(),
                            item.document().getFilename(),
                            chunkIndex(candidate),
                            UntrustedText.defang(
                                    UntrustedText.block(
                                            candidate.content(),
                                            EXCERPT_CHARS
                                    )
                            )
                    );
                })
                .toList();
        return new DocumentSearchResult(searched.size(), mine.size() > searched.size(), DocumentSearchResult.NOTICE, hits);
    }
    private static int chunkIndex(HybridSearchCandidate candidate) {
        Object value = candidate.metadata().get("chunkIndex");
        return value instanceof Number n ? n.intValue() : -1;
    }
}