# Changelog

## [Unreleased]
### Added
- `CONTRIBUTING.md`, which says what belongs in this repository and how changes reach it
- README: "Run It Yourself" shows how to run your own copy of the server with Docker Compose, built from this repository
- Every commit of a change is checked for secrets (API keys, tokens, passwords, private keys, env and key files) before it is taken and again before it is published here
- `domainDiscovery` takes an optional `includeCombos`: with `keyword`, `true` also returns registered domains whose name starts with the keyword, such as paypal-secure.net for paypal. It is off by default, ignored with `pattern`, and sent again on every page. The price stays 5 credits per page
- `reverseDnsLookup` takes `type=spf`, which finds the domains that publish an SPF policy or a part of it

### Changed
- `domainDiscovery` uses `/v3.1/domain/typos`: each domain has a `variantType`, the kind of look-alike it is: `typo`, `keyboard_slip`, `homoglyph`, `added_word`, `other_extension` or `pattern_match`. The rest of the answer and the price stay the same
- `dnsHistory` and `reverseDnsLookup` use `/v2.4/dns/historical` and `/v2.4/dns/reverse`: every record has its own `firstSeen` and `lastSeen`. Before, records last seen on the same day shared the dates of one of them, so a first seen date could belong to another record. `firstSeen` is null when the first day isn't known, and a `dnsHistory` page after the last one answers 404 instead of 400
- `cnameDepth` of `dnsLookup` and `bulkDnsLookup` goes up to 15, as in the API, instead of 4. Both tools say what following aliases costs: 1 more credit for each further name reached, up to 9 at depth 15
- The Release workflow skips forced pushes, which replace the history rather than add to it, and the push that creates the branch, which lists the whole history
- `.gitignore` keeps env files and key files out of Git
- Code comments say what the code does, without the names of internal systems

### Fixed
- `deploy/docker-compose.yml` no longer sets `version`, which Docker Compose ignores and warned about on every command. Its comments say to start it with `--build`, since without it Compose pulls the Docker Hub image, which can be older than the code
- `dnsHistory` lists SPF among its record types
- `reverseDnsLookup` says that an SOA search looks for the contact mailbox, not the name server, and which IP ranges it takes
- `whoisHistory` says that the history goes back as far as 1985, not 1986. The data has not changed
- `whoisHistory` says that the records come oldest first, not newest first. The order of the data has not changed
- Clients on MCP spec 2025-11-25, such as the Antigravity App and CLI, can connect. Their `initialize` carries `capabilities.elicitation.form`, which SDK 0.12.1 doesn't know, and the hosted server answered -32603 "Unrecognized field". The server builders now get the same lenient JSON mapper as the transports, so fields the SDK doesn't know are ignored on HTTP and stdio. Tests run a 2025-11-25 style `initialize` against both transports
- `sslLookup` states the real price with `chain=true`: 1 credit per 2 certificates returned, rounded up. It said 1 credit plus 1 per 2 certificates. What the API charges has not changed
- `domainReputation` states the real price: it costs 3 credits, not 5. What the API charges has not changed
- `domainDiscovery` no longer gives paypal-secure.net as a typo its default search finds: a keyword search covers close misspellings and look-alike characters, and names that add a word need `includeCombos`
- `reverseWhoisLookup` says that `email` is matched exactly or with `*` as a wildcard, not as a regex. What the API accepts has not changed

## [2.2.1] - 2026-12-16

No change to the server or its tools.

### Added
- `SECURITY.md`, which says how to report a vulnerability (support@whoisfreaks.com, not a public issue)
- Dependabot checks GitHub Actions, Maven and the Docker base image weekly (`.github/dependabot.yml`)
- The HOL Plugin Scanner workflow (`.github/workflows/hol-plugin-scanner.yml`), copied from the awesome-ai-plugins template, scores the repository on every push and pull request

