package com.whoisfreaks.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.whoisfreaks.mcp.oauth.OAuthSettings;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Clients on a newer MCP spec than the SDK (2025-11-25, such as the Antigravity App and CLI) send
 * fields the SDK has no place for, like capabilities.elicitation.form. Both transports must ignore
 * them and serve the request instead of answering -32603 "Unrecognized field".
 * No request here reaches api.whoisfreaks.com: the only tool call carries no key.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NewerClientsTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** An initialize as a 2025-11-25 client sends it, with unknown fields at several levels. */
    private static final String INITIALIZE = """
            {"protocolVersion": "2025-11-25",
             "capabilities": {"elicitation": {"form": {}, "url": {}},
                              "sampling": {"context": {}, "tools": {}},
                              "roots": {"listChanged": true},
                              "tasks": {"requests": {"elicitation": {"create": {}}}}},
             "clientInfo": {"name": "antigravity", "title": "Antigravity", "version": "1.5.31",
                            "websiteUrl": "https://antigravity.google",
                            "icons": [{"src": "https://antigravity.google/icon.png"}]}}""";

    /** A tools/call with a 2025-11-25 task field and request metadata. */
    private static final String CALL_LOOKUP = """
            {"name": "liveWhoisLookup", "arguments": {"domainName": "example.com"},
             "task": {"ttl": 60000}, "_meta": {"progressToken": "p1"}}""";

    private final HttpClient client = HttpClient.newHttpClient();
    private Server apiKeyOnly;
    private Server withOAuth;
    /** /mcp and the bare host on a server taking API keys only, and on one with OAuth on, as in production. */
    private List<String> endpoints;

    @BeforeAll
    void start() throws Exception {
        apiKeyOnly = WhoisFreaksHttpServer.start(0, null);
        // No request here carries a token, so these addresses are never called.
        withOAuth = WhoisFreaksHttpServer.start(0, new OAuthSettings("http://127.0.0.1:9", "https://mcp.test",
                URI.create("http://127.0.0.1:9/oauth2/jwks"), "http://127.0.0.1:9", "unused"));
        endpoints = List.of(url(apiKeyOnly, "/mcp"), url(apiKeyOnly, "/"), url(withOAuth, "/mcp"), url(withOAuth, "/"));
    }

    @AfterAll
    void stop() throws Exception {
        apiKeyOnly.stop();
        withOAuth.stop();
    }

    @Test
    void httpInitializeFromANewerClientSucceeds() throws Exception {
        for (String endpoint : endpoints) {
            HttpResponse<String> response = post(endpoint, rpc(1, "initialize", INITIALIZE));

            assertEquals(200, response.statusCode(), endpoint + " " + response.body());
            JsonNode reply = JSON.readTree(response.body());
            assertFalse(reply.has("error"), endpoint + " " + response.body());
            assertEquals(WhoisFreaksMcpServer.SERVER_NAME, reply.path("result").path("serverInfo").path("name").asText());
            assertFalse(reply.path("result").path("protocolVersion").asText().isEmpty(), endpoint + " " + response.body());
        }
    }

    @Test
    void httpToolCallWithUnknownFieldsReachesTheTool() throws Exception {
        for (String endpoint : endpoints) {
            HttpResponse<String> response = post(endpoint, rpc(2, "tools/call", CALL_LOOKUP));

            assertEquals(200, response.statusCode(), endpoint + " " + response.body());
            JsonNode reply = JSON.readTree(response.body());
            assertFalse(reply.has("error"), endpoint + " " + response.body());
            // Without a key the tool answers with its own message: the request got past parsing.
            assertTrue(reply.path("result").path("isError").asBoolean(), endpoint + " " + response.body());
            String text = reply.path("result").path("content").path(0).path("text").asText();
            assertTrue(text.contains("X-API-Key"), endpoint + " " + text);
        }
    }

    @Test
    @Timeout(30)
    void stdioInitializeFromANewerClientSucceeds() throws Exception {
        PipedOutputStream toServer = new PipedOutputStream();
        PipedInputStream serverIn = new PipedInputStream(toServer, 1 << 16);
        LineCollector serverOut = new LineCollector();
        McpSyncServer stdio = WhoisFreaksMcpServer.stdioServer(
                new StdioServerTransportProvider(WhoisFreaksMcpServer.objectMapper(), serverIn, serverOut),
                WhoisFreaksMcpServer.toolSpecs(context -> new WhoisFreaksService("")));
        try {
            send(toServer, rpc(1, "initialize", INITIALIZE));
            JsonNode initialize = JSON.readTree(serverOut.next());
            assertFalse(initialize.has("error"), initialize.toString());
            assertEquals(WhoisFreaksMcpServer.SERVER_NAME, initialize.path("result").path("serverInfo").path("name").asText());

            send(toServer, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
            send(toServer, rpc(2, "tools/list", "{\"_meta\": {\"progressToken\": \"p2\"}}"));
            JsonNode list = JSON.readTree(serverOut.next());
            assertFalse(list.has("error"), list.toString());
            assertTrue(list.path("result").path("tools").size() > 0, list.toString());
        } finally {
            stdio.close();
            toServer.close();
        }
    }

    private static String url(Server server, String path) {
        return "http://127.0.0.1:" + ((ServerConnector) server.getConnectors()[0]).getLocalPort() + path;
    }

    private HttpResponse<String> post(String endpoint, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** A JSON-RPC request on one line, as stdio needs it. */
    private static String rpc(int id, String method, String params) throws IOException {
        ObjectNode request = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", id).put("method", method);
        request.set("params", JSON.readTree(params));
        return request.toString();
    }

    private static void send(OutputStream out, String line) throws IOException {
        out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** The stdio server's output, one JSON-RPC message per line. */
    private static final class LineCollector extends OutputStream {
        private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        private final ByteArrayOutputStream current = new ByteArrayOutputStream();

        @Override
        public synchronized void write(int b) {
            if (b == '\n') {
                lines.add(current.toString(StandardCharsets.UTF_8));
                current.reset();
            } else {
                current.write(b);
            }
        }

        String next() throws InterruptedException {
            String line = lines.poll(10, TimeUnit.SECONDS);
            assertNotNull(line, "no reply from the stdio server within 10 seconds");
            return line;
        }
    }
}
