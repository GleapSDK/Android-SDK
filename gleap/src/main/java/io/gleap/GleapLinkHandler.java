package io.gleap;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

/**
 * Links opened from the widget, banners, modals and the app: gleap: smart links open the
 * matching widget screen, everything else goes to the app's link handler or the browser.
 */
final class GleapLinkHandler {
    private GleapLinkHandler() {
    }

    static boolean isSmartLink(String url) {
        return "gleap".equals(GleapExternalLinks.scheme(url));
    }

    static void handleLink(final String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        if (!GleapExternalLinks.mayOpen(url)) {
            GleapLog.w("Blocked a link with a disallowed scheme");
            return;
        }

        GleapMainThread.postDelayed(new Runnable() {
            @Override
            public void run() {
                // Smartlink, handle internally.
                if (isSmartLink(url)) {
                    if (GleapDetectorUtil.isWidgetOpen()) {
                        // Try again later.
                        Gleap.getInstance().handleLink(url);
                    } else {
                        Gleap.getInstance().handleGleapLink(url);
                    }
                    return;
                }

                // Use custom link handler.
                if (GleapCallbacks.getInstance().getCustomLinkHandler() != null) {
                    GleapCallbacks.getInstance().getCustomLinkHandler().invoke(url);
                    return;
                }

                // If URL doesn't start with http or https, mailto or tel, close the widget.
                String scheme = GleapExternalLinks.scheme(url);
                if (!"http".equals(scheme) && !"https".equals(scheme)
                        && !"mailto".equals(scheme) && !"tel".equals(scheme)) {
                    Gleap.getInstance().close();
                }

                // Open externally.
                openUrlExternally(url);
            }
        }, 250);
    }

    /**
     * Opens the widget screen of a smart link, e.g. {@code gleap://article/<id>}.
     */
    static void handleGleapLink(String href) {
        if (href == null || !isSmartLink(href)) {
            return;
        }
        try {
            Gleap gleap = Gleap.getInstance();
            String[] urlParts = href.split("/");
            if (urlParts.length < 3) {
                GleapLog.w("Invalid smart link format");
                return;
            }
            String type = urlParts[2];
            String targetId = urlParts.length > 3 ? urlParts[3] : "";

            switch (type) {
                case "article":
                    gleap.openHelpCenterArticle(targetId, true);
                    break;
                case "collection":
                    gleap.openHelpCenterCollection(targetId, true);
                    break;
                case "survey":
                    gleap.showSurvey(targetId);
                    break;
                case "bot":
                    gleap.startBot(targetId, true);
                    break;
                case "news":
                    gleap.openNewsArticle(targetId, true);
                    break;
                case "flow":
                    gleap.startFeedbackFlow(targetId, true);
                    break;
                case "checklist":
                    gleap.startChecklist(targetId, true);
                    break;
                case "tour":
                    GleapLog.w("Product tours are not supported on mobile.");
                    break;
                default:
                    GleapLog.w("Invalid smart link type provided");
                    break;
            }
        } catch (Exception e) {
            GleapErrors.report(e, "handleGleapLink");
        }
    }

    private static void openUrlExternally(String url) {
        try {
            Activity local = ActivityUtil.getCurrentActivity();
            if (local == null) {
                return;
            }
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            local.startActivity(browserIntent);
        } catch (Exception e) {
            GleapErrors.report(e, "openUrlExternally");
        }
    }
}
