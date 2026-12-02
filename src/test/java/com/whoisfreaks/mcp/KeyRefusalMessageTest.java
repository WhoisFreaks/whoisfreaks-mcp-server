package com.whoisfreaks.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.http.HttpHeaders;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A refused API key (HTTP 401 from api.whoisfreaks.com or files.whoisfreaks.com) is explained in plain words
 * with the next step, never as a bare "Unauthorized (HTTP 401)". Messages are the servers' own texts.
 */
class KeyRefusalMessageTest {

    private static final ObjectMapper json = new ObjectMapper();
    private static final HttpHeaders NO_HEADERS = HttpHeaders.of(Map.of(), (name, value) -> true);

    private static String refused(String error, String message) {
        String body = json.createObjectNode()
                .put("timestamp", "2026-12-02T10:00:00")
                .put("path", "/v2.0/whois/live")
                .put("status", 401)
                .put("error", error)
                .put("message", message)
                .toString();
        return WhoisFreaksService.errorMessage(401, body, NO_HEADERS);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Api Access Exception | Provided API key is invalid. [For Technical Support: support@whoisfreaks.com] | doesn't recognise this API key
            Api Access Exception | Provided API key is inactive. [For Technical Support: support@whoisfreaks.com] | This API key is inactive
            Api Access Exception | Your account is deactivated.[For Technical Support: support@whoisfreaks.com] | account is deactivated. Contact support@whoisfreaks.com
            Api Access Exception | Please buy subscription plan or add API credits to use this API. [For Technical Support: support@whoisfreaks.com] | no active plan or API credits
            Api Access Exception | Your subscription is deactivated.Please buy new plan or add API credits for using Whoisfreaks API's [For Technical Support: support@whoisfreaks.com] | subscription is deactivated
            Api Access Exception | Your subscription is deactivated due to many time payment failure.Please buy new plan or add API credits for using Whoisfreaks API's [For Technical Support: support@whoisfreaks.com] | repeated failed payments
            Api Access Exception | You have exceeded the limit of API subscription plan Credits | plan's credits are used up
            Api Access Exception | You have exceeded the limit of subscription Surcharge Credits | surcharge (overage) credits are used up
            Api Access Exception | You have exceeded the limit of API credits | Your API credits are used up
            Suspicious Activity | You are blocked due to suspicious activity. Please contact at support@whoisfreaks.com | blocked this API key for suspicious activity
            Api Key Limit Exceeded | You have exceeded the limit of Developer API key. Please contact at support@whoisfreaks.com | developer API key has reached its limit
            Api Access Exception | This API is not enabled for your account. Please contact support@whoisfreaks.com to get access. | isn't enabled for your WhoisFreaks account
            Api Access Exception | Provided API Key is inactive or invalid. [For Technical Support: support@whoisfreaks.com] | not a valid key or it's inactive
            Api Access Exception | Please Buy Domainer package. [For Technical Support: support@whoisfreaks.com] | needs a WhoisFreaks Domainer package
            Api Access Exception | Your Domainer package plan is inactive. [For Technical Support: support@whoisfreaks.com] | Domainer package, which this data feed needs, is inactive
            Api Access Exception | Your Domainer subscription is restricted due to many time payment failures. Please clear your payment to continue using Whoisfreaks Domainer Package [For Technical Support: support@whoisfreaks.com] | repeated failed payments
            Api Access Exception | You have exceeded the download limit of 30 [For Technical Support: support@whoisfreaks.com] | download limit (30) is used up
            Api Access Exception | Please upgrade your plans.This Plan does not have the access to required Resource. [For Technical Support: support@whoisfreaks.com] | plan doesn't include this data
            Api Access Exception | Unable to verify your IP address against the whitelisted IPs of this API key. Please try again or contact support. [For Technical Support: support@whoisfreaks.com] | couldn't check this request's address
            """)
    void explainsEachKnownRefusal(String error, String message, String expected) {
        String text = refused(error, message);
        assertTrue(text.contains(expected), text);
        assertFalse(text.contains("HTTP 401"), text);
        assertFalse(text.contains("Unauthorized"), text);
        assertTrue(text.contains(KeyRefusals.BILLING) || text.contains(KeyRefusals.SUPPORT), "names a next step: " + text);
    }

    @Test
    void ipListNamesTheRefusedAddressAndTheFix() {
        String text = refused("Api Access Exception", "Your IP address (203.0.113.7) is not whitelisted for this API key."
                + " Please add it in the whitelisted IPs from your dashboard. [For Technical Support: support@whoisfreaks.com]");
        assertTrue(text.contains("this request's address, 203.0.113.7, isn't on it"), text);
        assertTrue(text.contains("add 203.0.113.7 to the key's IP list or remove the list"), text);
        assertTrue(text.contains("connected to mcp.whoisfreaks.com come from that server's address, not yours"), text);
    }

    @Test
    void ipListWithoutAnAddress() {
        String text = refused("Api Access Exception", "Your IP address is not whitelisted for this API key."
                + " Please add it in the whitelisted IPs from your dashboard. [For Technical Support: support@whoisfreaks.com]");
        assertTrue(text.contains("the address this request came from isn't on it"), text);
        assertTrue(text.contains("add that address to the key's IP list"), text);
    }

    @Test
    void unknownMessageIsPassedOnWithoutTheSupportSuffix() {
        String text = refused("Api Access Exception", "Something new happened. [For Technical Support: support@whoisfreaks.com]");
        assertEquals("WhoisFreaks didn't accept the API key for this request. It said: Something new happened."
                + " Check your key, plan and credits at https://billing.whoisfreaks.com, or contact support@whoisfreaks.com.", text);
    }

    @Test
    void bodyThatIsNotJson() {
        String text = WhoisFreaksService.errorMessage(401, "Invalid api token!", NO_HEADERS);
        assertEquals("WhoisFreaks didn't accept the API key for this request."
                + " Check your key, plan and credits at https://billing.whoisfreaks.com, or contact support@whoisfreaks.com.", text);
    }

    @Test
    void otherStatusesKeepTheirText() {
        String text = WhoisFreaksService.errorMessage(404, "{\"message\":\"No record\"}", NO_HEADERS);
        assertEquals("No data found (HTTP 404): there is no record for this request. The WhoisFreaks API said: No record", text);
    }
}
