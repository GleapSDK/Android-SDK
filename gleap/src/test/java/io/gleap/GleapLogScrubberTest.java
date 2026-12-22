package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.Date;

/**
 * The redaction contract shared by every Gleap SDK (src/test/resources/logging-contract.json).
 */
public class GleapLogScrubberTest {
    @After
    public void reset() {
        GleapConfig.getInstance().setEnableConsoleLogsFromCode(true);
        LogReader.getInstance().attachLogs(new JSONArray());
    }

    private static JSONObject contract() throws Exception {
        InputStream in = GleapLogScrubberTest.class.getClassLoader().getResourceAsStream("logging-contract.json");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        in.close();
        return new JSONObject(new String(out.toByteArray(), "UTF-8"));
    }

    @Test
    public void consoleTextIsScrubbedExactlyAsTheContractSays() throws Exception {
        JSONArray cases = contract().getJSONArray("console");
        for (int i = 0; i < cases.length(); i++) {
            String input = cases.getJSONArray(i).getString(0);
            String expected = cases.getJSONArray(i).getString(1);
            assertEquals("scrub(" + input + ")", expected, GleapLogScrubber.scrub(input));
        }
    }

    @Test
    public void networkUrlsAreSanitizedExactlyAsTheContractSays() throws Exception {
        GleapNetworkLogSanitizer sanitizer = new GleapNetworkLogSanitizer(
                Collections.<String>emptyList(), Collections.<String>emptyList());
        JSONArray cases = contract().getJSONArray("url");
        for (int i = 0; i < cases.length(); i++) {
            String input = cases.getJSONArray(i).getString(0);
            String expected = cases.getJSONArray(i).getString(1);
            assertEquals("sanitizeUrl(" + input + ")", expected, sanitizer.sanitizeUrl(input));
        }
    }

    @Test
    public void everyConsoleEntryIsCutThenScrubbed() throws Exception {
        GleapConfig.getInstance().setEnableConsoleLogsFromCode(false);
        Gleap.getInstance().log("login with password=hunter2 ok");
        // An attached entry cut inside its secret: the cut part is still masked.
        StringBuilder longLine = new StringBuilder();
        while (longLine.length() < LogReader.MAX_LOG_LENGTH - 40) {
            longLine.append('x');
        }
        longLine.append(" {\"password\":\"0123456789abcdefghijklmnop\"}");
        JSONObject attached = new JSONObject();
        attached.put("log", longLine.toString());
        attached.put("priority", "INFO");
        attached.put("date", DateUtil.dateToString(new Date(1000L)));
        Gleap.getInstance().attachConsoleLogs(new JSONArray().put(attached));

        JSONArray logs = LogReader.getInstance().getLogs();
        String all = logs.toString();
        assertFalse("hunter2 must not be sent: " + all, all.contains("hunter2"));
        assertFalse("the cut secret must not be sent: " + all, all.contains("0123456789"));
        assertTrue(all, all.contains("password=[REDACTED] ok"));
        assertTrue(all, logs.getJSONObject(0).getString("log")
                .endsWith(" {\"password\":\"[REDACTED]\"" + LogReader.TRUNCATED_MARKER));
    }
}
