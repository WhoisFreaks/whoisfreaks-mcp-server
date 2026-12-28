package com.whoisfreaks.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * HTTP client for the WhoisFreaks public REST API (api.whoisfreaks.com) and the data feed and status
 * endpoints on files.whoisfreaks.com, following the OpenAPI spec published at whoisfreaks.com
 * (version 2026-11-18.1).
 *
 * All methods return a formatted String suitable for MCP tool responses.
 * Uses Java 11+ built-in HttpClient — no extra dependencies required.
 */
public class WhoisFreaksService {

    private static final String BASE = "https://api.whoisfreaks.com";
    private static final String FILES = "https://files.whoisfreaks.com";

    public static final int DOMAIN_LIST_MAX = 1000;

    // Sent with every request so the API can tell that it comes from the MCP server: the caller's
    // own IP address never reaches the API through this server, only this machine's does.
    private static final String APP_PARAM = "&app=mcp-server";

    // The hosted server's own key for the API, from GATEWAY_AUTH_KEY, sent as X-App-Auth so the API can
    // tell this server's requests from anyone else's. Sent only to api.whoisfreaks.com, never to another host.
    static final String APP_AUTH_HEADER = "X-App-Auth";
    private static final String GATEWAY_AUTH_KEY = System.getenv("GATEWAY_AUTH_KEY");

    /** Most items a bulk endpoint takes in one request. */
    public static final int BULK_LIMIT = 100;

    // A single lookup can wait up to a minute on slow upstream WHOIS and DNS servers; a bulk request
    // runs up to 100 of them, and a domain typosquatting search can take two minutes.
    private static final Duration SINGLE_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration LONG_TIMEOUT = Duration.ofSeconds(240);

    // Shared across instances: in HTTP mode a lightweight service is created per request (one per user API key).
    private static final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    private static final ObjectMapper mapper = new ObjectMapper();

    private final String apiKey;

    public WhoisFreaksService(String apiKey) {
        this.apiKey = apiKey;
    }

    // =========================================================================
    // WHOIS APIs  (/v2.0/whois/live, /v2.0/whois/history, /v2.0/whois/reverse, /v2.0/bulkwhois/live)
    // =========================================================================

    /** Live WHOIS lookup for a domain. */
    public String liveWhois(String domainName, String format) {
        String url = BASE + "/v2.0/whois/live"
                + "?apiKey=" + enc(apiKey)
                + "&domainName=" + enc(domainName)
                + "&format=" + def(format, "json");
        return get("Live WHOIS: " + domainName, url, format);
    }

    /** Historical WHOIS lookup for a domain. Not paginated: every record comes in one response. */
    public String whoisHistory(String domainName, String format) {
        String url = BASE + "/v2.0/whois/history"
                + "?apiKey=" + enc(apiKey)
                + "&domainName=" + enc(domainName)
                + "&format=" + def(format, "json");
        return get("WHOIS History: " + domainName, url, format);
    }

    /**
     * Reverse WHOIS lookup.
     * Exactly one of keyword/email/owner/company must be provided.
     */
    public String reverseWhois(String keyword, String email, String owner, String company,
                               String mode, Boolean exact, Integer page, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v2.0/whois/reverse"
                + "?apiKey=" + enc(apiKey));

        if (notBlank(keyword)) url.append("&keyword=").append(enc(keyword));
        if (notBlank(email))   url.append("&email=").append(enc(email));
        if (notBlank(owner))   url.append("&owner=").append(enc(owner));
        if (notBlank(company)) url.append("&company=").append(enc(company));
        if (notBlank(mode))    url.append("&mode=").append(enc(mode));
        if (exact != null)     url.append("&exact=").append(exact);
        if (page != null)      url.append("&page=").append(page);
        url.append("&format=").append(def(format, "json"));

