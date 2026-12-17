package com.whoisfreaks.mcp;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whoisfreaks.mcp.oauth.OAuthSettings;
import com.whoisfreaks.mcp.tools.AccountTools;
import com.whoisfreaks.mcp.tools.ContactTools;
import com.whoisfreaks.mcp.tools.DnsTools;
import com.whoisfreaks.mcp.tools.DomainTools;
import com.whoisfreaks.mcp.tools.FeedTools;
import com.whoisfreaks.mcp.tools.IpTools;
import com.whoisfreaks.mcp.tools.IpWhoisTools;
import com.whoisfreaks.mcp.tools.SslTools;
import com.whoisfreaks.mcp.tools.WhoisTools;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * WhoisFreaks MCP Server.
 *
 * Exposes the WhoisFreaks lookup APIs of the published OpenAPI spec as MCP tools:
 *   WHOIS:   liveWhoisLookup, bulkWhoisLookup, whoisHistory, reverseWhoisLookup
 *   IP/ASN:  ipWhoisLookup, asnWhoisLookup
 *   DNS:     dnsLookup, bulkDnsLookup, dnsHistory, reverseDnsLookup
 *   IP:      ipGeolocation, bulkIpGeolocation, ipSecurity, bulkIpSecurity
 *   Domain:  domainAvailability, bulkDomainAvailability, subdomainLookup, domainDiscovery,
 *            subdomainTyposquatting, domainReputation
 *   SSL:     sslLookup
 *   Account: apiKeyUsage
 *
 * Two modes:
 *   stdio (default)       — single user; the API key comes from the WHOISFREAKS_API_KEY
 *                           environment variable. Without it the server still starts and
 *                           lists its tools, but tool calls return an error.
 *   HTTP  (--http flag or MCP_TRANSPORT=http)
 *                         — hosted, multi-user; every request carries the caller's own API key
 *                           (see {@link WhoisFreaksHttpServer}). With OAUTH_ISSUER set, users can
 *                           also sign in with OAuth instead, as the WhoisFreaks plugin in ChatGPT
 *                           and Codex does (see {@link OAuthSettings})
 */
public class WhoisFreaksMcpServer {

    static final String SERVER_NAME = "whoisfreaks-mcp-server";

    public static void main(String[] args) throws Exception {
        boolean httpMode = Arrays.asList(args).contains("--http")
                || "http".equalsIgnoreCase(System.getenv("MCP_TRANSPORT"));
        if (httpMode) {
            String port = System.getenv("PORT");
            WhoisFreaksHttpServer.run(port != null && !port.isBlank() ? Integer.parseInt(port) : 3100,
                    OAuthSettings.fromEnvironment());
        } else {
            runStdio();
        }
    }

    /**
     * All tool specifications, with their titles, annotations and the shared behaviour note;
     * {@code services} supplies the WhoisFreaksService to use for each call.
     */
    static List<McpStatelessServerFeatures.SyncToolSpecification> toolSpecs(
            Function<McpTransportContext, WhoisFreaksService> services) {
        List<McpStatelessServerFeatures.SyncToolSpecification> allTools = new ArrayList<>();
        allTools.addAll(new WhoisTools(services).specs());     // liveWhoisLookup, bulkWhoisLookup, whoisHistory, reverseWhoisLookup
        allTools.addAll(new IpWhoisTools(services).specs());   // ipWhoisLookup, asnWhoisLookup
        allTools.addAll(new DnsTools(services).specs());       // dnsLookup, bulkDnsLookup, dnsHistory, reverseDnsLookup
        allTools.addAll(new IpTools(services).specs());        // ipGeolocation, bulkIpGeolocation, ipSecurity, bulkIpSecurity
        allTools.addAll(new DomainTools(services).specs());    // domainAvailability, bulkDomainAvailability, subdomainLookup,
                                                               // domainDiscovery, subdomainTyposquatting, domainReputation
        allTools.addAll(new SslTools(services).specs());       // sslLookup
        allTools.addAll(new ContactTools(services).specs());   // contactDetails, signupFraudCheck
        allTools.addAll(new FeedTools(services).specs());      // newlyRegisteredDomains, droppedDomains, databaseFileStatus, snapshotStatus
        allTools.addAll(new AccountTools(services).specs());   // apiKeyUsage
        return allTools.stream().map(WhoisFreaksMcpServer::withBehaviorInfo).toList();
    }

