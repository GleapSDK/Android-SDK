package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Console logs in a ticket: the app's own logcat lines (read without READ_LOGS) and
 * {@link Gleap#log}, each once, with time and level, and scrubbed by the shared contract.
 */
@RunWith(AndroidJUnit4.class)
public class ConsoleLogsE2ETest extends E2ETestBase {

    @Test
    public void logcatAndGleapLogEntriesArriveOnceScrubbedWithTimeAndLevel() throws Exception {
        String id = E2EEnvironment.unique("console");
        long before = System.currentTimeMillis();
        GleapLog.w("logcat-" + id + " Authorization: Bearer abcdefgh1234");
        Gleap.getInstance().log("custom-" + id + " password=hunter2", GleapLogLevel.ERROR);

        JSONArray console = E2EEnvironment.sendSilentReport(E2EEnvironment.unique("console-logs"))
                .getJSONArray("consoleLog");
        String all = console.toString();
        assertFalse(all, all.contains("abcdefgh1234"));
        assertFalse(all, all.contains("hunter2"));

        JSONObject logcat = onlyEntry(console, "logcat-" + id);
        assertEquals("Gleap: logcat-" + id + " Authorization: [REDACTED]", logcat.getString("log"));
        assertEquals("WARNING", logcat.getString("priority"));
        assertRecent(logcat, before);

        JSONObject custom = onlyEntry(console, "custom-" + id);
        assertEquals("custom-" + id + " password=[REDACTED]", custom.getString("log"));
        assertEquals("ERROR", custom.getString("priority"));
        assertRecent(custom, before);
    }

    @Test
    public void theRedactionContractHoldsWithTheDevicesRegexEngine() throws Exception {
        JSONObject contract = contract();
        JSONArray console = contract.getJSONArray("console");
        for (int i = 0; i < console.length(); i++) {
            String input = console.getJSONArray(i).getString(0);
            assertEquals("scrub(" + input + ")", console.getJSONArray(i).getString(1), GleapLogScrubber.scrub(input));
        }
    }

    private static JSONObject contract() throws Exception {
        InputStream in = ConsoleLogsE2ETest.class.getClassLoader().getResourceAsStream("logging-contract.json");
        assertNotNull("logging-contract.json is packaged with the tests", in);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        in.close();
        return new JSONObject(new String(out.toByteArray(), "UTF-8"));
    }

    private static JSONObject onlyEntry(JSONArray console, String marker) {
        JSONObject found = null;
        for (JSONObject entry : E2EEnvironment.objects(console)) {
            if (entry.optString("log").contains(marker)) {
                assertTrue("Logged once: " + marker, found == null);
                found = entry;
            }
        }
        assertNotNull("No console log with " + marker, found);
        return found;
    }

    private static void assertRecent(JSONObject entry, long before) throws Exception {
        long time = DateUtil.stringToDate(entry.getString("date")).getTime();
        // logcat keeps milliseconds; allow for its clock and the ticket's round trip.
        assertTrue(entry.toString(), time >= before - 1000 && time <= System.currentTimeMillis() + 1000);
    }
}
