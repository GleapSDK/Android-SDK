package io.gleap;

import static io.gleap.GleapHelper.convertDpToPixel;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Outline;
import android.net.http.SslError;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.view.WindowInsets;
import android.view.WindowMetrics;

import androidx.cardview.widget.CardView;

import org.json.JSONException;
import org.json.JSONObject;

import java.lang.ref.WeakReference;

/**
 * Gleap modal that shows a WebView inside a rounded CardView.
 * <p>
 * **Fix #4 – align WebView & clipper heights**<br>
 * CardViewʼs <code>useCompatPadding</code> adds extra internal padding which
 * made the WebView appear "longer" than the clipped frame.  We disable that
 * padding and rely entirely on the clipperʼs outline for rounded corners.
 */
class GleapModal {

    // ------------------------------------------------------------------
    // Fields
    // ------------------------------------------------------------------
    private final WeakReference<Activity> parentActivityRef;
    private JSONObject modalData;
    private final String modalUrl = GleapConfig.getInstance().getModalUrl();
    private WebView webView;
    private LinearLayout backdrop;
    private CardView cardView;
    private FrameLayout clipper; // container that controls visible height
    private boolean modalLoaded = false;

    private static final int MAX_LANDSCAPE_WIDTH_DP = 400;
    private int maxAllowedHeightPx; // recalculated after every rotation

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------
    GleapModal(JSONObject data, Activity activity) {
        this.modalData = data;
        this.parentActivityRef = new WeakReference<>(activity);
        this.backdrop = buildBackdrop();
    }

    LinearLayout getComponent() { return backdrop; }

    void clearComponent() {
        if (webView != null) {
            webView.removeJavascriptInterface("GleapModalJSBridge");
            webView.stopLoading();
            webView.clearHistory();
            webView.clearCache(true);
            webView.onPause();
            webView.removeAllViews();
            webView.destroy();
        }
        backdrop = null;
        webView  = null;
        cardView = null;
        clipper = null;
        modalData = null;
        parentActivityRef.clear();
    }

    private boolean isTrustedModalPage() {
        return webView != null && GleapCapture.sameOrigin(webView.getUrl(), modalUrl);
    }

    // ------------------------------------------------------------------
    // Construction helpers
    // ------------------------------------------------------------------
    private LinearLayout buildBackdrop() {
        final Activity activity = parentActivityRef.get();
        if (activity == null) {
            return null;
        }
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER);
        container.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        container.setBackgroundColor(Color.TRANSPARENT);
        container.setFitsSystemWindows(true);
        container.setClickable(true);
        container.setId(View.generateViewId());
        container.setVisibility(View.GONE);
        container.setOnClickListener(v -> {
            // Check if we need to restore background and feedback button visibility
            boolean canCloseModal = true;

            try {
                if (this.modalData != null) {
                    canCloseModal = modalData.optBoolean("showCloseButton", true);
                }
            } catch (Exception e) {
                // Default to true if modalData cannot be read.
            }

            if (canCloseModal) {
                GleapOverlayManager.getInstance().destroyModal(true, false);
            }
        });

