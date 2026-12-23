package com.Harsh.Productivity.Os.ai.mcp;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExternalMcpPropertiesTest {

    @Test
    void defaultsToOnlyTheReadOnlyTimeTool() {
        ExternalMcpProperties properties = new ExternalMcpProperties(
                true,
                "uvx",
                List.of("mcp-server-time"),
                null,
                null
        );

        assertEquals(List.of("get_current_time"), properties.allowedTools());
        assertEquals("external-time", properties.clientKey());
    }

    @Test
    void rejectsToolsOutsideTheConfiguredSafetyAllowlist() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExternalMcpProperties(
                        true,
                        "uvx",
                        List.of("some-server"),
                        List.of("delete_file"),
                        "external-time"
                )
        );
    }

    @Test
    void rejectsDuplicateToolNames() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExternalMcpProperties(
                        true,
                        "uvx",
                        List.of("mcp-server-time"),
                        List.of("get_current_time", "get_current_time"),
                        "external-time"
                )
        );
    }
}