    /**
     * JSON mapper that ignores fields it does not know, so clients on a newer MCP spec than the SDK
     * (for example capabilities.elicitation.form from 2025-11-25) are still served. Give it to the
     * transport and to the McpServer builder: the builder otherwise parses requests such as
     * initialize with its own strict mapper.
     */
    static ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }

    /**
     * Version reported to MCP clients. Read from the jar manifest
     * (Implementation-Version, set from pom.xml by the shade plugin) so it
     * always matches the released version. Falls back to "dev" when running
     * from an IDE or unpackaged classes.
     */
    static String serverVersion() {
        String version = WhoisFreaksMcpServer.class.getPackage().getImplementationVersion();
        return (version == null || version.isBlank()) ? "dev" : version;
    }

    private static void runStdio() {
        // Start even without a key, so MCP clients and registries (e.g. Glama)
        // can still list the tools. Tool calls then return a clear error.
        String apiKey = System.getenv("WHOISFREAKS_API_KEY");
        boolean hasApiKey = apiKey != null && !apiKey.isBlank();
        if (!hasApiKey) {
            System.err.println("[whoisfreaks-mcp] WARNING: WHOISFREAKS_API_KEY environment variable is not set.");
            System.err.println("[whoisfreaks-mcp] Tools are listed, but every tool call will return an error until the key is set.");
            System.err.println("[whoisfreaks-mcp] Get a free key at https://billing.whoisfreaks.com/signup");
        }

        WhoisFreaksService service = new WhoisFreaksService(hasApiKey ? apiKey : "");
        List<McpStatelessServerFeatures.SyncToolSpecification> allTools = toolSpecs(context -> service);
        if (!hasApiKey) {
            allTools = allTools.stream().map(WhoisFreaksMcpServer::requireApiKey).toList();
        }
        System.err.println("[whoisfreaks-mcp] Registered " + allTools.size() + " tools.");

        McpSyncServer server = stdioServer(new StdioServerTransportProvider(objectMapper()), allTools);

        System.err.println("[whoisfreaks-mcp] Server started. Listening on stdio.");

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.err.println("[whoisfreaks-mcp] Shutting down.");
            try { server.close(); } catch (Exception ignored) {}
        }));

        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * The stdio server over {@code transport}. The tools are written for the stateless (HTTP)
     * server, so they are adapted to the stdio session server here.
     */
    static McpSyncServer stdioServer(StdioServerTransportProvider transport,
            List<McpStatelessServerFeatures.SyncToolSpecification> tools) {
        List<McpServerFeatures.SyncToolSpecification> stdioTools = new ArrayList<>();
        for (McpStatelessServerFeatures.SyncToolSpecification spec : tools) {
            stdioTools.add(McpServerFeatures.SyncToolSpecification.builder()
                    .tool(spec.tool())
                    .callHandler((exchange, request) -> spec.callHandler().apply(exchange.transportContext(), request))
                    .build());
        }

        return McpServer.sync(transport)
                .objectMapper(objectMapper())
                .serverInfo(SERVER_NAME, serverVersion())
                .capabilities(McpSchema.ServerCapabilities.builder()
                        .tools(true)
                        .build())
                .tools(stdioTools)
                .build();
    }

    private static final String MISSING_API_KEY_MESSAGE =
            "WHOISFREAKS_API_KEY is not set. Get a free API key at https://billing.whoisfreaks.com/signup, "
            + "add it as the WHOISFREAKS_API_KEY environment variable in your MCP client config, "
            + "then restart the server.";

    /** Behaviour shared by every tool, appended to each description. */
    private static final String BEHAVIOR_NOTE = """

            Behavior: read-only. Makes one request to the WhoisFreaks API for your WhoisFreaks account \
            (identified by the WHOISFREAKS_API_KEY environment variable or, on the hosted server, by the \
            API key sent with the request or the account connected with OAuth) and uses that account's API \
            credits; nothing is created or changed. \
            If the call fails, the result is a short message instead of data, for example: the API key \
            was refused (invalid, or plan or credits used up) with what to do next, domain extension not \
            supported (HTTP 403), no data found (HTTP 404), or rate limit reached (HTTP 429).""";

    /** Tools whose behaviour differs from BEHAVIOR_NOTE. */
    private static final String STATUS_NOTE = """

            Behavior: read-only. Reads the publishing status of WhoisFreaks database files; it needs no API \
            credits from your WhoisFreaks account (identified by the WHOISFREAKS_API_KEY environment variable \
            or, on the hosted server, by the API key sent with the request or the account connected with \
            OAuth) and changes nothing. If the call fails the result is a short message instead of data.""";

    private static final String DATA_FEED_NOTE = """

            Behavior: read-only. Makes one request to the WhoisFreaks data feed API for your WhoisFreaks \
            account (identified by the WHOISFREAKS_API_KEY environment variable or, on the hosted server, by \
            the API key sent with the request or the account connected with OAuth) and counts against that \
            account's data subscription; nothing is created or changed. If the call fails, the result is a \
            short message instead of data, for example: the API key was refused (invalid, or no data \
            subscription) with what to do next, no file for that date (HTTP 404), or rate limit reached \
            (HTTP 429).""";

    private static final Map<String, String> BEHAVIOR_NOTES = Map.of(
            "apiKeyUsage", """

            Behavior: read-only. Reads the usage of your WhoisFreaks account's API key (identified by the \
            WHOISFREAKS_API_KEY environment variable or, on the hosted server, by the API key sent with the \
            request or the account connected with OAuth); it looks nothing up and changes nothing. If the \
            key is refused the result is a short message saying why instead of data.""",
            "newlyRegisteredDomains", DATA_FEED_NOTE,
            "droppedDomains", DATA_FEED_NOTE,
            "databaseFileStatus", STATUS_NOTE,
            "snapshotStatus", STATUS_NOTE);

    private static final Set<String> ACCOUNT_TOOLS = Set.of("apiKeyUsage", "databaseFileStatus", "snapshotStatus");

    private static final Map<String, String> TITLES = Map.ofEntries(
            Map.entry("liveWhoisLookup", "Live WHOIS lookup"),
            Map.entry("bulkWhoisLookup", "Bulk WHOIS lookup"),
            Map.entry("whoisHistory", "WHOIS history"),
            Map.entry("reverseWhoisLookup", "Reverse WHOIS search"),
            Map.entry("ipWhoisLookup", "IP WHOIS lookup"),
            Map.entry("asnWhoisLookup", "ASN WHOIS lookup"),
            Map.entry("dnsLookup", "DNS lookup"),
            Map.entry("bulkDnsLookup", "Bulk DNS lookup"),
            Map.entry("dnsHistory", "DNS history"),
            Map.entry("reverseDnsLookup", "Reverse DNS search"),
            Map.entry("ipGeolocation", "IP geolocation"),
            Map.entry("bulkIpGeolocation", "Bulk IP geolocation"),
            Map.entry("ipSecurity", "IP reputation check"),
            Map.entry("bulkIpSecurity", "Bulk IP reputation check"),
            Map.entry("domainAvailability", "Domain availability check"),
            Map.entry("bulkDomainAvailability", "Bulk domain availability check"),
            Map.entry("subdomainLookup", "Subdomain lookup"),
            Map.entry("domainDiscovery", "Domain typosquatting search"),
            Map.entry("subdomainTyposquatting", "Subdomain typosquatting search"),
            Map.entry("domainReputation", "Domain reputation check"),
            Map.entry("sslLookup", "SSL certificate lookup"),
            Map.entry("apiKeyUsage", "API key usage"),
            Map.entry("contactDetails", "Website contact details"),
            Map.entry("signupFraudCheck", "Signup fraud check"),
            Map.entry("newlyRegisteredDomains", "Newly registered domains"),
            Map.entry("droppedDomains", "Dropped domains"),
            Map.entry("databaseFileStatus", "Database file status"),
            Map.entry("snapshotStatus", "Database snapshot status"));

    /**
     * Adds a human-readable title, MCP tool annotations (read-only, non-destructive, and
     * open-world except for the account tools) and the shared behaviour note to a tool definition.
     */
    private static McpStatelessServerFeatures.SyncToolSpecification withBehaviorInfo(
            McpStatelessServerFeatures.SyncToolSpecification spec) {
        McpSchema.Tool tool = spec.tool();
        String title = TITLES.getOrDefault(tool.name(), tool.name());
        McpSchema.Tool annotated = McpSchema.Tool.builder()
                .name(tool.name())
                .title(title)
                .description(tool.description().strip() + BEHAVIOR_NOTES.getOrDefault(tool.name(), BEHAVIOR_NOTE))
                .inputSchema(tool.inputSchema())
                .annotations(new McpSchema.ToolAnnotations(title, true, false, true,
                        !ACCOUNT_TOOLS.contains(tool.name()), null))
                .build();
        return new McpStatelessServerFeatures.SyncToolSpecification(annotated, spec.callHandler());
    }

    /**
     * Keeps the tool's definition (name, description, input schema) so it is
     * still listed, but makes every call return an error explaining that the
     * API key is missing instead of calling the WhoisFreaks API.
     */
    private static McpStatelessServerFeatures.SyncToolSpecification requireApiKey(
            McpStatelessServerFeatures.SyncToolSpecification spec) {
        return new McpStatelessServerFeatures.SyncToolSpecification(spec.tool(),
                (context, request) -> new McpSchema.CallToolResult(
                        List.of(new McpSchema.TextContent(MISSING_API_KEY_MESSAGE)), true));
    }
}