        String label = email != null ? email : keyword != null ? keyword : owner != null ? owner : company;
        return get("Reverse WHOIS: " + label, url.toString(), format);
    }

    /** Live WHOIS for up to 100 domains in one request. */
    public String bulkWhois(List<String> domainNames, String format) {
        String url = BASE + "/v2.0/bulkwhois/live"
                + "?apiKey=" + enc(apiKey)
                + "&format=" + def(format, "json");
        return post("Bulk WHOIS: " + count(domainNames, "domain"), url, Map.of("domainNames", domainNames), format);
    }

    // =========================================================================
    // IP WHOIS API  (/v1.0/ip-whois)
    // =========================================================================

    /** WHOIS lookup for an IP address. */
    public String ipWhois(String ip, String format) {
        String url = BASE + "/v1.0/ip-whois"
                + "?apiKey=" + enc(apiKey)
                + "&ip=" + enc(ip)
                + "&format=" + def(format, "json");
        return get("IP WHOIS: " + ip, url, format);
    }

    // =========================================================================
    // ASN WHOIS API  (/v2.0/asn-whois)
    // =========================================================================

    /** WHOIS lookup for an Autonomous System Number. */
    public String asnWhois(String asn, String format) {
        String url = BASE + "/v2.0/asn-whois"
                + "?apiKey=" + enc(apiKey)
                + "&asn=" + enc(asn)
                + "&format=" + def(format, "json");
        return get("ASN WHOIS: " + asn, url, format);
    }

    // =========================================================================
    // DNS APIs  (/v2.0/dns/live, /v2.4/dns/historical, /v2.4/dns/reverse, /v2.0/dns/bulk/live)
    // =========================================================================

    /**
     * Live DNS lookup of a domain, and/or a reverse (PTR) lookup of an IP address.
     * type: all, or a comma-separated list such as a,mx,ns (A, AAAA, MX, NS, CNAME, SOA, TXT, SPF)
     */
    public String dnsLookup(String domainName, String ipAddress, String type, Integer cnameDepth,
                            Boolean relativeRecords, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v2.0/dns/live"
                + "?apiKey=" + enc(apiKey));
        if (notBlank(domainName))   url.append("&domainName=").append(enc(domainName));
        if (notBlank(ipAddress))    url.append("&ipAddress=").append(enc(ipAddress));
        url.append("&type=").append(enc(def(type, "all")));
        if (cnameDepth != null)      url.append("&cnameDepth=").append(cnameDepth);
        if (relativeRecords != null) url.append("&relativeRecords=").append(relativeRecords);
        url.append("&format=").append(def(format, "json"));
        String target = notBlank(domainName) && notBlank(ipAddress) ? domainName + ", " + ipAddress
                : notBlank(domainName) ? domainName : ipAddress;
        return get("DNS Lookup [" + def(type, "all") + "]: " + target, url.toString(), format);
    }

    /**
     * Historical DNS lookup.
     * type: all, or a comma-separated list such as a,mx,ns (A, AAAA, MX, NS, CNAME, SOA, TXT, SPF)
     */
    public String dnsHistory(String domainName, String type, Integer page, String sort, String sortBy, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v2.4/dns/historical"
                + "?apiKey=" + enc(apiKey)
                + "&domainName=" + enc(domainName)
                + "&type=" + enc(def(type, "all")));
        if (page != null)     url.append("&page=").append(page);
        if (notBlank(sort))   url.append("&sort=").append(enc(sort));
        if (notBlank(sortBy)) url.append("&sortBy=").append(enc(sortBy));
        url.append("&format=").append(def(format, "json"));
        return get("DNS History [" + def(type, "all") + "]: " + domainName, url.toString(), format);
    }

    /**
     * Reverse DNS lookup — search by IP address or CIDR range, MX host, NS server or other record value.
     * type: a | aaaa | mx | ns | cname | txt | spf | soa (one type)
     * sort: asc | desc, by sortBy: firstSeen | lastSeen
     */
    public String reverseDns(String value, String type, Boolean exact, Integer page,
                             String sort, String sortBy, String format) {
        String recordType = def(type, "a").toLowerCase(Locale.ROOT);
        StringBuilder url = new StringBuilder(BASE + "/v2.4/dns/reverse"
                + "?apiKey=" + enc(apiKey)
                + "&value=" + enc(value)
                + "&type=" + enc(recordType));
        if (exact != null)    url.append("&exact=").append(exact);
        if (page != null)     url.append("&page=").append(page);
        if (notBlank(sort))   url.append("&sort=").append(enc(sort));
        if (notBlank(sortBy)) url.append("&sortBy=").append(enc(sortBy));
        url.append("&format=").append(def(format, "json"));
        return get("Reverse DNS [" + recordType.toUpperCase(Locale.ROOT) + "]: " + value, url.toString(), format);
    }

    /**
     * Live DNS for up to 100 domains and 100 IP addresses (PTR) in one request.
     * type: all, or a comma-separated list such as a,mx,ns (A, AAAA, TXT, NS, MX, SOA, SPF)
     */
    public String bulkDns(List<String> domainNames, List<String> ipAddresses, String type,
                          Integer cnameDepth, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v2.0/dns/bulk/live"
                + "?apiKey=" + enc(apiKey)
                + "&type=" + enc(def(type, "all")));
        if (cnameDepth != null) url.append("&cname_depth=").append(cnameDepth);
        url.append("&format=").append(def(format, "json"));

        Map<String, Object> body = new LinkedHashMap<>();
        if (!domainNames.isEmpty()) body.put("domainNames", domainNames);
        if (!ipAddresses.isEmpty()) body.put("ipAddresses", ipAddresses);
        String label = String.join(", ", List.of(count(domainNames, "domain"), count(ipAddresses, "IP")).stream()
                .filter(s -> !s.startsWith("0 ")).toList());
        return post("Bulk DNS [" + def(type, "all") + "]: " + label, url.toString(), body, format);
    }

    // =========================================================================
    // IP Geolocation API  (/v1.0/geolocation)
    // =========================================================================

    /** IP Geolocation lookup. */
    public String ipGeolocation(String ip) {
        String url = BASE + "/v1.0/geolocation"
                + "?apiKey=" + enc(apiKey)
                + "&ip=" + enc(ip);
        return get("IP Geolocation: " + ip, url, null);
    }

    /** IP Geolocation for up to 100 IP addresses in one request. */
    public String bulkIpGeolocation(List<String> ips) {
        String url = BASE + "/v1.0/geolocation"
                + "?apiKey=" + enc(apiKey);
        return post("Bulk IP Geolocation: " + count(ips, "IP"), url, Map.of("ips", ips), null);
    }

    // =========================================================================
    // IP Reputation API  (/v2.0/security)
    // =========================================================================

    /** IP reputation (security / threat intelligence) lookup. */
    public String ipSecurity(String ip) {
        String url = BASE + "/v2.0/security"
                + "?apiKey=" + enc(apiKey)
                + "&ip=" + enc(ip);
        return get("IP Security: " + ip, url, null);
    }

    /** IP reputation for up to 100 IP addresses in one request. */
    public String bulkIpSecurity(List<String> ips) {
        String url = BASE + "/v2.0/security"
                + "?apiKey=" + enc(apiKey);
        return post("Bulk IP Security: " + count(ips, "IP"), url, Map.of("ips", ips), null);
    }

    // =========================================================================
    // Domain Reputation API  (/v1/domain/security)
    // =========================================================================

    /** Risk verdict, trust score, DGA analysis and threat intelligence for a domain. */
    public String domainReputation(String domainName) {
        String url = BASE + "/v1/domain/security"
                + "?apiKey=" + enc(apiKey)
                + "&domainName=" + enc(domainName);
        return get("Domain Reputation: " + domainName, url, null);
    }

    // =========================================================================
    // SSL Certificate API  (/v1.0/ssl/live)
    // =========================================================================

    /** SSL certificate lookup for a domain. */
    public String sslLookup(String domainName, Boolean chain, Boolean sslRaw, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v1.0/ssl/live"
                + "?apiKey=" + enc(apiKey)
                + "&domainName=" + enc(domainName));
        if (chain != null)  url.append("&chain=").append(chain);
        if (sslRaw != null) url.append("&sslRaw=").append(sslRaw);
        url.append("&format=").append(def(format, "json"));
        return get("SSL Lookup: " + domainName, url.toString(), format);
    }

    // =========================================================================
    // Domain Availability API  (/v2.0/domain/availability)
    // =========================================================================

    /** Check if a domain is available, with optional suggestions. */
    public String domainAvailability(String domain, Boolean suggestions, Integer count, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v2.0/domain/availability"
                + "?apiKey=" + enc(apiKey)
                + "&domain=" + enc(domain));
        if (suggestions != null) url.append("&sug=").append(suggestions);
        if (count != null)       url.append("&count=").append(count);
        url.append("&format=").append(def(format, "json"));
        return get("Domain Availability: " + domain, url.toString(), format);
    }

    /**
     * Bulk availability: either up to 100 full domain names, or one domain label checked against
     * up to 100 TLDs (pass domain and tlds, and leave domainNames empty).
     */
    public String bulkDomainAvailability(List<String> domainNames, String domain, List<String> tlds, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v2.0/domain/availability"
                + "?apiKey=" + enc(apiKey));
        String title;
        Map<String, Object> body;
        if (domainNames.isEmpty()) {
            url.append("&domain=").append(enc(domain));
            body = Map.of("tld", tlds);
            title = "Bulk Domain Availability: " + domain + " across " + count(tlds, "TLD");
        } else {
            body = Map.of("domainNames", domainNames);
            title = "Bulk Domain Availability: " + count(domainNames, "domain");
        }
        url.append("&format=").append(def(format, "json"));
        return post(title, url.toString(), body, format);
    }

    // =========================================================================
    // Subdomains API  (/v1.0/subdomains)
    // =========================================================================

    /** Find subdomains for a domain. */
    public String subdomainLookup(String domain, String status, String after, String before,
                                  Integer page, String format) {
        StringBuilder url = new StringBuilder(BASE + "/v1.0/subdomains"
                + "?apiKey=" + enc(apiKey)
                + "&domain=" + enc(domain));
        if (notBlank(status)) url.append("&status=").append(enc(status));
        if (notBlank(after))  url.append("&after=").append(enc(after));
        if (notBlank(before)) url.append("&before=").append(enc(before));
        if (page != null)     url.append("&page=").append(page);
        url.append("&format=").append(def(format, "json"));
        return get("Subdomains: " + domain, url.toString(), format);
    }

    // =========================================================================
    // Typosquatting APIs  (/v3.0/domain/typos, /v3.0/subdomains/typos)
    // =========================================================================

    /**
     * Registered domains that look like typo variants of a brand keyword, or match a wildcard pattern
     * ('*' only). Exactly one of keyword or pattern; pageToken continues from the previous page.
     * includeCombos adds domains whose name starts with the keyword; it is sent only with keyword.
     */
    public String domainTyposquats(String keyword, String pattern, String pageToken, Integer fetchSize,
                                   Boolean includeCombos) {
        return typos("Domain Typosquatting: ", keyword, pattern,
                domainTyposUrl(keyword, pattern, pageToken, fetchSize, includeCombos));
    }

    String domainTyposUrl(String keyword, String pattern, String pageToken, Integer fetchSize, Boolean includeCombos) {
        String url = typosUrl("/v3.0/domain/typos", keyword, pattern, pageToken, fetchSize);
        return Boolean.TRUE.equals(includeCombos) && notBlank(keyword) ? url + "&includeCombos=true" : url;
    }

    /**
     * Subdomains on any domain whose labels contain a typo variant of a brand keyword, or match a
     * wildcard pattern ('*' and '?'). Exactly one of keyword or pattern; pageToken continues.
     */
    public String subdomainTyposquats(String keyword, String pattern, String pageToken, Integer fetchSize) {
        return typos("Subdomain Typosquatting: ", keyword, pattern,
                subdomainTyposUrl(keyword, pattern, pageToken, fetchSize));
    }

    String subdomainTyposUrl(String keyword, String pattern, String pageToken, Integer fetchSize) {
        return typosUrl("/v3.0/subdomains/typos", keyword, pattern, pageToken, fetchSize);
    }

    private String typos(String title, String keyword, String pattern, String url) {
        return get(title + (notBlank(keyword) ? keyword : pattern), url, null, LONG_TIMEOUT);
    }

    private String typosUrl(String path, String keyword, String pattern, String pageToken, Integer fetchSize) {
        StringBuilder url = new StringBuilder(BASE + path
                + "?apiKey=" + enc(apiKey));
        if (notBlank(keyword))   url.append("&keyword=").append(enc(keyword));
        if (notBlank(pattern))   url.append("&pattern=").append(enc(pattern));
        if (notBlank(pageToken)) url.append("&pageToken=").append(enc(pageToken));
        if (fetchSize != null)   url.append("&fetch_size=").append(fetchSize);
        return url.toString();
    }

    public String contactDetails(String domainName, String type, Integer page) {
        StringBuilder url = new StringBuilder(BASE + "/v1.0/contact-details"
                + "?apiKey=" + enc(apiKey)
                + "&domainName=" + enc(domainName));
        if (notBlank(type)) url.append("&type=").append(enc(type.toLowerCase(Locale.ROOT)));
        if (page != null)   url.append("&page=").append(page);
        return get("Contact Details: " + domainName, url.toString(), null);
    }

    public String signupFraud(String email, String ip, String country, Boolean deepSearch) {
        String url = BASE + "/v1.0/signup/fraud"
                + "?apiKey=" + enc(apiKey);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        if (notBlank(ip))      body.put("ip", ip);
        if (notBlank(country)) body.put("country", country);
        if (deepSearch != null) body.put("deep_search", deepSearch);
        return post("Signup Fraud Check: " + email, url, body, null);
    }

    public String newlyRegisteredDomains(String scope, String date, String tlds, Integer offset, Integer limit) {
        String path = switch (def(scope, "all").toLowerCase(Locale.ROOT)) {
            case "gtld" -> "/v3.1/domains/newly/gtld";
            case "cctld" -> "/v3.1/domains/newly/cctld";
            default -> "/v3.1/domains/newly";
        };
        String title = "Newly Registered Domains" + (path.endsWith("newly") ? "" : " [" + scope.toLowerCase(Locale.ROOT) + "]")
                + label(date, tlds);
        return domainList(title, path, date, tlds, offset, limit);
    }

    public String droppedDomains(String date, String tlds, Integer offset, Integer limit) {
        return domainList("Dropped Domains" + label(date, tlds), "/v3.1/domains/dropped", date, tlds, offset, limit);
    }

    private String domainList(String title, String path, String date, String tlds, Integer offset, Integer limit) {
        StringBuilder url = new StringBuilder(FILES + path
                + "?apiKey=" + enc(apiKey));
        if (notBlank(date)) url.append("&date=").append(enc(date));
        if (notBlank(tlds)) url.append("&tlds=").append(enc(tlds.replace(" ", "")));
        return send(title, request(url.toString(), null, LONG_TIMEOUT),
                body -> page(body, offset == null ? 0 : Math.max(0, offset),
                        limit == null ? 100 : Math.max(1, Math.min(DOMAIN_LIST_MAX, limit))));
    }

    private static String page(String body, int offset, int limit) throws Exception {
        JsonNode list = mapper.readTree(body);
        if (!list.isArray()) return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(list);
        int total = list.size();
        List<String> domains = new java.util.ArrayList<>();
        for (int i = offset; i < total && domains.size() < limit; i++) domains.add(list.get(i).asText());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalDomains", total);
        out.put("offset", offset);
        out.put("returned", domains.size());
        if (offset + domains.size() < total) out.put("nextOffset", offset + domains.size());
        out.put("domains", domains);
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(out);
    }

    private static String label(String date, String tlds) {
        String when = notBlank(date) ? date : "latest";
        return ": " + when + (notBlank(tlds) ? ", " + tlds.replace(" ", "") : "");
    }

    public static final List<String> SNAPSHOTS = List.of(
            "domains/whois", "domains/dns", "subdomains", "ip/whois", "asn/whois", "ip/country", "ip/city", "ip/security");

    public String databaseFileStatus() {
        return get("Database File Status", FILES + "/v3.4/status", null);
    }

    public String snapshotStatus(String snapshot) {
        return get("Snapshot Status: " + snapshot, FILES + "/v3.3/status/snapshot/" + snapshot, null);
    }

    // =========================================================================
    // Account API  (/v1.0/whoisapi/usage)
    // =========================================================================

    /** Credits and subscription requests used by this API key. */
    public String apiKeyUsage() {
        String url = BASE + "/v1.0/whoisapi/usage"
                + "?apiKey=" + enc(apiKey);
        return get("API Key Usage", url, null);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private String get(String title, String url, String format) {
        return get(title, url, format, SINGLE_TIMEOUT);
    }

    private String get(String title, String url, String format, Duration timeout) {
        return send(title, request(url, format, timeout));
    }

    private static HttpRequest request(String url, String format, Duration timeout) {
        return withGatewayAuth(HttpRequest.newBuilder(), url, GATEWAY_AUTH_KEY)
                .uri(URI.create(withApp(url)))
                .timeout(timeout)
                .header("Accept", accept(format))
                .GET()
                .build();
    }

    /** Adds X-App-Auth with the gateway's key to a request for the API gateway, when the key is set. */
    static HttpRequest.Builder withGatewayAuth(HttpRequest.Builder builder, String url, String key) {
        if (key != null && !key.isBlank() && url.startsWith(BASE + "/")) {
            builder.header(APP_AUTH_HEADER, key.trim());
        }
        return builder;
    }

    private static String withApp(String url) {
        return url.contains("?") ? url + APP_PARAM : url + "?" + APP_PARAM.substring(1);
    }

    private String post(String title, String url, Map<String, Object> body, String format) {
        try {
            return send(title, withGatewayAuth(HttpRequest.newBuilder(), url, GATEWAY_AUTH_KEY)
                    .uri(URI.create(withApp(url)))
                    .timeout(LONG_TIMEOUT)
                    .header("Accept", accept(format))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build());
        } catch (Exception e) {
            return title + "\n\nError: " + e.getMessage();
        }
    }

    @FunctionalInterface
    private interface BodyFormatter {
        String format(String body) throws Exception;
    }

    private String send(String title, HttpRequest request) {
        return send(title, request, null);
    }

    private String send(String title, HttpRequest request, BodyFormatter formatter) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (formatter != null && response.statusCode() < 300) {
                try {
                    return title + "\n\n" + formatter.format(response.body());
                } catch (Exception e) {
                    return title + "\n\n" + shorten(response.body());
                }
            }
            return formatResponse(title, response.statusCode(), response.body(), response.headers());
        } catch (java.net.http.HttpTimeoutException e) {
            return title + "\n\nError: the WhoisFreaks API did not answer within "
                    + request.timeout().map(Duration::toSeconds).orElse(0L) + " seconds. Try again later.";
        } catch (Exception e) {
            return title + "\n\nError: " + e.getMessage();
        }
    }

    private String formatResponse(String title, int status, String body, HttpHeaders headers) {
        if (status >= 400) {
            return title + "\n\n" + errorMessage(status, body, headers);
        }

        // 206 and 210 carry a record, but not a complete live one.
        String note = "";
        if (status == 206) {
            note = "Partial record (HTTP 206): the registry answered but the registrar did not, so registrar-level"
                    + " details such as contacts may be missing. Retry later for the full record.\n\n";
        } else if (status == 210) {
            note = "Cached record (HTTP 210): the live registry and registrar lookups both failed, so this is the latest"
                    + " record stored in the WhoisFreaks database, not live data.\n\n";
        }

        // 200 / 206 / 210 — pretty-print JSON
        try {
            JsonNode node = mapper.readTree(body);
            return title + "\n\n" + note + mapper.writerWithDefaultPrettyPrinter().writeValueAsString(node);
        } catch (Exception e) {
            return title + "\n\n" + note + body;
        }
    }

    /** What an error status means (from the OpenAPI spec), followed by the API's own reason. */
    static String errorMessage(int status, String body, HttpHeaders headers) {
        String reason = apiMessage(body);
        String said = reason.isEmpty() ? "" : " The WhoisFreaks API said: " + reason;
        return switch (status) {
            case 400 -> "Invalid request (HTTP 400): a parameter or the request body is missing or invalid." + said;
            // The key was refused: say why in plain words, not as a bare status code (see KeyRefusals).
            case 401 -> KeyRefusals.explain(reason, apiField(body, "error"));
            case 403 -> "Not supported (HTTP 403): WhoisFreaks does not support this domain extension (TLD), or it is inactive." + said;
            case 404 -> "No data found (HTTP 404): there is no record for this request." + said;
            case 405 -> "Method not allowed (HTTP 405)." + said;
            case 408 -> "Timeout (HTTP 408): the upstream WHOIS or DNS lookup timed out. Try again later." + said;
            case 413 -> "Too large (HTTP 413): a bulk list has more than " + BULK_LIMIT + " items or the request is too big." + said;
            case 423 -> "Non-routable IP (HTTP 423): the address is in a private or reserved (bogon) range and has no public data." + said;
            case 429 -> "Rate limit reached (HTTP 429): too many requests per minute for this API key." + retryAfter(headers) + said;
            case 499 -> "Request closed early (HTTP 499): the connection was closed before the response was complete. Try again." + said;
            default -> status >= 500
                    ? "WhoisFreaks API error (HTTP " + status + "). The service is temporarily unavailable; try again later." + said
                    : "Error (HTTP " + status + ")." + (said.isEmpty() ? " " + shorten(body) : said);
        };
    }

    /** "Try again in N seconds." from the rate-limit header, which counts nanoseconds; "" when absent. */
    private static String retryAfter(HttpHeaders headers) {
        try {
            long nanos = Long.parseLong(headers.firstValue("X-RateLimit-Remaining-Time").orElse("").trim());
            long seconds = Math.max(1, (nanos + 999_999_999L) / 1_000_000_000L);
            return " Try again in " + seconds + (seconds == 1 ? " second." : " seconds.");
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** The "message" field of an API error body, or "" when there is none. */
    private static String apiMessage(String body) {
        return apiField(body, "message");
    }

    /** A text field of an API error body, or "" when there is none. */
    private static String apiField(String body, String field) {
        try {
            return mapper.readTree(body).path(field).asText("").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String shorten(String body) {
        String text = body == null ? "" : body.strip();
        return text.length() <= 300 ? text : text.substring(0, 300) + "...";
    }

    private static String accept(String format) {
        return "xml".equalsIgnoreCase(format) ? "application/xml" : "application/json";
    }

    private static String count(List<String> items, String noun) {
        return items.size() + " " + noun + (items.size() == 1 ? "" : "s");
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String def(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value : fallback;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
