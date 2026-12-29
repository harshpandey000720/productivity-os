package com.Harsh.Productivity.Os.ai.embedding;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class CandidateRankingServiceTest {

    private HybridSearchCandidate candidate(
            String id,
            double score
    ) {
        return new HybridSearchCandidate(
                id,
                "Content " + id,
                score,
                1,
                null,
                0.8,
                null,
                Map.of(
                        "documentId", "doc-1",
                        "chunkIndex", 0
                )
        );
    }

    @Test
    void rrfOrdersAndDeduplicatesCandidates() {
        CandidateRankingService service =
                new CandidateRankingService(
                        new RrfOnlyCandidateReranker()
                );

        var result = service.rank(
                "planning",
                List.of(
                        candidate("a", 0.01),
                        candidate("b", 0.03),
                        candidate("a", 0.02)
                ),
                2
        );

        assertEquals(2, result.size());
        assertEquals("b", result.get(0).embeddingId());
        assertEquals("a", result.get(1).embeddingId());
        assertEquals(0.02, result.get(1).rrfScore(), 1e-9);
    }

    @Test
    void sendsAtMostTwentyCandidatesToReranker() {
        CandidateReranker reranker = (query, candidates, limit) -> {
            assertEquals(20, candidates.size());
            assertEquals("planning", query);

            return List.of(
                    new RerankedCandidate(
                            candidates.getLast(),
                            0.95,
                            1
                    )
            );
        };

        CandidateRankingService service =
                new CandidateRankingService(reranker);

        List<HybridSearchCandidate> candidates =
                IntStream.range(0, 25)
                        .mapToObj(i ->
                                candidate(
                                        "id-" + i,
                                        (25 - i) / 1000.0
                                )
                        )
                        .toList();

        var result = service.rank("planning", candidates, 1);

        assertEquals(1, result.size());
        assertEquals("id-19", result.getFirst().embeddingId());
    }

    @Test
    void preservesSourceMetadata() {
        CandidateRankingService service =
                new CandidateRankingService(
                        new RrfOnlyCandidateReranker()
                );

        var result = service.rank(
                "planning",
                List.of(candidate("a", 0.02)),
                1
        );

        assertEquals(
                "doc-1",
                result.getFirst().metadata().get("documentId")
        );
    }

    @Test
    void emptyCandidatesReturnEmptyResults() {
        CandidateRankingService service =
                new CandidateRankingService(
                        new RrfOnlyCandidateReranker()
                );

        assertTrue(
                service.rank("planning", List.of(), 3).isEmpty()
        );
    }

    @Test
    void rejectsInvalidLimit() {
        CandidateRankingService service =
                new CandidateRankingService(
                        new RrfOnlyCandidateReranker()
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.rank("planning", List.of(), 0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.rank("planning", List.of(), 21)
        );
    }
}