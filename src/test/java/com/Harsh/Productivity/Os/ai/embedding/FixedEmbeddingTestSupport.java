package com.Harsh.Productivity.Os.ai.embedding;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
abstract class FixedEmbeddingTestSupport {
    @MockitoBean
    private EmbeddingService embeddingService;
    @BeforeEach
    void configureTestEmbeddings() {
        List<Float> values = new ArrayList<>(Collections.nCopies(768, 0.0f));
        values.set(0, 1.0f);
        List<Float> fixedVector = List.copyOf(values);
        when(embeddingService.embedDocument(anyString()))
                .thenReturn(fixedVector);
        when(embeddingService.embedQuery(anyString()))
                .thenReturn(fixedVector);
    }
}