        activity.runOnUiThread(() -> buildCard(container));
        return container;
    }

    private void buildCard(LinearLayout container) {
        Activity activity = parentActivityRef.get();
        if (activity == null || activity.isFinishing()) {
            return;
        }
        // ---------------- WebView --------------------------------------
        webView = new WebView(activity);
        webView.setBackgroundColor(Color.TRANSPARENT);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setLoadWithOverviewMode(false);
        s.setUseWideViewPort(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(false);
        s.setDefaultTextEncodingName("utf-8");

        webView.addJavascriptInterface(new GleapModalJSBridge(), "GleapModalJSBridge");
        webView.setWebChromeClient(new GleapQuietChromeClient());
        webView.setWebViewClient(new GleapModalWebViewClient());
        webView.loadUrl(modalUrl);

        // ---------------- Clipper (FrameLayout) ------------------------
        clipper = new FrameLayout(activity);
        float radiusPx = convertDpToPixel(20, activity);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            clipper.setClipToOutline(true);
            clipper.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                }
            });
        }

        maxAllowedHeightPx = calcMaxAllowedHeight(activity);

        FrameLayout.LayoutParams clipLP = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxAllowedHeightPx);
        clipper.setLayoutParams(clipLP);

        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        clipper.addView(webView);

        // ---------------- CardView -------------------------------------
        cardView = new CardView(activity);
        cardView.setCardBackgroundColor(Color.WHITE);
        cardView.setRadius(radiusPx);
        cardView.setCardElevation(convertDpToPixel(8, activity));
        cardView.setPreventCornerOverlap(false);   // no extra inner padding
        cardView.setUseCompatPadding(false);       // **FIX** – removes extra padding
        cardView.setClickable(true);
        cardView.addView(clipper);

        boolean landscape = isLandscape(activity);
        LinearLayout.LayoutParams cardLP = new LinearLayout.LayoutParams(
                landscape ? convertDpToPixel(MAX_LANDSCAPE_WIDTH_DP, activity) : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = convertDpToPixel(20, activity);
        cardLP.setMargins(m, m, m, m);
        cardLP.gravity = Gravity.CENTER;
        cardView.setLayoutParams(cardLP);

        container.addView(cardView);
    }

    // ------------------------------------------------------------------
    // Orientation adjustments
    // ------------------------------------------------------------------
    void adjustForOrientation() {
        Activity activity = parentActivityRef.get();
        if (activity == null || cardView == null || clipper == null) {
            return;
        }

        boolean landscape = isLandscape(activity);
        LinearLayout.LayoutParams cardLP = (LinearLayout.LayoutParams) cardView.getLayoutParams();
        cardLP.width = landscape ? convertDpToPixel(MAX_LANDSCAPE_WIDTH_DP, activity) : ViewGroup.LayoutParams.MATCH_PARENT;
        cardView.setLayoutParams(cardLP);

        maxAllowedHeightPx = calcMaxAllowedHeight(activity);
        ViewGroup.LayoutParams clipLP = clipper.getLayoutParams();
        clipLP.height = Math.min(clipLP.height, maxAllowedHeightPx);
        clipper.setLayoutParams(clipLP);
        clipper.invalidateOutline();
    }

    private static boolean isLandscape(Activity activity) {
        return activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private int calcMaxAllowedHeight(Activity activity) {
        // CardView margins we added in buildCard() → 20 dp top + 20 dp bottom
        final int marginPx = convertDpToPixel(20, activity) * 2;

        int screenHeightPx;      // full window height in pixels
        int insetTopPx  = 30;     // status-bar or cut-out
        int insetBotPx  = 30;     // nav-bar / gesture area

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowMetrics metrics = activity.getWindowManager()
                    .getCurrentWindowMetrics();
            screenHeightPx = metrics.getBounds().height();

            Insets insets = metrics.getWindowInsets()
                    .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout());
            insetTopPx  = insets.top;
            insetBotPx  = insets.bottom;
        } else {
            DisplayMetrics dm = new DisplayMetrics();
            activity.getWindowManager().getDefaultDisplay().getMetrics(dm);
            screenHeightPx = dm.heightPixels;
        }

        int safeAreaAdjusted = screenHeightPx - insetTopPx - insetBotPx - marginPx;

        // Never allow the modal to consume more than 80 % of the *raw* screen height
        int eightyPercentCap = (int) (screenHeightPx * 0.80f);

        return Math.min(safeAreaAdjusted, eightyPercentCap);
    }

    // ------------------------------------------------------------------
    // JS bridge & helpers
    // ------------------------------------------------------------------
    private class GleapModalJSBridge {
        @JavascriptInterface public void gleapModalCallback(String raw) {
            Activity activity = parentActivityRef.get();
            if (activity == null) {
                return;
            }
            activity.runOnUiThread(() -> handleCallback(raw));
        }

        private void handleCallback(String raw) {
            if (!isTrustedModalPage()) {
                GleapLog.w("Ignored modal bridge message from an untrusted page");
                return;
            }
            try {
                JSONObject cb = new JSONObject(raw);
                switch (cb.getString("name")) {
                    case "modal-loaded":       modalLoaded = true; sendModalData(); break;
                    case "modal-data-set":     GleapOverlayManager.animateViewInOut(getComponent(), true); break;
                    case "modal-close":        GleapOverlayManager.getInstance().destroyModal(true, false); break;
                    case "start-conversation": startConversation(cb); break;
                    case "show-form":          showForm(cb); break;
                    case "open-url":           openUrl(cb.optString("data")); break;
                    case "start-custom-action":startCustomAction(cb); break;
                    case "show-survey":        showSurvey(cb); break;
                    case "show-news-article":  Gleap.getInstance().openNewsArticle(cb.getJSONObject("data").getString("articleId"), true); break;
                    case "show-checklist":     Gleap.getInstance().openChecklist(cb.getJSONObject("data").getString("checklistId"), true); break;
                    case "show-help-article":  Gleap.getInstance().openHelpCenterArticle(cb.getJSONObject("data").getString("articleId"), true); break;
                    case "modal-height":       updateMinHeight(cb.getJSONObject("data").getInt("height")); break;
                    default: break;
                }
            } catch (Exception e) {
                GleapLog.w("Could not handle the modal message", e);
            }
        }

        private void updateMinHeight(int requestedDp) {
            Activity activity = parentActivityRef.get();
            if (activity == null || clipper == null) {
                return;
            }
            int requestedPx = convertDpToPixel(requestedDp, activity);
            int newHeight = Math.min(requestedPx, maxAllowedHeightPx);
            ViewGroup.LayoutParams lp = clipper.getLayoutParams();
            if (lp == null) {
                return;
            }
            lp.height = newHeight;
            clipper.setLayoutParams(lp);
            clipper.invalidateOutline();
        }

        // ---- helper methods ------------------------------------------
        private void startConversation(JSONObject cb) throws JSONException {
            String botId = cb.optJSONObject("data") == null ? "" : cb.getJSONObject("data").optString("botId", "");
            Gleap.getInstance().startBot(botId);
        }
        private void showForm(JSONObject cb) throws JSONException {
            String formId = cb.optJSONObject("data") == null ? "" : cb.getJSONObject("data").optString("formId", "");
            Gleap.getInstance().startFeedbackFlow(formId);
        }

        private void openUrl(String url) {
            if (url != null && !url.isEmpty() && GleapExternalLinks.mayOpen(url)) Gleap.getInstance().handleLink(url);
        }

        private void startCustomAction(JSONObject cb) throws JSONException {
            if (GleapCallbacks.getInstance().getCustomActions() == null) return;
            String action = cb.optJSONObject("data") == null ? "" : cb.getJSONObject("data").optString("action", "");
            GleapCallbacks.getInstance().getCustomActions().invoke(action, null);
        }

        private void showSurvey(JSONObject cb) throws JSONException {
            String formId = cb.optJSONObject("data") == null ? "" : cb.getJSONObject("data").optString("formId", "");
            SurveyType type = SurveyType.SURVEY_FULL;
            if (cb.optJSONObject("data") != null && "survey".equalsIgnoreCase(cb.getJSONObject("data").optString("surveyFormat", ""))) {
                type = SurveyType.SURVEY;
            }
            Gleap.getInstance().showSurvey(formId, type);
        }
    }

    // ------------------------------------------------------------------
    // WebView helpers
    // ------------------------------------------------------------------
    private void sendModalData() {
        if (modalData == null) {
            return;
        }
        try {
            // Get config values with fallbacks
            String primaryColor = GleapConfig.getInstance().getColor() != null ? GleapConfig.getInstance().getColor() : "#485BFF";
            String backgroundColor = GleapConfig.getInstance().getBackgroundColor() != null ? GleapConfig.getInstance().getBackgroundColor() : "#FFFFFF";

            // Create a copy of modalData to avoid modifying the original
            JSONObject dataToSend = new JSONObject(modalData.toString());

            // Add the color fields at the root level
            dataToSend.put("primaryColor", primaryColor);
            dataToSend.put("backgroundColor", backgroundColor);

            sendMessage(generateGleapMessage("modal-data", dataToSend));
        } catch (Exception ignored) {
            // Ignore malformed modal payload when building the bridge message.
        }
    }

    /**
     * Resends the modal data, e.g. with new colors after a color scheme change.
     * Before the modal page loaded, modal-loaded sends it anyway.
     */
    void resendModalData() {
        if (modalLoaded) {
            sendModalData();
        }
    }

    void sendMessage(String message) {
        if (webView != null) {
            webView.evaluateJavascript("window.appMessage(" + message + ");", null);
        }
    }

    private String generateGleapMessage(String name, JSONObject data) throws JSONException {
        return new JSONObject().put("name", name).put("data", data).toString();
    }

    // ------------------------------------------------------------------
    // WebViewClient & WebChromeClient
    // ------------------------------------------------------------------
    private class GleapModalWebViewClient extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return GleapExternalLinks.openOutside(parentActivityRef.get(), url, modalUrl);
        }

        @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
        }

        @Override public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
            if (backdrop != null) backdrop.setVisibility(View.GONE);
        }
    }

}
