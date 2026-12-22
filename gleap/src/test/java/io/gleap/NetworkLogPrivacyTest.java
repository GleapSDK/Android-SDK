package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Network and console log privacy: credential headers, url secrets, the SDK's own hosts, cut
 * bodies, manual logs and the caps on attached logs.
 */
public class NetworkLogPrivacyTest {

    @After
    public void resetConfig() {
        GleapConfig.getInstance().setApiUrl(GleapRegion.EU.getApiUrl());
        GleapConfig.getInstance().setWsApiUrl(GleapRegion.EU.getWsApiUrl());
        GleapConfig.getInstance().setEnableConsoleLogsFromCode(true);
        Gleap.getInstance().setNetworkLogsBlacklist(new String[0]);
        Gleap.getInstance().setNetworkLogPropsToIgnore(new String[0]);
        GleapBug.getInstance().getNetworkBuffer().clear();
        LogReader.getInstance().attachLogs(new JSONArray());
    }

    @Test
    public void masksAllSixteenDefaultCredentialHeadersCaseInsensitively() throws Exception {
        String[] credentialHeaders = {
                "Authorization", "Proxy-Authorization", "Cookie", "Set-Cookie",
                "X-Api-Key", "api-key", "X-Auth-Token", "X-Access-Token",
                "X-Csrf-Token", "X-Xsrf-Token", "X-Session-Token", "X-Amz-Security-Token",
                "Api-Token", "Gleap-Hash", "Gleap-Grant", "X-File-Session"
        };
        JSONObject headers = new JSONObject();
        for (String name : credentialHeaders) {
            headers.put(name, "secret-" + name);
        }
        headers.put("Content-Type", "application/json");

        JSONObject entry = new JSONObject();
        entry.put("url", "https://api.example.com/v1/items");
        JSONObject request = new JSONObject();
        request.put("headers", headers);
        entry.put("request", request);

        GleapNetworkLogSanitizer sanitizer = new GleapNetworkLogSanitizer(Collections.<String>emptyList(), Collections.<String>emptyList());
        JSONObject sanitized = sanitizer.sanitizeEntry(entry);
        assertNotNull(sanitized);

        JSONObject sanitizedHeaders = sanitized.getJSONObject("request").getJSONObject("headers");
        for (String name : credentialHeaders) {
            assertEquals(name, GleapNetworkLogSanitizer.REDACTED, sanitizedHeaders.getString(name));
        }
        assertEquals("application/json", sanitizedHeaders.getString("Content-Type"));
    }

    @Test
    public void masksUrlUserInfoAndRedactsSensitiveQueryAndFragmentParams() {
        GleapNetworkLogSanitizer sanitizer = new GleapNetworkLogSanitizer(Collections.<String>emptyList(), Collections.<String>emptyList());

        String cleaned = sanitizer.sanitizeUrl(
                "https://alice:topsecret@api.example.com/v1/auth?page=1&api_key=k123&token=t456&X-Amz-Signature=s789#access_token=fragTok&tab=home");

        assertFalse("Must mask URL userinfo", cleaned.contains("alice"));
        assertFalse("Must mask URL password", cleaned.contains("topsecret"));
        assertTrue(cleaned, cleaned.startsWith("https://***@api.example.com/v1/auth?"));
        assertTrue(cleaned.contains("page=1"));
        assertTrue(cleaned.contains("api_key=" + GleapNetworkLogSanitizer.REDACTED));
        assertTrue(cleaned.contains("token=" + GleapNetworkLogSanitizer.REDACTED));
        assertTrue(cleaned.contains("X-Amz-Signature=" + GleapNetworkLogSanitizer.REDACTED));
        assertTrue(cleaned.contains("access_token=" + GleapNetworkLogSanitizer.REDACTED));
        assertTrue(cleaned.contains("tab=home"));
        assertFalse(cleaned.contains("k123"));
        assertFalse(cleaned.contains("t456"));
        assertFalse(cleaned.contains("s789"));
        assertFalse(cleaned.contains("fragTok"));
    }

    @Test
    public void autoExcludesCustomApiAndWsHostsAndMatchesBlacklistCaseInsensitively() {
        GleapConfig.getInstance().setApiUrl("https://api.custom-gleap.example/v3");
        GleapConfig.getInstance().setWsApiUrl("wss://ws.custom-gleap.example");
        Gleap.getInstance().setNetworkLogsBlacklist(new String[]{"Internal-Payments.Example"});

        GleapNetworkLogSanitizer sanitizer = GleapNetworkLogSanitizer.fromConfig();

        assertTrue(sanitizer.isBlacklisted("https://API.CUSTOM-GLEAP.EXAMPLE/v3/sessions"));
        assertTrue(sanitizer.isBlacklisted("wss://ws.custom-gleap.example/socket"));
        assertTrue(sanitizer.isBlacklisted("https://internal-payments.example/charge"));
        assertTrue(GleapNetworkLogSanitizer.isBlacklistedByConfig("https://api.custom-gleap.example/v3/tickets"));
        assertFalse(sanitizer.isBlacklisted("https://api.customer-app.example/items"));
    }

    @Test
    public void aCustomApiUrlOnTheAppsOwnHostKeepsTheAppsRequests() {
        GleapConfig.getInstance().setApiUrl("https://api.shop.example/gleap/");
        GleapConfig.getInstance().setWsApiUrl("not a url");

        assertTrue(GleapNetworkLogSanitizer.isBlacklistedByConfig("https://API.shop.example/gleap/sessions"));
        assertFalse(GleapNetworkLogSanitizer.isBlacklistedByConfig("https://api.shop.example/orders"));
        assertFalse(GleapNetworkLogSanitizer.isBlacklistedByConfig("https://pay.example/?merchant=api.shop.example"));
        assertFalse(GleapNetworkLogSanitizer.isBlacklistedByConfig("https://shop.example/not a url"));
    }

