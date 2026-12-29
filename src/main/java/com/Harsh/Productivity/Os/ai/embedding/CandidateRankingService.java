package com.Harsh.Productivity.Os.ai.embedding;
import org.springframework.stereotype.Service;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
@Service
public class CandidateRankingService {
    private static final int MAX_RERANK_CANDIDATES = 20;
    private final CandidateReranker reranker;
    public CandidateRankingService(CandidateReranker reranker) {
        this.reranker = reranker;
    }
    public List<HybridSearchCandidate> rank(
            String query,
            List<HybridSearchCandidate> candidates,
            int limit
    ) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException(
                    "query must not be blank"
            );
        }

        if (limit < 1 || limit > MAX_RERANK_CANDIDATES) {
            throw new IllegalArgumentException(
                    "limit must be between 1 and 20"
            );
        }

        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }

        Map<String, HybridSearchCandidate> unique =
                new LinkedHashMap<>();

        candidates.stream()
                .sorted(
                        Comparator.comparingDouble(
                                        HybridSearchCandidate::rrfScore
                                )
                                .reversed()
                                .thenComparing(
                                        HybridSearchCandidate::embeddingId
                                )
                )
                .forEach(candidate ->
                        unique.putIfAbsent(
                                candidate.embeddingId(),
                                candidate
                        )
                );

        List<HybridSearchCandidate> shortlist =
                unique.values().stream()
                        .limit(MAX_RERANK_CANDIDATES)
                        .toList();

        return reranker.rerank(query, shortlist, limit)
                .stream()
                .map(RerankedCandidate::candidate)
                .toList();
    }
}