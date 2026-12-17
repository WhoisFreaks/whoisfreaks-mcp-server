package com.whoisfreaks.mcp;

import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The annotations and behaviour note every tool advertises, which plugin directories review: every tool only reads,
 * and every tool but apiKeyUsage, databaseFileStatus and snapshotStatus, which read the caller's own account or
 * WhoisFreaks file metadata, looks up open-ended internet data.
 */
class ToolAnnotationsTest {

    private final List<McpSchema.Tool> tools = WhoisFreaksMcpServer.toolSpecs(context -> null).stream()
            .map(McpStatelessServerFeatures.SyncToolSpecification::tool)
            .toList();

    @Test
    void everyToolIsReadOnlyAndNotDestructive() {
        assertEquals(28, tools.size());
        for (McpSchema.Tool tool : tools) {
            assertTrue(tool.annotations().readOnlyHint(), tool.name());
            assertFalse(tool.annotations().destructiveHint(), tool.name());
            assertTrue(tool.annotations().idempotentHint(), tool.name());
        }
    }

    @Test
    void onlyTheAccountAndStatusToolsAreClosedWorld() {
        Set<String> closedWorld = Set.of("apiKeyUsage", "databaseFileStatus", "snapshotStatus");
        for (McpSchema.Tool tool : tools) {
            assertEquals(!closedWorld.contains(tool.name()), tool.annotations().openWorldHint(), tool.name());
        }
    }

    @Test
    void everyBehaviorNoteCoversOAuth() {
        for (McpSchema.Tool tool : tools) {
            assertTrue(tool.description().contains("or the account connected with OAuth"), tool.name());
        }
    }
}
