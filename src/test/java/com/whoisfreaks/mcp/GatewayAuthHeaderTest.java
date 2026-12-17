package com.whoisfreaks.mcp;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpRequest;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** X-App-Auth (the API gateway's own key) goes only to api.whoisfreaks.com, and only when it is set. */
class GatewayAuthHeaderTest {

    private static Optional<String> header(String url, String key) {
        return WhoisFreaksService.withGatewayAuth(HttpRequest.newBuilder(URI.create(url)), url, key)
                .build().headers().firstValue(WhoisFreaksService.APP_AUTH_HEADER);
    }

    @Test
    void sentToTheApiGateway() {
        assertEquals(Optional.of("k"), header("https://api.whoisfreaks.com/v2.0/whois/live?domainName=example.com", "k"));
        assertEquals(Optional.of("k"), header("https://api.whoisfreaks.com/v2.0/whois/live", " k "));
    }

    @Test
    void notSentToOtherHosts() {
        assertEquals(Optional.empty(), header("https://files.whoisfreaks.com/v3.4/status", "k"));
        assertEquals(Optional.empty(), header("https://api.whoisfreaks.com.example.net/v2.0/whois/live", "k"));
    }

    @Test
    void notSentWithoutAKey() {
        assertEquals(Optional.empty(), header("https://api.whoisfreaks.com/v2.0/whois/live", null));
        assertEquals(Optional.empty(), header("https://api.whoisfreaks.com/v2.0/whois/live", "  "));
    }
}
