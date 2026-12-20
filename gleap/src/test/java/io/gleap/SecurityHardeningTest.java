package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Date;

/**
 * Unit tests for Wave 1 and Wave 4 hardening helpers: origin checks, smart links,
 * encrypted-store fallback, checklist math, screenshot filtering, JSON merging,
 * image downsampling, and UTC date formatting.
 */
public class SecurityHardeningTest {

    @Test
    public void isOwnOriginRejectsSubstringSpoofing() {
        String ownUrl = "https://messenger-app.gleap.io/appnew";

        assertTrue(GleapExternalLinks.isOwnOrigin("https://messenger-app.gleap.io/other", ownUrl));
        assertTrue(GleapExternalLinks.isOwnOrigin("HTTPS://MESSENGER-APP.GLEAP.IO/appnew?x=1", ownUrl));
        assertFalse(GleapExternalLinks.isOwnOrigin("https://evil.example/?next=" + ownUrl, ownUrl));
        assertFalse(GleapExternalLinks.isOwnOrigin("https://messenger-app.gleap.io.evil.example/appnew", ownUrl));
        assertFalse(GleapExternalLinks.isOwnOrigin("http://messenger-app.gleap.io/appnew", ownUrl));
        assertFalse(GleapExternalLinks.isOwnOrigin("https://messenger-app.gleap.io:8443/appnew", ownUrl));
        assertFalse(GleapExternalLinks.isOwnOrigin(null, ownUrl));
    }

    @Test
    public void isSmartLinkMatchesGleapSchemeCaseInsensitively() {
        assertTrue(GleapLinkHandler.isSmartLink("gleap://article/123"));
        assertTrue(GleapLinkHandler.isSmartLink("GLEAP://article/123"));
        assertTrue(GleapLinkHandler.isSmartLink("Gleap://checklist/abc"));
        assertTrue(GleapLinkHandler.isSmartLink("  gleap://help/1"));
        assertFalse(GleapLinkHandler.isSmartLink("https://gleap.io/article/123"));
        assertFalse(GleapLinkHandler.isSmartLink("javascript:alert(1)"));
        assertFalse(GleapLinkHandler.isSmartLink(null));
    }

    @Test
    public void encryptionFailureKeepsValueInMemoryWithoutWritingPlaintextToDisk() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        // A null SecretKey makes ValueCipher.encrypt throw InvalidKeyException.
        GleapPreferencesHelper.ValueCipher failingCipher = new GleapPreferencesHelper.ValueCipher(null, null);
        GleapPreferencesHelper store = new GleapPreferencesHelper(prefs, failingCipher);

        store.putString("session_hash", "super-secret-hash");

        assertFalse("Plaintext must never be written to disk on encryption failure", prefs.contains("session_hash"));
        assertEquals("super-secret-hash", store.getString("session_hash", "fallback"));

        store.remove("session_hash");
        assertEquals("fallback", store.getString("session_hash", "fallback"));

        store.putString("session_id", "id-1");
        assertEquals("id-1", store.getString("session_id", null));
        store.clear();
        assertNull(store.getString("session_id", null));
    }

    @Test
    public void checklistProgressHandlesZeroAndNegativeTotalSteps() {
        assertEquals(0f, GleapChatMessage.computeChecklistProgress(0, 0), 0.0001f);
        assertEquals(0f, GleapChatMessage.computeChecklistProgress(2, 0), 0.0001f);
        assertEquals(0f, GleapChatMessage.computeChecklistProgress(1, -3), 0.0001f);
        assertEquals(0.54f, GleapChatMessage.computeChecklistProgress(1, 2), 0.0001f);
        assertEquals(1.0f, GleapChatMessage.computeChecklistProgress(3, 3), 0.0001f);
        assertEquals(1.0f, GleapChatMessage.computeChecklistProgress(5, 3), 0.0001f);
    }

    @Test
    public void screenshotMetadataFilterMatchesOnlyScreenshots() {
        assertTrue(ScreenshotGestureDetector.isScreenshotMetadata("Screenshot_20260101.png", null, null, null));
        assertTrue(ScreenshotGestureDetector.isScreenshotMetadata(null, "/storage/emulated/0/Pictures/Screenshots/img.png", null, null));
        assertTrue(ScreenshotGestureDetector.isScreenshotMetadata(null, null, "Screenshots", null));
        assertTrue(ScreenshotGestureDetector.isScreenshotMetadata(null, null, null, "Pictures/Screenshots/"));
        assertFalse(ScreenshotGestureDetector.isScreenshotMetadata("IMG_1234.jpg", "/storage/emulated/0/DCIM/Camera/IMG_1234.jpg", "Camera", "DCIM/Camera/"));
        assertFalse(ScreenshotGestureDetector.isScreenshotMetadata((String[]) null));
    }

    @Test
    public void mergeJsonObjectsHandlesNullFirstObject() throws Exception {
        JSONObject attrs = new JSONObject();
        attrs.put("priority", "high");
        attrs.put("count", 3);

        JSONObject merged = GleapBug.getInstance().mergeJSONObjects(null, attrs);

        assertEquals("high", merged.getString("priority"));
        assertEquals(3, merged.getInt("count"));
    }

    @Test
    public void loadingBackgroundComputeInSampleSizeDownsamplesByPowerOfTwo() {
        assertEquals(1, GleapLoadingBackgroundView.computeInSampleSize(800, 600, 1080, 1920));
        assertEquals(2, GleapLoadingBackgroundView.computeInSampleSize(2000, 1500, 1000, 750));
        assertEquals(4, GleapLoadingBackgroundView.computeInSampleSize(4000, 3000, 1000, 750));
        assertEquals(8, GleapLoadingBackgroundView.computeInSampleSize(8000, 6000, 1000, 750));
        assertEquals(1, GleapLoadingBackgroundView.computeInSampleSize(0, 0, 1000, 1000));
    }

    @Test
    public void dateUtilFormatsAndParsesUtcIsoDates() throws Exception {
        Date epoch = new Date(0L);
        assertEquals("1970-01-01T00:00:00.000Z", DateUtil.dateToString(epoch));

        Date parsed = DateUtil.stringToDate("2026-12-20T14:30:45.123Z");
        assertEquals("2026-12-20T14:30:45.123Z", DateUtil.dateToString(parsed));
    }
}
