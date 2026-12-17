package com.whoisfreaks.mcp.tools;

import com.whoisfreaks.mcp.WhoisFreaksService;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class ContactTools {

    private final Function<McpTransportContext, WhoisFreaksService> services;

    public ContactTools(Function<McpTransportContext, WhoisFreaksService> services) {
        this.services = services;
    }

    public List<McpStatelessServerFeatures.SyncToolSpecification> specs() {
        return List.of(contactDetailsSpec(), signupFraudSpec());
    }

    private McpStatelessServerFeatures.SyncToolSpecification contactDetailsSpec() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "domainName": {
                      "type": "string",
                      "description": "The website to look up. Example: cloudflare.com or shop.example.com. A full URL and internationalized names are accepted; a leading www. is removed."
                    },
                    "type": {
                      "type": "string",
                      "enum": ["email", "phone", "fax"],
                      "description": "Return only this type, best first. Omit for all three types in one list."
                    },
                    "page": {
                      "type": "integer",
                      "minimum": 1,
                      "description": "Page number, up to 100 contacts per page. Default: 1"
                    }
                  },
                  "required": ["domainName"]
                }
                """;
        return new McpStatelessServerFeatures.SyncToolSpecification(
                new McpSchema.Tool(
                        "contactDetails",
                        """
                        Get the emails, phone numbers and fax numbers a website publishes for itself, each with the page it was
                        found on and the dates it was first and last seen in the WhoisFreaks crawl.
                        Use this to find how to reach a company or site owner, for outreach, abuse reports or due diligence. Only
                        the site's own contacts are returned: other companies' emails, contacts from long lists and directories,
                        values shared by many websites and people-search sites are filtered out. For the registrant recorded at
                        the registrar use liveWhoisLookup instead.
                        Phone and fax numbers come in E.164 form (+18554770748). Pass type to get only emails, phones or faxes.
                        Costs 2 credits per lookup; a site with no contacts returns "no data found" and is not charged.
                        """,
                        schema),
                (context, request) -> {
                    Map<String, Object> args = request.arguments() != null ? request.arguments() : Map.of();
                    String domain = str(args, "domainName");
                    if (domain == null) return result("Error: 'domainName' is required.");
                    Integer page = args.get("page") instanceof Number n ? n.intValue() : null;
                    return result(services.apply(context).contactDetails(domain, str(args, "type"), page));
                }
        );
    }

    private McpStatelessServerFeatures.SyncToolSpecification signupFraudSpec() {
        String schema = """
                {
                  "type": "object",
                  "properties": {
                    "email": {
                      "type": "string",
                      "description": "The email address used to sign up. Example: john.doe@example.com"
                    },
                    "ip": {
                      "type": "string",
                      "description": "The IP address the signup came from, IPv4 or IPv6. Omit to skip the IP checks."
                    },
                    "country": {
                      "type": "string",
                      "description": "The country the user gave at signup, as a two-letter ISO 3166-1 code such as US. With ip, a different IP country adds country_mismatch."
                    },
                    "deepSearch": {
                      "type": "boolean",
                      "description": "true: also check that the mailbox exists, accepts all mail or is full (up to 15 seconds instead of 5). Default: false"
                    }
                  },
                  "required": ["email"]
                }
                """;
        return new McpStatelessServerFeatures.SyncToolSpecification(
                new McpSchema.Tool(
                        "signupFraudCheck",
                        """
                        Score a signup for fraud from its email address, and optionally the signup IP and country: returns a
                        verdict of allow, review or block, a 0-100 risk score and every reason behind it.
                        Use this to judge whether a new account is likely fake, disposable or abusive, for example before granting
                        free trial credits. It checks the address (disposable, role, random username, +tags, typos), the email's
                        domain (age, WHOIS privacy, MX, SPF/DMARC, WhoisFreaks domain reputation) and the IP (VPN, proxy, Tor, bad
                        bots, hosting). For a domain on its own use domainReputation; for an IP on its own use ipSecurity.
                        Score 0-39 is allow, 40-69 review, 70-100 block; a hard-block reason such as a disposable domain sets it
                        to 100. Costs 5 credits per check, with or without deepSearch.
                        """,
                        schema),
                (context, request) -> {
                    Map<String, Object> args = request.arguments() != null ? request.arguments() : Map.of();
                    String email = str(args, "email");
                    if (email == null) return result("Error: 'email' is required.");
                    Boolean deep = args.get("deepSearch") instanceof Boolean b ? b : null;
                    return result(services.apply(context).signupFraud(email, str(args, "ip"), str(args, "country"), deep));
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
}
