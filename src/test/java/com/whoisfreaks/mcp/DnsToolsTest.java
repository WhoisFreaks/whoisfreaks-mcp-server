package com.whoisfreaks.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DnsToolsTest {

    private static McpStatelessServerFeatures.SyncToolSpecification tool(String name) {
        return WhoisFreaksMcpServer.toolSpecs(context -> null).stream()
                .filter(spec -> spec.tool().name().equals(name))
                .findFirst().orElseThrow();
    }

    private static JsonNode property(String tool, String name) {
        JsonNode schema = new ObjectMapper().valueToTree(tool(tool).tool().inputSchema());
        return schema.path("properties").path(name);
    }

    @ParameterizedTest
    @ValueSource(strings = {"dnsLookup", "bulkDnsLookup"})
    void cnameDepthGoesUpTo15(String tool) {
        assertEquals(0, property(tool, "cnameDepth").path("minimum").asInt(-1));
        assertEquals(15, property(tool, "cnameDepth").path("maximum").asInt());
    }

    @Test
    void reverseSearchTakesSpf() {
        assertTrue(property("reverseDnsLookup", "type").path("enum").toString().contains("\"spf\""));
    }

    @Test
    void historyListsSpf() {
        assertTrue(property("dnsHistory", "type").path("description").asText().contains("SPF"));
    }

    @Test
    void reverseSearchSaysSoaNeedsTheContactMailbox() {
        assertTrue(property("reverseDnsLookup", "value").path("description").asText().contains("contact mailbox for SOA"));
    }
}
