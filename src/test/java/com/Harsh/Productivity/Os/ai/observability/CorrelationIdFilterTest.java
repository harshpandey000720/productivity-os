package com.Harsh.Productivity.Os.ai.observability;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class CorrelationIdFilterTest {

    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    private String run(String incomingHeader, MockHttpServletResponse response) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (incomingHeader != null) {
            request.addHeader(CorrelationIdFilter.HEADER, incomingHeader);
        }
        String[] seen = new String[1];
        filter.doFilter(request, response, (req, res) -> seen[0] = MDC.get(CorrelationIdFilter.MDC_KEY));
        return seen[0];
    }

    @Test
    void aHarmlessClientIdIsKeptAndEchoed() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertEquals("test-correlation-1234", run("test-correlation-1234", response));
        assertEquals("test-correlation-1234", response.getHeader(CorrelationIdFilter.HEADER));
    }

    @Test
    void aMissingIdIsGenerated() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        String id = run(null, response);
        assertTrue(id.matches(UUID_PATTERN));
        assertEquals(id, response.getHeader(CorrelationIdFilter.HEADER));
    }

    @Test
    void aHeaderThatCouldForgeLogLinesIsReplaced() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        String id = run("abcdefgh\r\nINFO forged log line", response);
        assertTrue(id.matches(UUID_PATTERN));
        assertFalse(response.getHeader(CorrelationIdFilter.HEADER).contains("forged"));
    }

    @Test
    void theIdIsRemovedFromTheLoggingContextAfterTheRequest() throws Exception {
        run("test-correlation-1234", new MockHttpServletResponse());
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}