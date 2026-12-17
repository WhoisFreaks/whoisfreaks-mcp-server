package com.whoisfreaks.mcp.tools;

import com.whoisfreaks.mcp.WhoisFreaksService;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class FeedTools {

    private final Function<McpTransportContext, WhoisFreaksService> services;

    public FeedTools(Function<McpTransportContext, WhoisFreaksService> services) {
        this.services = services;
    }

    public List<McpStatelessServerFeatures.SyncToolSpecification> specs() {
        return List.of(newlyRegisteredSpec(), droppedSpec(), fileStatusSpec(), snapshotStatusSpec());
    }

    private static final String LIST_PROPERTIES = """
                    "date": {
                      "type": "string",
                      "description": "Day of the list, yyyy-MM-dd. Default: the latest available day. databaseFileStatus gives the available range."
                    },
                    "tlds": {
                      "type": "string",
                      "description": "Comma-separated extensions to keep, without dots. Example: com,net,io. Default: all"
                    },
                    "offset": {
                      "type": "integer",
                      "minimum": 0,
                      "description": "How many domains of the list to skip. Default: 0"
                    },
                    "limit": {
                      "type": "integer",
                      "minimum": 1,
                      "maximum": %d,
                      "description": "How many domains to return, at most %d. Default: 100"
                    }
            """.formatted(WhoisFreaksService.DOMAIN_LIST_MAX, WhoisFreaksService.DOMAIN_LIST_MAX);

    private static final String LIST_RESULT = """
            Returns totalDomains (the size of the day's list after the tlds filter), the domains from offset, and
            nextOffset when there are more. A day can hold hundreds of thousands of domains, so filter by tlds and read
            only what you need: every call fetches the list again and counts against the data subscription.""";

    private McpStatelessServerFeatures.SyncToolSpecification newlyRegisteredSpec() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "scope": {
                      "type": "string",
                      "enum": ["all", "gtld", "cctld"],
                      "description": "all: gTLDs and ccTLDs (the default). gtld: generic extensions such as .com and .io. cctld: country extensions such as .de and .uk."
                    },
                %s
                  }
                }
                """.formatted(LIST_PROPERTIES);
        return new McpStatelessServerFeatures.SyncToolSpecification(
                new McpSchema.Tool(
                        "newlyRegisteredDomains",
                        """
                        List the domain names newly registered on a given day, from the WhoisFreaks daily newly registered domains
                        feed.
                        Use this to spot new domains as they appear: new registrations under a brand or keyword (filter the result
                        yourself), fresh domains in an extension, or a day's volume. To find look-alikes of a brand across all
                        registered domains use domainDiscovery; for the WHOIS of a domain from the list use liveWhoisLookup.
                        Needs a WhoisFreaks newly registered domains data subscription on the account; without one it returns
                        a short message saying so and where to get one.
                        """ + LIST_RESULT,
                        schema),
                (context, request) -> {
                    Map<String, Object> args = request.arguments() != null ? request.arguments() : Map.of();
                    return result(services.apply(context).newlyRegisteredDomains(str(args, "scope"), str(args, "date"),
                            str(args, "tlds"), integer(args, "offset"), integer(args, "limit")));
                }
        );
    }

    private McpStatelessServerFeatures.SyncToolSpecification droppedSpec() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                %s
                  }
                }
                """.formatted(LIST_PROPERTIES);
        return new McpStatelessServerFeatures.SyncToolSpecification(
                new McpSchema.Tool(
                        "droppedDomains",
                        """
                        List the domain names that dropped on a given day: they were deleted by the registry after expiring and
                        can be registered again.
                        Use this to find expired names worth re-registering, or to check whether a domain you watch has dropped.
                        To check one domain directly use domainAvailability.
                        Needs a WhoisFreaks expiring and dropped domains data subscription on the account; without one it returns
                        a short message saying so and where to get one.
                        """ + LIST_RESULT,
                        schema),
                (context, request) -> {
                    Map<String, Object> args = request.arguments() != null ? request.arguments() : Map.of();
                    return result(services.apply(context).droppedDomains(str(args, "date"), str(args, "tlds"),
                            integer(args, "offset"), integer(args, "limit")));
                }
        );
    }

    private McpStatelessServerFeatures.SyncToolSpecification fileStatusSpec() {
        String schema = """
                {
                  "type": "object",
                  "properties": {}
                }
                """;
        return new McpStatelessServerFeatures.SyncToolSpecification(
                new McpSchema.Tool(
                        "databaseFileStatus",
                        """
                        Show how fresh every WhoisFreaks downloadable file and feed is: for each, the latest available date
                        (last_update) and the earliest one still hosted (available_from).
                        Covers newly registered domains (gTLD, ccTLD, cleaned, DNS), expiring and dropped domains, dropped domains
                        with backlinks, the phishing, malware and spam threat feeds, and the daily, weekly and monthly WHOIS, DNS,
                        subdomain and IP WHOIS database updates. Use it to pick a valid date for newlyRegisteredDomains or
                        droppedDomains, or to check whether today's file is out yet. For the full database snapshots use
                        snapshotStatus.
                        A file that has never been published reads "Not Available".
                        """,
                        schema),
                (context, request) -> result(services.apply(context).databaseFileStatus())
        );
    }

    private McpStatelessServerFeatures.SyncToolSpecification snapshotStatusSpec() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "snapshot": {
                      "type": "string",
                      "enum": %s,
                      "description": "Which full database snapshot to check."
                    }
                  },
                  "required": ["snapshot"]
                }
                """.formatted(jsonArray(WhoisFreaksService.SNAPSHOTS));
        return new McpStatelessServerFeatures.SyncToolSpecification(
                new McpSchema.Tool(
                        "snapshotStatus",
                        """
                        Show the current full database snapshot of one WhoisFreaks database: the date it was created, its file
                        name and the date it will be deleted (three months later).
                        Snapshots: domains/whois (domain WHOIS), domains/dns (DNS), subdomains, ip/whois (IP WHOIS), asn/whois
                        (ASN WHOIS), ip/country and ip/city (IP geolocation) and ip/security (IP reputation). Use it to see whether
                        a newer snapshot is out, or to get the date the dated snapshot downloads need. For the daily files and
                        feeds use databaseFileStatus.
                        A snapshot that is not available yet returns "no data found" (HTTP 404).
                        """,
                        schema),
                (context, request) -> {
                    Map<String, Object> args = request.arguments() != null ? request.arguments() : Map.of();
                    String snapshot = str(args, "snapshot");
                    if (snapshot == null || !WhoisFreaksService.SNAPSHOTS.contains(snapshot)) {
                        return result("Error: 'snapshot' must be one of " + String.join(", ", WhoisFreaksService.SNAPSHOTS) + ".");
                    }
                    return result(services.apply(context).snapshotStatus(snapshot));
                }
        );
    }

    private McpSchema.CallToolResult result(String text) {
        return new McpSchema.CallToolResult(List.of(new McpSchema.TextContent(text)), false);
    }

    private String str(Map<String, Object> args, String key) {
        Object val = args.get(key);
        if (val == null) return null;
        String s = val.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private Integer integer(Map<String, Object> args, String key) {
        return args.get(key) instanceof Number n ? n.intValue() : null;
    }

    private static String jsonArray(List<String> items) {
        return "[" + String.join(", ", items.stream().map(i -> "\"" + i + "\"").toList()) + "]";
    }
}
