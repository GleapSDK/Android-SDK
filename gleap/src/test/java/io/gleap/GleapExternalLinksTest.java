package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Links from the widget, banners and modals: their pages (and every frame in them) can ask the
 * SDK to open a link, so the schemes that reach app data, run script or build intents are
 * never opened.
 */
public class GleapExternalLinksTest {
    @Test
    public void webLinksMailPhoneSmartLinksAndAppLinksMayBeOpened() {
        String[] allowed = {
                "https://help.example.com/articles/1",
                "http://example.com",
                "HTTPS://EXAMPLE.COM/",
                "mailto:support@example.com",
                "tel:+43123456",
                "gleap://article/123",
                "myapp://orders/42",
                "vnd.myapp+orders://open",
                "/relative/path",
        };
        for (String url : allowed) {
            assertTrue(url, GleapExternalLinks.mayOpen(url));
        }
    }

    @Test
    public void intentFileContentJavascriptAndDataLinksAreNeverOpened() {
        String[] blocked = {
                "intent://scan/#Intent;scheme=zxing;package=com.google.zxing.client.android;end",
                "INTENT:#Intent;action=android.intent.action.VIEW;end",
                "file:///data/data/com.example/shared_prefs/prefs.xml",
                "content://com.example.provider/secret",
                "javascript:alert(1)",
                " JavaScript:alert(1)",
                "java\tscript:alert(1)",
                "\nfile:///sdcard/Download",
                "data:text/html,<script>alert(1)</script>",
        };
        for (String url : blocked) {
            assertFalse(url, GleapExternalLinks.mayOpen(url));
        }
        assertFalse(GleapExternalLinks.mayOpen(null));
    }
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

    /**
     * The blocked schemes are a rule for web content. A link the app itself passes in goes to its
     * link handler, whatever its scheme.
     */
    @Test
    public void aLinkFromTheAppReachesItsLinkHandlerWithAnyScheme() {
        List<String> opened = new ArrayList<>();
        GleapMainThread.setTestExecutor(Runnable::run);
        GleapCallbacks.getInstance().registerCustomLinkHandler(opened::add);
        try {
            Gleap.getInstance().handleLink("intent://orders/42#Intent;scheme=shop;end");
            Gleap.getInstance().handleLink("https://shop.example/orders/42");
        } finally {
            GleapCallbacks.getInstance().registerCustomLinkHandler(null);
            GleapMainThread.setTestExecutor(null);
        }

        assertEquals(Arrays.asList("intent://orders/42#Intent;scheme=shop;end", "https://shop.example/orders/42"), opened);
    }
}
