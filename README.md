# WhoisFreaks MCP Server

A **Model Context Protocol (MCP)** server that exposes the full **WhoisFreaks API** suite as AI-callable tools. Works with Claude, Claude Code, Cursor, Windsurf, VS Code, Continue, Zed, and any other MCP-compatible AI client.

It is hosted at **`https://mcp.whoisfreaks.com`**: there is nothing to install. Add the URL and your WhoisFreaks API key ([get one free](https://billing.whoisfreaks.com/signup)) to your client and you are connected.

Every user brings their **own WhoisFreaks API key**. The server stores no key and uses the one sent with each request, so API usage is billed to that key.


## Glama

[![WhoisFreaks/whoisfreaks-mcp-server MCP server](https://glama.ai/mcp/servers/WhoisFreaks/whoisfreaks-mcp-server/badges/score.svg)](https://glama.ai/mcp/servers/WhoisFreaks/whoisfreaks-mcp-server)

---

## Table of Contents

1. [Tools Reference (28 tools)](#tools-reference)
2. [Connect](#connect)
3. [Run It Yourself](#run-it-yourself)
4. [Signing In with OAuth](#signing-in-with-oauth)
5. [Platform Integration](#platform-integration)
6. [Example Prompts](#example-prompts)
7. [Troubleshooting](#troubleshooting)

---

## Tools Reference

### WHOIS Tools
| Tool | Description |
|------|-------------|
| `liveWhoisLookup` | Real-time WHOIS data for any domain — registrar, registrant, dates, nameservers |
| `bulkWhoisLookup` | Real-time WHOIS data for up to 100 domains in one request |
| `whoisHistory` | Complete ownership history timeline for a domain |
| `reverseWhoisLookup` | Find all domains registered by an email address, owner name or company, or whose name contains a keyword |

### IP & ASN WHOIS Tools
| Tool | Description |
|------|-------------|
| `ipWhoisLookup` | WHOIS registration data for any IPv4 or IPv6 address |
| `asnWhoisLookup` | WHOIS data for an Autonomous System Number (e.g. AS15169) |

### DNS Tools
| Tool | Description |
|------|-------------|
| `dnsLookup` | Live DNS records — A, AAAA, MX, NS, CNAME, SOA, TXT, SPF, or all — and PTR records for an IP |
| `bulkDnsLookup` | Live DNS records for up to 100 domains and 100 IPs in one request |
| `dnsHistory` | Historical DNS records, each with first and last seen dates, sortable |
| `reverseDnsLookup` | Find all domains pointing to a given IP or range, mail server or nameserver (count capped at 10,000) |

### IP Intelligence Tools
| Tool | Description |
|------|-------------|
| `ipGeolocation` | Country, city, region, ISP, and coordinates for any IP address |
| `bulkIpGeolocation` | Geolocation for up to 100 IP addresses in one request |
| `ipSecurity` | IP reputation: VPN, proxy, Tor exit node, relay, bot, spam and known-attacker signals |
| `bulkIpSecurity` | IP reputation for up to 100 IP addresses in one request |

### Domain Tools
| Tool | Description |
|------|-------------|
| `domainAvailability` | Check if a domain is available to register, with optional suggestions |
| `bulkDomainAvailability` | Check up to 100 domains, or one name across up to 100 extensions (TLDs) |
| `subdomainLookup` | Enumerate all known subdomains for a domain, with status and date filters |
| `domainDiscovery` | Find registered domains that are typo variants of a brand (typosquatting), by keyword or wildcard pattern. `includeCombos` adds names that start with the keyword, such as paypal-secure.net. `variantType` says what kind of look-alike each domain is |
| `subdomainTyposquatting` | Find subdomains on any domain that contain a typo variant of a brand, such as login.paypa1.example.com |
| `domainReputation` | Risk verdict, trust score, DGA analysis, threat-feed matches and email security for a domain |

### SSL Tools
| Tool | Description |
|------|-------------|
| `sslLookup` | SSL/TLS certificate details — issuer, expiry, SANs, chain, and raw output |


### Contact & Fraud Tools
| Tool | Description |
|------|-------------|
| `contactDetails` | Emails, phone and fax numbers a website publishes for itself, with the page each was found on |
| `signupFraudCheck` | Allow, review or block verdict for a signup's email, IP and country, with a risk score and reasons |

### Domain List & Database Status Tools
| Tool | Description |
|------|-------------|
| `newlyRegisteredDomains` | Domains registered on a day (gTLDs, ccTLDs or both), filterable by extension (needs a data subscription) |
| `droppedDomains` | Domains that dropped on a day, filterable by extension (needs a data subscription) |
| `databaseFileStatus` | Latest and earliest available date of every downloadable file and feed (costs nothing) |
| `snapshotStatus` | Date and file name of the current full database snapshot (costs nothing) |

### Account Tools
| Tool | Description |
|------|-------------|
| `apiKeyUsage` | Credits and subscription requests used by your API key (costs nothing) |

The API's key rotation endpoint has no tool on purpose: it would replace the key the MCP client uses and hand the new one to the AI. Rotate keys in the [billing dashboard](https://billing.whoisfreaks.com/).

The tools call the endpoints of the WhoisFreaks OpenAPI spec and cost the same credits as calling the [API](https://whoisfreaks.com/documentation) directly; the [credit usage page](https://whoisfreaks.com/documentation/credit-usage) lists them. Bulk tools cost credits for each item. `newlyRegisteredDomains` and `droppedDomains` count against the account's data subscription instead, and return up to 1,000 domains per call with paging.

---

## Connect

Point any MCP client that supports remote servers at:

```
https://mcp.whoisfreaks.com
```

(`https://mcp.whoisfreaks.com/mcp` is the same endpoint, for clients or configs that expect that path)

and send your WhoisFreaks API key ([get one free](https://billing.whoisfreaks.com/signup)) in **one** of these ways:

| Method | Example | Use with |
|--------|---------|----------|
| `Authorization` header | `Authorization: Bearer YOUR_API_KEY` | Claude Code, Cursor, VS Code, Windsurf, Continue |
| `X-API-Key` header | `X-API-Key: YOUR_API_KEY` | Any client that supports custom headers |
| Query parameter | `https://mcp.whoisfreaks.com/?apiKey=YOUR_API_KEY` | Clients without custom headers (claude.ai / Claude Desktop custom connectors) |

> Prefer a header when your client supports one — URLs with keys can end up in logs and history.

**Claude Code**

```bash
claude mcp add --transport http whoisfreaks https://mcp.whoisfreaks.com \
  --header "Authorization: Bearer YOUR_API_KEY"
```

**claude.ai / Claude Desktop** — Settings → Connectors → **Add custom connector**, URL:

```
https://mcp.whoisfreaks.com/?apiKey=YOUR_API_KEY
```

**Cursor** (`~/.cursor/mcp.json`), **Windsurf**, and other JSON-configured clients:

```json
{
  "mcpServers": {
    "whoisfreaks": {
      "url": "https://mcp.whoisfreaks.com",
      "headers": { "Authorization": "Bearer YOUR_API_KEY" }
    }
  }
}
```

**VS Code** (`.vscode/mcp.json`):

```json
{
  "servers": {
    "whoisfreaks": {
      "type": "http",
      "url": "https://mcp.whoisfreaks.com",
      "headers": { "Authorization": "Bearer YOUR_API_KEY" }
    }
  }
}
```

Without a key the server still connects and lists its tools, but every tool call returns an error explaining how to add one. API usage is billed to the key you send.

---

## Run It Yourself

The hosted server is the easiest way to connect. To run your own copy with Docker:

```bash
git clone https://github.com/WhoisFreaks/whoisfreaks-mcp-server.git
cd whoisfreaks-mcp-server
docker compose -f deploy/docker-compose.yml up -d --build
```

The first build takes a few minutes. Then use any of the client setups above with `http://localhost:3100/mcp` as the URL, and send your API key the same way. Nothing needs to be set on the server, because each client sends its own key.

claude.ai and Claude Desktop custom connectors can't reach a server on your own computer, so use the hosted server with them.

The server starts again with Docker until you stop it with `docker compose -f deploy/docker-compose.yml down`. To update, run `git pull` and the `up -d --build` command again.

---

## Signing In with OAuth

ChatGPT and Codex connect to MCP servers only with OAuth, so the WhoisFreaks plugin for them signs users in to their WhoisFreaks account instead of asking for an API key. The hosted server takes OAuth access tokens and API keys at the same address; nothing changes for clients that send a key.

---

## Platform Integration

| Client | Where to add it | Key |
|--------|-----------------|-----|
| claude.ai / Claude Desktop | Settings → Connectors → **Add custom connector** | `?apiKey=` in the URL |
| Claude Code | `claude mcp add --transport http …` (above) | `Authorization` header |
| Cursor | `~/.cursor/mcp.json` (above), then use **Agent** mode | `Authorization` header |
| VS Code + GitHub Copilot | `.vscode/mcp.json` (above), then Copilot Chat in **Agent** mode | `Authorization` header |
| Windsurf | Cascade MCP settings (`~/.codeium/windsurf/mcp_config.json`) | `Authorization` header |
| Continue | `~/.continue/config.json`, `"transport": "streamable-http"` | `Authorization` header or `?apiKey=` |
| Zed | MCP server settings in `settings.json` | `Authorization` header |

All of them use the same URL, `https://mcp.whoisfreaks.com`. After adding it, restart the client and ask something like `Who owns google.com?`; the assistant will call `liveWhoisLookup`.

Full setup steps for each client: [whoisfreaks.com/integrations/third-party/mcp-server](https://whoisfreaks.com/integrations/third-party/mcp-server).

---

## Example Prompts

Once configured in any client above, try these prompts:

```
# WHOIS
Who owns the domain apple.com? Give me full WHOIS details.
Show me the complete ownership history for whoisfreaks.com.
Find all domains registered by admin@google.com.

# IP & ASN WHOIS
What organization owns the IP address 8.8.8.8?
Look up ASN information for AS15169.

# DNS
What are the MX and NS records for github.com?
Has facebook.com changed its IP addresses in the last 2 years? (DNS history)
Which domains are pointing to the IP 104.21.0.0? (reverse DNS)

# IP Intelligence
Where is 1.1.1.1 located? What ISP runs it?
Is 185.220.101.45 a Tor exit node or a VPN?

# Domain Tools
Is mycompany.io available to register? Suggest 5 alternatives.
Which of mycompany .com, .io, .ai and .dev are still available? (bulk availability)
List all known subdomains of tesla.com.
Find typosquats of 'paypal' registered recently. (domain typosquatting)
Are there phishing subdomains that imitate 'paypal' on other domains? (subdomain typosquatting)
Is suspicious-login-portal.com safe? Give me a verdict. (domain reputation)

# Bulk
Get the WHOIS records of these 20 domains and list their registrars and expiry dates.
Which of these IPs from my logs are VPNs, proxies or Tor exit nodes?

# Contacts & Fraud
What emails and phone numbers does cloudflare.com publish?
Is a signup from jane.doe+test@quickmail-hub.xyz on IP 185.220.101.4 likely fake?

# Domain Lists & Database Status
Which .io domains were registered yesterday?
Did any .com domains containing "paypal" drop today?
When was the latest IP to city database snapshot published?

# Account
How many credits do I have left on my WhoisFreaks key?

# SSL
Check the SSL certificate for github.com — who issued it and when does it expire?
```

---

## Troubleshooting

### API Errors

| Problem | Cause | Fix |
|---------|-------|-----|
| `No WhoisFreaks API key was sent` | Client sent no key | Add `Authorization: Bearer your-key`, an `X-API-Key` header, or `?apiKey=your-key` to the URL, then reconnect |
| `WhoisFreaks didn't accept…`, `Your plan's credits are used up…` and similar | The API refused the key: invalid or inactive, no plan or credits left, the key's IP list, or the account or subscription deactivated | The message says which, and what to do: usually check the key, plan and credits at https://billing.whoisfreaks.com, or ask the assistant to run `apiKeyUsage`. For the data feed tools (`newlyRegisteredDomains`, `droppedDomains`), a key with an IP list also needs the address of the machine running this server on that list (for the hosted server, mcp.whoisfreaks.com's), or no list |
| `Not supported (HTTP 403)` | WhoisFreaks does not support the domain's extension (TLD), or it is inactive | Try another domain |
| `No data found (HTTP 404)` | Domain/IP/ASN not in database | Double-check the input value is correct |
| `Rate limit reached (HTTP 429)` | Too many requests per minute | Wait for the number of seconds in the message, or upgrade your plan |
| `Too large (HTTP 413)` | A bulk list has more than 100 items | Split the list; the bulk tools also refuse more than 100 items before calling the API |
| `Timeout (HTTP 408)` | Upstream WHOIS server is slow | Retry — some TLDs have slow WHOIS servers |
| `did not answer within ... seconds` | The API took too long (60 s for single lookups, 240 s for bulk lookups and typosquatting searches) | Try again later |

### Client Errors

| Problem | Cause | Fix |
|---------|-------|-----|
| Tools not visible in client | Config not saved or client not restarted | Save config → fully quit and reopen the client |
| Cursor shows tools but doesn't call them | Agent mode not enabled | Switch Cursor to **Agent** mode, not Chat mode |
| Claude Desktop skips whoisfreaks entry | `url` put in `claude_desktop_config.json` | That file is for local servers. Add the URL as a custom connector in Settings → Connectors instead |
| Client can't connect to `/sse` | Pre-2.0 SSE endpoint was removed | Use `https://mcp.whoisfreaks.com` (or `/mcp`) |
| Windsurf tools not called | Wrong Cascade mode | Switch Cascade to **Write** mode from the Cascade header |

---

## Links

- **MCP server setup guide:** https://whoisfreaks.com/integrations/third-party/mcp-server
- **WhoisFreaks API Documentation:** https://whoisfreaks.com/documentation
- **API Key & Billing:** https://billing.whoisfreaks.com
- **MCP Protocol Specification:** https://modelcontextprotocol.io
- **Issues & Support:** support@whoisfreaks.com