    @Test
    public void aCustomApiUrlEndsAtItsHost() {
        GleapConfig.getInstance().setApiUrl("http://localhost");
        GleapConfig.getInstance().setWsApiUrl("wss://ws.shop.example");

        assertTrue(GleapNetworkLogSanitizer.isBlacklistedByConfig("http://localhost/sessions"));
        assertFalse(GleapNetworkLogSanitizer.isBlacklistedByConfig("http://localhost:3000/orders"));
        assertFalse(GleapNetworkLogSanitizer.isBlacklistedByConfig("wss://ws.shop.example.org/prices"));
    }

    @Test
    public void truncatedJsonObjectOrArrayUnderIgnoredKeyFailsClosed() {
        GleapNetworkLogSanitizer sanitizer = new GleapNetworkLogSanitizer(
                Arrays.asList("secret", "tokens"),
                Collections.<String>emptyList());

        String marker = Networklog.TRUNCATED_PREFIX + "200000 bytes]";
        String truncatedObj = "{\"ok\":1,\"secret\":{\"nested\":\"do-not-leak\",\"more\":\"cut" + marker;
        String sanitizedObj = sanitizer.sanitizeBody(truncatedObj, "application/json");
        assertFalse("Truncated ignored object must fail closed", sanitizedObj.contains("do-not-leak"));
        assertTrue(sanitizedObj.contains("\"secret\":\"[REDACTED]\""));
        assertTrue(sanitizedObj.endsWith(marker));

        String truncatedArr = "{\"ok\":1,\"tokens\":[\"tok1\",\"tok2\"" + marker;
        String sanitizedArr = sanitizer.sanitizeBody(truncatedArr, "application/json");
        assertFalse("Truncated ignored array must fail closed", sanitizedArr.contains("tok1"));
        assertTrue(sanitizedArr.contains("\"tokens\":\"[REDACTED]\""));
        assertTrue(sanitizedArr.endsWith(marker));
    }

    @Test
    public void manualHttpInterceptorMasksCredentialsWithoutMutatingCallerAndSkipsBlacklist() throws Exception {
        Gleap.getInstance().setNetworkLogsBlacklist(new String[]{"blocked.example"});

        JSONObject reqHeaders = new JSONObject();
        reqHeaders.put("Authorization", "Bearer raw-token");
        reqHeaders.put("X-Api-Key", "raw-api-key");
        reqHeaders.put("Accept", "application/json");
        JSONObject request = new JSONObject();
        request.put("headers", reqHeaders);

        GleapHttpInterceptor.log("https://blocked.example/secret", RequestType.GET, 200, 10, request, new JSONObject());
        assertEquals(0, GleapBug.getInstance().getNetworkBuffer().getNetworklogs().length);

        GleapHttpInterceptor.log("https://api.example.com/profile", RequestType.GET, 200, 15, request, new JSONObject());

        assertEquals("Caller's headers must not be mutated", "Bearer raw-token", reqHeaders.getString("Authorization"));

        Networklog[] recorded = GleapBug.getInstance().getNetworkBuffer().getNetworklogs();
        assertEquals(1, recorded.length);
        JSONObject storedHeaders = recorded[0].toRawJSON().getJSONObject("request").getJSONObject("headers");
        assertEquals(GleapNetworkLogSanitizer.REDACTED, storedHeaders.getString("Authorization"));
        assertEquals(GleapNetworkLogSanitizer.REDACTED, storedHeaders.getString("X-Api-Key"));
        assertEquals("application/json", storedHeaders.getString("Accept"));
    }

    @Test
    public void networkBufferCapsAttachedNetworkLogsAndKeepsNewest() throws Exception {
        NetworkBuffer buffer = new NetworkBuffer();
        int total = NetworkBuffer.MAX_ATTACHED_AMOUNT + 25;
        JSONArray many = new JSONArray();
        for (int i = 0; i < total; i++) {
            JSONObject entry = new JSONObject();
            entry.put("url", "https://api.example.com/item/" + i);
            many.put(entry);
        }

        buffer.attachNetworkLogs(many);
        JSONArray stored = buffer.getAttachedNetworkLogs();

        assertEquals(NetworkBuffer.MAX_ATTACHED_AMOUNT, stored.length());
        assertEquals("https://api.example.com/item/25", stored.getJSONObject(0).getString("url"));
        assertEquals("https://api.example.com/item/" + (total - 1),
                stored.getJSONObject(stored.length() - 1).getString("url"));
    }

    @Test
    public void logReaderCapsAttachedLogsAndScrubsThem() throws Exception {
        GleapConfig.getInstance().setEnableConsoleLogsFromCode(false);
        LogReader reader = LogReader.getInstance();
        int total = LogReader.MAX_ATTACHED_LOGS + 20;
        JSONArray many = new JSONArray();
        for (int i = 0; i < total; i++) {
            JSONObject entry = new JSONObject();
            entry.put("log", "entry-" + i + " Authorization: Bearer secret-" + i);
            entry.put("priority", "INFO");
            entry.put("date", DateUtil.dateToString(new java.util.Date(1000L + i)));
            many.put(entry);
        }

        reader.attachLogs(many);
        JSONArray merged = reader.getLogs();

        assertTrue(merged.length() >= LogReader.MAX_ATTACHED_LOGS);
        String first = merged.getJSONObject(0).getString("log");
        assertTrue("Expected oldest kept attached entry to start with entry-20, got: " + first,
                first.startsWith("entry-20 "));
        assertFalse(first.contains("secret-20"));
        assertTrue(first.contains(GleapNetworkLogSanitizer.REDACTED));
    }
}
