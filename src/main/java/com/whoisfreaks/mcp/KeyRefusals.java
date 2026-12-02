package com.whoisfreaks.mcp;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explains in plain words why WhoisFreaks refused the API key behind a lookup, and what to do next.
 *
 * The API gateway (api.whoisfreaks.com, wf-gateway's ExceptionResponseDetails) and the data feed server
 * (files.whoisfreaks.com, wf-files-download-api) answer a refused key with HTTP 401 and a JSON body whose
 * "message" says why. Each known message gets a short explanation with the next step; an unknown one is
 * passed on as the API wrote it. Explanations say only what the message says.
 */
final class KeyRefusals {

    static final String BILLING = "https://billing.whoisfreaks.com";
    static final String SUPPORT = "support@whoisfreaks.com";

    private record Rule(List<String> phrases, Function<String, String> explain) {
        boolean matches(String text) {
            return phrases.stream().allMatch(text::contains);
        }
    }

    private static Rule rule(String phrase, String explanation) {
        return new Rule(List.of(phrase), message -> explanation);
    }

    private static final Pattern IN_BRACKETS = Pattern.compile("\\(([^)]+)\\)");
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");

    // First match wins, so more specific phrases come before the general ones they contain.
    private static final List<Rule> RULES = List.of(
            new Rule(List.of("ip address", "not whitelisted"), KeyRefusals::ipNotListed),
            rule("unable to verify your ip address",
                    "WhoisFreaks couldn't check this request's address against your API key's list of allowed IP addresses."
                            + " Try again; if it keeps happening, contact " + SUPPORT + "."),
            rule("suspicious activity",
                    "WhoisFreaks has blocked this API key for suspicious activity. Contact " + SUPPORT
                            + " to have it reviewed."),
            rule("limit of developer api key",
                    "This developer API key has reached its limit. Contact " + SUPPORT + " for help."),
            rule("not enabled for your account",
                    "This API isn't enabled for your WhoisFreaks account. Contact " + SUPPORT + " to get access."),
            rule("inactive or invalid",
                    "WhoisFreaks didn't accept this API key: it's either not a valid key or it's inactive. Check your key at "
                            + BILLING + "."),
            rule("api key is invalid",
                    "WhoisFreaks doesn't recognise this API key. Check that it's copied correctly; you can find your key at "
                            + BILLING + "."),
            rule("api record not found",
                    "WhoisFreaks doesn't recognise this API key. Check that it's copied correctly; you can find your key at "
                            + BILLING + "."),
            rule("api key is inactive",
                    "This API key is inactive. Check its status at " + BILLING + ", or contact " + SUPPORT + "."),
            rule("account is deactivated",
                    "Your WhoisFreaks account is deactivated. Contact " + SUPPORT + "."),
            rule("payment failure",
                    "Your subscription was stopped after repeated failed payments. Settle the payment or buy a new plan at "
                            + BILLING + "."),
            rule("subscription is deactivated",
                    "Your WhoisFreaks subscription is deactivated. Buy a new plan or add API credits at " + BILLING
                            + " to keep running lookups."),
            rule("buy subscription plan or add api credits",
                    "Your WhoisFreaks account has no active plan or API credits, which lookups need. Buy a plan or add API"
                            + " credits at " + BILLING + "."),
            rule("limit of api subscription plan credits",
                    "Your plan's credits are used up. Upgrade your plan or add API credits at " + BILLING + "."),
            rule("subscription surcharge credits",
                    "Your plan's surcharge (overage) credits are used up. Upgrade your plan or add API credits at "
                            + BILLING + "."),
            rule("limit of api credits",
                    "Your API credits are used up. Add more at " + BILLING + "."),
            rule("buy domainer package",
                    "This data feed needs a WhoisFreaks Domainer package, and your account doesn't have one. Buy one at "
                            + BILLING + "."),
            rule("domainer package plan is inactive",
                    "Your Domainer package, which this data feed needs, is inactive. Renew it at " + BILLING + "."),
            rule("buy database subscription",
                    "This needs a WhoisFreaks database subscription, and your account doesn't have one. Buy one at "
                            + BILLING + "."),
            rule("database subscription plan required for requested file is inactive",
                    "Your database subscription, which this file needs, is inactive. Renew it at " + BILLING + "."),
            new Rule(List.of("exceeded the download limit"), KeyRefusals::downloadLimit),
            rule("upgrade your plans",
                    "Your plan doesn't include this data. Upgrade it at " + BILLING + ".")
    );

    private KeyRefusals() {
    }

    /**
     * What to tell the user about a refused key, given the "message" (and "error") of the API's answer;
     * either may be empty.
     */
    static String explain(String message, String error) {
        String text = (message + " " + error).toLowerCase(Locale.ROOT);
        for (Rule rule : RULES) {
            if (rule.matches(text)) {
                return rule.explain().apply(message);
            }
        }
        String said = clean(message.isBlank() ? error : message);
        return "WhoisFreaks didn't accept the API key for this request."
                + (said.isEmpty() ? "" : " It said: " + said)
                + " Check your key, plan and credits at " + BILLING + ", or contact " + SUPPORT + ".";
    }

    /**
     * The key only accepts requests from listed IP addresses. Signed-in apps (ChatGPT, Claude and others
     * connected to mcp.whoisfreaks.com) reach WhoisFreaks from that server's address, never the user's own.
     */
    private static String ipNotListed(String message) {
        Matcher found = IN_BRACKETS.matcher(message);
        String ip = found.find() && !"unknown".equalsIgnoreCase(found.group(1).trim()) ? found.group(1).trim() : null;
        String from = ip == null ? "the address this request came from" : "this request's address, " + ip + ",";
        String add = ip == null ? "add that address" : "add " + ip;
        return "Your API key only accepts requests from the IP addresses on its list, and " + from + " isn't on it."
                + " Lookups from ChatGPT, Claude or another app connected to mcp.whoisfreaks.com come from that server's"
                + " address, not yours. To use the key here, " + add + " to the key's IP list or remove the list, at "
                + BILLING + ".";
    }

    private static String downloadLimit(String message) {
        Matcher found = NUMBER.matcher(message);
        String limit = found.find() ? " (" + found.group(1) + ")" : "";
        return "Your subscription's download limit" + limit + " is used up. Upgrade your plan at " + BILLING
                + ", or contact " + SUPPORT + ".";
    }

    /** The API's message without its "[For Technical Support: …]" suffix, since we name support ourselves. */
    private static String clean(String message) {
        return message.replaceAll("\\s*\\[For Technical Support:[^]]*]", "").trim();
    }
}
