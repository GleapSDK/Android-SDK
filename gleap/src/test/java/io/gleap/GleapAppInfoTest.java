package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.content.pm.PackageInfo;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * The app's version and build go with session start and identify, so audience rules in the
 * dashboard can target contacts by the app version they run.
 */
public class GleapAppInfoTest {
    private SdkTestEnvironment sdk;

    @Before
    public void setUp() {
        sdk = new SdkTestEnvironment();
    }

    @After
    public void tearDown() {
        sdk.tearDown();
    }

    @Test
    public void readsTheVersionNameAndVersionCode() throws Exception {
        JSONObject app = GleapAppInfo.of("2.0.620", "620");
        assertEquals(2, app.length());
        assertEquals("2.0.620", app.getString("version"));
        assertEquals("620", app.getString("build"));

        JSONObject trimmed = GleapAppInfo.of(" 2.10.1 ", " 7 ");
        assertEquals("2.10.1", trimmed.getString("version"));
        assertEquals("7", trimmed.getString("build"));

        JSONObject versionOnly = GleapAppInfo.of("3.0", null);
        assertEquals(1, versionOnly.length());
        assertEquals("3.0", versionOnly.getString("version"));
    }

    @Test
    public void leavesOutMissingOrEmptyValues() throws Exception {
        assertEquals(0, GleapAppInfo.of(null, null).length());
        assertEquals(0, GleapAppInfo.of("", "  ").length());
    }

    @Test
    public void sessionStartSendsTheAppVersion() throws Exception {
        GleapAppInfo.setForTesting("2.0.620", "620");
        sdk.server.respond("/sessions", 200, "{\"gleapId\":\"id-1\",\"gleapHash\":\"hash-1\"}");

        new GleapBaseSessionService().doInBackground();

        JSONObject app = sdk.server.last("/sessions").bodyJson().getJSONObject("app");
        assertEquals("2.0.620", app.getString("version"));
        assertEquals("620", app.getString("build"));
    }

    @Test
    public void identifySendsTheAppVersion() throws Exception {
        GleapAppInfo.setForTesting("2.0.620", "620");
        sdk.storeSession("id-1", "hash-1");
        sdk.server.respond("/sessions/identify", 200,
                "{\"gleapId\":\"id-9\",\"gleapHash\":\"hash-9\",\"userId\":\"user-1\"}");
        sdk.controller.setPendingIdentificationAction(
                new GleapSessionProperties("user-1", "Ada", "ada@example.com", "hmac-1"));

        new GleapIdentifyService().doInBackground();

        JSONObject body = sdk.server.last("/sessions/identify").bodyJson();
        assertEquals("user-1", body.getString("userId"));
        assertEquals("2.0.620", body.getJSONObject("app").getString("version"));
        assertEquals("620", body.getJSONObject("app").getString("build"));
    }

    @Test
    public void anUnknownAppVersionSendsAnEmptyAppObject() throws Exception {
        sdk.server.respond("/sessions", 200, "{\"gleapId\":\"id-1\",\"gleapHash\":\"hash-1\"}");

        new GleapBaseSessionService().doInBackground();

        JSONObject app = sdk.server.last("/sessions").bodyJson().getJSONObject("app");
        assertFalse(app.has("version"));
        assertFalse(app.has("build"));
    }

    @Test
    public void readsTheVersionFromThePackageInfo() throws Exception {
        PackageInfo info = new PackageInfo();
        info.versionName = "2.0.620";
        info.versionCode = 620;

        JSONObject app = GleapAppInfo.of(info);
        assertEquals("2.0.620", app.getString("version"));
        assertEquals("620", app.getString("build"));
        assertEquals(0, GleapAppInfo.of((PackageInfo) null).length());
    }

    @Test
    public void identifyKeepsTheAppsOwnAppAttribute() throws Exception {
        GleapAppInfo.setForTesting("2.0.620", "620");
        sdk.storeSession("id-1", "hash-1");
        sdk.server.respond("/sessions/identify", 200,
                "{\"gleapId\":\"id-9\",\"gleapHash\":\"hash-9\",\"userId\":\"user-1\"}");
        GleapSessionProperties props = new GleapSessionProperties("user-1", "Ada", "ada@example.com", "hmac-1");
        props.setCustomData(new JSONObject().put("app", "driver"));
        sdk.controller.setPendingIdentificationAction(props);

        new GleapIdentifyService().doInBackground();

        assertEquals("driver", sdk.server.last("/sessions/identify").bodyJson().getString("app"));
    }

    @Test
    public void aSessionHandedOverByTheMessengerSendsTheAppVersion() throws Exception {
        GleapAppInfo.setForTesting("2.0.620", "620");
        sdk.storeSession("id-1", "hash-1");
        sdk.server.respond("/sessions", 200, "{\"gleapId\":\"id-2\",\"gleapHash\":\"hash-2\"}");

        new GleapAdoptSessionService("id-2", "hash-2").doInBackground();

        JSONObject app = sdk.server.last("/sessions").bodyJson().getJSONObject("app");
        assertEquals("2.0.620", app.getString("version"));
        assertEquals("620", app.getString("build"));
    }
}