### Changed
- `server.json` names the source repository again (https://github.com/WhoisFreaks/whoisfreaks-mcp-server), so registries that only list servers with a repository, such as GitHub's MCP registry, can pick it up
- The release workflow pins every action to a full commit SHA: the commit its tag points to today, so releases behave as before
- The OAuth sign-in test uses an API key that is plainly fake
- The README shows the Glama score badge again

### Fixed
- The release workflow puts the `pom.xml` version in `server.json` again before publishing to the registry. The `jq` command failed whenever `server.json` lists no packages, and the step skipped the error, so the registry got whatever version `server.json` said
- Running the Release workflow by hand no longer fails when the Docker image for the version isn't built yet: the image is checked only when `server.json` lists a Docker package, and a missing image lists the hosted server only, as an image without the label already did

## [2.2.0] - 2026-12-02

6 tools, for 28 in all.

### Added
- `contactDetails` (Contact Details API, `/v1.0/contact-details`): the emails, phone and fax numbers a website publishes for itself
- `signupFraudCheck` (Signup Fraud Detection API, `POST /v1.0/signup/fraud`): allow, review or block verdict for a signup's email, IP and country
- `newlyRegisteredDomains` (`/v3.1/domains/newly`, `/newly/gtld`, `/newly/cctld`) and `droppedDomains` (`/v3.1/domains/dropped`) on files.whoisfreaks.com, filterable by `tlds`, returning up to 1,000 domains per call with `offset` paging and the list's total
- `databaseFileStatus` (`/v3.4/status`) and `snapshotStatus` (`/v3.3/status/snapshot/{domains/whois|domains/dns|subdomains|ip/whois|asn/whois|ip/country|ip/city|ip/security}`), which need no credits and are annotated `openWorldHint: false`
- `server.json` for the Official MCP Registry (`io.github.WhoisFreaks/whoisfreaks-mcp-server`), listing the hosted server
- The release workflow publishes every release to the registry, and can be run by hand to publish the current version without a release
- The Docker image carries the `io.modelcontextprotocol.server.name` label the registry checks
- Signing in with OAuth, next to API keys, at the same address, for the WhoisFreaks plugin in ChatGPT and Codex, which can only connect with OAuth. On when `OAUTH_ISSUER` is set (with `MCP_RESOURCE`, `BILLING_URL` and `BILLING_SERVER_TOKEN`). A bearer value that is a JWT is an access token from the WhoisFreaks authorization server: it is checked and traded for the account's API key at billing (cached for up to a minute), and an unusable one gets 401 with a challenge pointing to `/.well-known/oauth-protected-resource`. API keys, and requests without credentials, are handled as before: no 401
- `deploy/docker-compose.yml` passes the OAuth variables through, and tests (`mvn test`)
- `ansible/` writes the OAuth settings to a file only root can read when `OAUTH_ISSUER` is set in its `.env`, and removes it when it isn't; the service reads it at start
- `ansible/` serves OpenAI's domain verification token at `/.well-known/openai-apps-challenge` when `OPENAI_APPS_CHALLENGE` is set in its `.env`, for connecting the server in OpenAI's plugin portal

### Changed
- `dnsHistory` uses `/v2.3/dns/historical`: each record has `firstSeen` and `lastSeen`, results can be sorted (`sort`, `sortBy`), and a lookup that runs out of time returns HTTP 408 instead of an empty list
- `reverseDnsLookup` uses `/v2.3/dns/reverse`: `sort` and `sortBy` now take effect, and the total stops counting at 10,000 (`totalRecordsCapped`)
- `dnsLookup` says a domain's SPF policy comes back as an SPF entry (type 99) although it's published as a TXT record, and that records reached through a CNAME, such as a Microsoft 365 DKIM key, come back under the target's name. `domainReputation` says its DKIM check probes only a few selectors and can miss a key that exists
- Corrected the `domainAvailability` description: with suggestions, the list includes the domain asked about, and each name is AVAILABLE or UNAVAILABLE, not true or false
- `apiKeyUsage` is annotated `openWorldHint: false`: it reads only the caller's own WhoisFreaks account. The other tools stay open-world
- Every tool's behavior note says that on the hosted server the account can also be the one connected with OAuth
- `ansible/` deploys from a private repository. `GIT_USERNAME` and `GIT_TOKEN` (a Gitea token with the `read:repository` scope) are required, and every playbook stops before changing anything when one is missing. A deploy points the machine's existing clone at that repository before pulling
- The server's documentation link, in `GET /` and in the OAuth protected-resource metadata, points to https://whoisfreaks.com/integrations/third-party/mcp-server instead of the GitHub repository, and `server.json` no longer names a source repository

### Removed
- `glama.json` and `smithery.yaml`, which only served directories that read the GitHub repository

### Fixed
- `ansible/` can pull from a private repository: the git credentials file ended in a literal backslash and n instead of a newline, so git never matched the host and asked for a username, which fails with prompts off
- The release workflow checks every commit in a push for `new-release`, not only the newest, so a release merged together with other changes still runs

## [2.1.0] - 2026-11-13

Brought in line with the WhoisFreaks OpenAPI spec (version 2026-11-13.3).

### Added
- 8 tools, for 22 in all: `bulkWhoisLookup`, `bulkDnsLookup`, `bulkDomainAvailability`, `bulkIpGeolocation` and `bulkIpSecurity` (up to 100 items per request), `subdomainTyposquatting`, `domainReputation`, and `apiKeyUsage`
- `dnsLookup` takes `ipAddress` for reverse (PTR) lookups, `cnameDepth` and `relativeRecords`, and a comma-separated list of record types
- `reverseDnsLookup` takes `sort` and `sortBy`, and accepts CIDR ranges for A and AAAA
- Results marked partial (HTTP 206) or cached (HTTP 210) by the API say so
- A rate-limit error (HTTP 429) says how many seconds to wait, from the API's `X-RateLimit-Remaining-Time` header

### Changed
- WHOIS, history and reverse WHOIS use `/v2.0/whois/live`, `/v2.0/whois/history` and `/v2.0/whois/reverse`; IP reputation uses `/v2.0/security`; domain availability uses `/v2.0/domain/availability`
- `domainDiscovery` uses the typosquatting search `/v3.0/domain/typos`: it finds registered typo variants of a brand `keyword`, or domains matching a `pattern`, and pages with `pageToken`/`fetchSize` (the old `page` and `labelLength` arguments are gone). To find domains whose name contains a word, use `reverseWhoisLookup` with `keyword`
- Error messages follow the spec and include the API's own reason: credit or plan limits are HTTP 401, an unsupported TLD is HTTP 403, and HTTP 413 means a bulk list is too long
- Corrected tool descriptions: `reverseWhoisLookup` defaults to full records (`mode=default`) and `exact=false`; `reverseDnsLookup` defaults to `exact=false`; suggestion counts are 5 to 100; `sslLookup` describes the fields the API returns. Paged and costly tools state their credit cost
- Bulk lookups and typosquatting searches wait up to 240 seconds for the API; the Ansible nginx template allows 300 seconds (`proxy_read_timeout`)

### Not included
- The API's key rotation endpoint: it would replace the key the MCP client uses and hand the new key to the AI. Rotate keys in the billing dashboard

## [2.0.0] - 2026-11-13

### Added
- Hosted, multi-user HTTP mode (`--http` or `MCP_TRANSPORT=http`): a Streamable HTTP endpoint at the root and at `/mcp`, and a `/health` check, served by the Java server itself
- In HTTP mode every request carries the caller's own WhoisFreaks API key (`Authorization: Bearer`, `X-API-Key` or `?apiKey=`); the server stores none
- `ansible/` folder: sets up one machine (nginx, HTTPS, rate limiting) and deploys to it with automatic rollback

### Changed
- Every request to the WhoisFreaks API carries `app=mcp-server`
- A 401 from the API now includes the API's own reason (invalid key, IP address not whitelisted)
- The Docker image runs HTTP mode by default and no longer includes Node or `mcp-proxy`
- stdio mode is unchanged: it still reads `WHOISFREAKS_API_KEY`

### Removed
- The `/sse` endpoint: connect to `/mcp` instead

## [1.0.3] - 2026-11-11

### Changed
- Rewrote all 14 tool descriptions: each says when to use it versus similar tools, what it returns, and no longer repeats the parameter list from the input schema
- Every tool description ends with a shared note on API key use, credits and error messages
- Tools now carry MCP titles and annotations (read-only, non-destructive, idempotent, calls an external API)

## [1.0.2] - 2026-11-11

### Fixed
- Fixed Docker build: Dockerfile no longer hard-codes the jar version
- docker-compose.yml now uses the `latest` image instead of pinning 1.0.0
- README jar paths updated to the current version
- Server now reports its real version (was 2.0.0); it is read from the jar manifest so it always matches pom.xml
- glama.json version updated to 1.0.2

### Changed
- Server now starts without `WHOISFREAKS_API_KEY`, so MCP clients and registries such as Glama can list its 14 tools; each tool call returns a clear "WHOISFREAKS_API_KEY is not set" error until the key is set (previously the server exited at startup)

## [1.0.1] - 2026-09-23

### Fixed
- Added MIT license for GitHub and Glama registry visibility
- Updated MCP server metadata
- Improved documentation

### Changed
- Enhanced README with troubleshooting section

### Added
- Full support for Docker Compose configurations
