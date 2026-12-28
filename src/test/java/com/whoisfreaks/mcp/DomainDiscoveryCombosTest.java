package com.whoisfreaks.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** includeCombos of domainDiscovery: in the schema, read from the call, and sent only with a keyword. */
class DomainDiscoveryCombosTest {

    private static final String DOMAIN_URL = "https://api.whoisfreaks.com/v3.0/domain/typos?apiKey=test-key";
    private static final String SUBDOMAIN_URL = "https://api.whoisfreaks.com/v3.0/subdomains/typos?apiKey=test-key";

    private final WhoisFreaksService service = new WhoisFreaksService("test-key");

    private static class RecordingService extends WhoisFreaksService {
        private Boolean includeCombos;
        private int calls;

        RecordingService() {
            super("test-key");
        }

        @Override
        public String domainTyposquats(String keyword, String pattern, String pageToken, Integer fetchSize,
                                       Boolean includeCombos) {
            this.includeCombos = includeCombos;
            calls++;
            return "ok";
        }
    }

    private static McpStatelessServerFeatures.SyncToolSpecification tool(String name, WhoisFreaksService service) {
        return WhoisFreaksMcpServer.toolSpecs(context -> service).stream()
                .filter(spec -> spec.tool().name().equals(name))
                .findFirst().orElseThrow();
    }

    private static JsonNode schema(String name) {
        return new ObjectMapper().valueToTree(tool(name, null).tool().inputSchema());
    }

    private static Boolean includeCombosReadFrom(Object value) {
        RecordingService recorder = new RecordingService();
        Map<String, Object> args = new HashMap<>(Map.of("keyword", "google"));
        if (value != null) args.put("includeCombos", value);
        tool("domainDiscovery", recorder).callHandler()
                .apply(null, new McpSchema.CallToolRequest("domainDiscovery", args));
        assertEquals(1, recorder.calls);
        return recorder.includeCombos;
    }

    @Test
    void schemaHasIncludeCombosAsAnOptionalBoolean() {
        JsonNode schema = schema("domainDiscovery");
        assertEquals("boolean", schema.path("properties").path("includeCombos").path("type").asText());
        assertFalse(schema.path("required").toString().contains("includeCombos"));
    }

    @Test
    void subdomainToolHasNoIncludeCombos() {
        assertTrue(schema("subdomainTyposquatting").path("properties").path("includeCombos").isMissingNode());
    }

    @Test
    void toolPassesIncludeCombosOn() {
        assertEquals(true, includeCombosReadFrom(true));
        assertEquals(false, includeCombosReadFrom(false));
        assertNull(includeCombosReadFrom(null));
        assertNull(includeCombosReadFrom("true"));
    }

    @Test
    void trueWithKeywordIsSent() {
        assertEquals(DOMAIN_URL + "&keyword=google&includeCombos=true",
                service.domainTyposUrl("google", null, null, null, true));
    }

    @Test
    void missingOrFalseLeavesTheUrlUnchanged() {
        String url = DOMAIN_URL + "&keyword=google&pageToken=a%2Bb%3D&fetch_size=50";
        assertEquals(url, service.domainTyposUrl("google", null, "a+b=", 50, null));
        assertEquals(url, service.domainTyposUrl("google", null, "a+b=", 50, false));
    }

    @Test
    void notSentWithPattern() {
        assertEquals(DOMAIN_URL + "&pattern=*paypa*",
                service.domainTyposUrl(null, "*paypa*", null, null, true));
    }

    @Test
    void sentAgainWithPageToken() {
        assertEquals(DOMAIN_URL + "&keyword=google&pageToken=next&includeCombos=true",
                service.domainTyposUrl("google", null, "next", null, true));
    }

    @Test
    void subdomainUrlIsUnchanged() {
        assertEquals(SUBDOMAIN_URL + "&keyword=google&pageToken=next&fetch_size=50",
                service.subdomainTyposUrl("google", null, "next", 50));
        assertEquals(SUBDOMAIN_URL + "&pattern=payp%3Fl*",
                service.subdomainTyposUrl(null, "payp?l*", null, null));
    }
}
