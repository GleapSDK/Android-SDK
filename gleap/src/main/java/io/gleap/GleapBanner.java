package io.gleap;

import static io.gleap.GleapHelper.convertDpToPixel;

import android.app.Activity;
import android.graphics.Color;
import android.net.http.SslError;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;

import androidx.cardview.widget.CardView;

import org.json.JSONException;
import org.json.JSONObject;

import java.lang.ref.WeakReference;

import gleap.io.gleap.R;

class GleapBanner {
    private JSONObject bannerData;
    private final String bannerUrl = GleapConfig.getInstance().getBannerUrl();
    private WebView webView = null;
    private LinearLayout layout;
    private final WeakReference<Activity> parentActivityRef;
    private boolean initialized = false;

    public GleapBanner(JSONObject bannerData, Activity activity) {
        this.bannerData = bannerData;
        this.parentActivityRef = new WeakReference<>(activity);
        generateComponent();
    }

    private void generateComponent() {
        this.layout = getBannerComponent();
    }

    /**
     * Floating banners float above the app; inline ones take the top of the screen.
     */
    public boolean isFloating() {
        return bannerData != null && "floating".equalsIgnoreCase(bannerData.optString("format"));
    }

    /**
     * The banner color set in the dashboard, or null.
     */
    public Integer getBannerColor() {
        try {
            String color = bannerData.getJSONObject("config").optString("bannerColor", "");
            if (color.length() > 0) {
                return Color.parseColor(color);
            }
        } catch (Exception ignore) {}
        return null;
    }

    public LinearLayout getComponent() {
        return this.layout;
    }

    public void clearComponent() {
        if (this.webView != null) {
            this.webView.removeJavascriptInterface("GleapBannerJSBridge");
            this.webView.stopLoading();
            this.webView.clearHistory();
            this.webView.clearCache(true);
            this.webView.onPause();
            this.webView.removeAllViews();
            this.webView.destroyDrawingCache();
            this.webView.destroy();
        }
        this.layout = null;
        this.webView = null;
        this.bannerData = null;
        this.parentActivityRef.clear();
    }

    private boolean isTrustedBannerPage() {
        return webView != null && GleapCapture.sameOrigin(webView.getUrl(), bannerUrl);
    }

    public LinearLayout getBannerComponent() {
        final Activity activity = parentActivityRef.get();
        if (activity == null) {
            return null;
        }
        LinearLayout bannerContainer = new LinearLayout(activity);
        bannerContainer.setOrientation(LinearLayout.VERTICAL);
        bannerContainer.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bannerContainer.setLayoutParams(bannerParams);
        bannerContainer.setId(View.generateViewId());
        bannerContainer.setVisibility(View.GONE);

        activity.runOnUiThread(new Runnable() {
            public void run() {
                Activity host = parentActivityRef.get();
                if (host == null || host.isFinishing()) {
                    return;
                }
                try {
                    // Create the WebView and load a URL
                    webView = new WebView(host);
                    LinearLayout.LayoutParams webViewParams = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            100
                    );
                    webView.setLayoutParams(webViewParams);

                    WebSettings settings = webView.getSettings();
                    settings.setJavaScriptEnabled(true);
                    settings.setAllowFileAccess(false);
                    settings.setAllowContentAccess(false);
                    settings.setLoadWithOverviewMode(false);
                    settings.setUseWideViewPort(false);
                    settings.setBuiltInZoomControls(false);
                    settings.setDisplayZoomControls(false);
                    settings.setSupportZoom(false);
                    settings.setDefaultTextEncodingName("utf-8");
                    webView.addJavascriptInterface(new GleapBanner.GleapBannerJSBridge(), "GleapBannerJSBridge");
                    webView.setWebChromeClient(new GleapQuietChromeClient());
                    webView.setWebViewClient(new GleapBanner.GleapWebViewClient());
                    webView.loadUrl(bannerUrl);

                    if (isFloating()) {
                        CardView cardView = new CardView(host);
                        cardView.setBackgroundResource(R.drawable.rounded_corner);
                        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        params.setMargins(convertDpToPixel(20, host), convertDpToPixel(20, host), convertDpToPixel(20, host), convertDpToPixel(20, host));
                        cardView.setLayoutParams(params);
                        cardView.setElevation(20f);
                        cardView.addView(webView);
                        bannerContainer.addView(cardView);
                    } else {
                        bannerContainer.addView(webView);
                    }

                } catch (Exception exp) {
                    GleapLog.w("Could not build the banner", exp);
                }
            }
        });

        return bannerContainer;
    }

    private class GleapBannerJSBridge {
        public GleapBannerJSBridge() {}

        @JavascriptInterface
        public void gleapBannerCallback(String object) {
            final Activity activity = parentActivityRef.get();
            if (activity != null) {
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isTrustedBannerPage()) {
                            GleapLog.w("Ignored banner bridge message from an untrusted page");
                            return;
                        }
                        try {
                            JSONObject gleapCallback = new JSONObject(object);
                            String command = gleapCallback.getString("name");

                            switch (command) {
                                case "banner-loaded":
                                    sendBannerData();
                                    break;
                                case "banner-data-set":
                                    showWebView();
                                    break;
                                case "banner-close":
                                    GleapOverlayManager.getInstance().destroyBanner(true);
                                    break;
                                case "start-conversation":
                                    try {
                                        String botId = "";
                                        if (gleapCallback.has("data") && gleapCallback.getJSONObject("data").has("botId")) {
                                            botId = gleapCallback.getJSONObject("data").getString("botId");
                                        }
                                        Gleap.getInstance().startBot(botId);
                                    }catch (Exception exp) {}
                                    break;
                                case "show-form":
                                    try {
                                        String formId = "";
                                        if (gleapCallback.has("data") && gleapCallback.getJSONObject("data").has("formId")) {
                                            formId = gleapCallback.getJSONObject("data").getString("formId");
                                        }
                                        Gleap.getInstance().startFeedbackFlow(formId);
                                    }catch (Exception exp) {}
                                    break;
                                case "open-url":
                                    try {
                                        String url = gleapCallback.getString("data");
                                        if (url != null && url.length() > 0 && GleapExternalLinks.mayOpen(url)) {
                                            Gleap.getInstance().handleLink(url);
                                        }
                                    }catch (Exception exp) {}
                                    break;
                                case "start-custom-action":
                                    try {
                                        String action = gleapCallback.getJSONObject("data").getString("action");
                                        if (GleapCallbacks.getInstance().getCustomActions() != null) {
                                            GleapCallbacks.getInstance().getCustomActions().invoke(action, null);
                                        }
                                    }catch (Exception exp) {}
                                    break;
                                case "show-survey":
                                    try {
                                        String formId = "";
                                        if (gleapCallback.has("data") && gleapCallback.getJSONObject("data").has("formId")) {
                                            formId = gleapCallback.getJSONObject("data").getString("formId");
                                        }

                                        SurveyType surveyType = SurveyType.SURVEY_FULL;
                                        if (gleapCallback.has("data") && gleapCallback.getJSONObject("data").has("surveyFormat")) {
                                            String surveyFormat = gleapCallback.getJSONObject("data").getString("surveyFormat");
                                            if (surveyFormat.equalsIgnoreCase("survey")) {
                                                surveyType = SurveyType.SURVEY;
                                            }
                                        }
                                        Gleap.getInstance().showSurvey(formId, surveyType);
                                    }catch (Exception exp) {}
                                    break;
                                case "show-news-article":
                                    try {
                                        String articleId = gleapCallback.getJSONObject("data").getString("articleId");
                                        Gleap.getInstance().openNewsArticle(articleId, true);
                                    }catch (Exception exp) {}
                                    break;
                                case "show-checklist":
                                    try {
                                        String checklistId = gleapCallback.getJSONObject("data").getString("checklistId");
                                        Gleap.getInstance().openChecklist(checklistId, true);
                                    }catch (Exception exp) {}
                                    break;
                                case "show-help-article":
                                    try {
                                        String articleId = gleapCallback.getJSONObject("data").getString("articleId");
                                        Gleap.getInstance().openHelpCenterArticle(articleId, true);
                                    }catch (Exception exp) {}
                                    break;
                                case "banner-height":
                                    try {
                                        int minHeight = gleapCallback.getJSONObject("data").getInt("height");
                                        updateMinHeight(minHeight);
                                    } catch (Exception exp) {}
                                    break;
                            }
                        } catch (Exception err) {
                            GleapLog.w("Could not handle the banner message", err);
                        }
                    }
                });
            }
        }

        private void updateMinHeight(int minHeight) {
            Activity local = ActivityUtil.getCurrentActivity();
            if (webView == null || local == null) {
                return;
            }
            ViewGroup.LayoutParams webViewParams = webView.getLayoutParams();
            if (webViewParams == null) {
                return;
            }
            webViewParams.height = convertDpToPixel(minHeight, local);
            webView.setLayoutParams(webViewParams);
        }

        private void showWebView() {
            GleapOverlayManager.animateViewInOut(getComponent(), true);
            GleapOverlayManager.getInstance().reportShownBannerHeight();
        }

        private void sendBannerData() {
            try {
                sendMessage(generateGleapMessage("banner-data", bannerData));
            } catch (Exception err) {
            }
        }
    }

    /**
     * Send message to JS
     *
     * @param message
     */
    public void sendMessage(String message) {
        if (webView != null) {
            webView.evaluateJavascript("window.appMessage(" + message + ");", null);
        }
    }

    private String generateGleapMessage(String name, JSONObject data) throws JSONException {
        JSONObject message = new JSONObject();
        message.put("name", name);
        message.put("data", data);

        return message.toString();
    }

    private class GleapWebViewClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return GleapExternalLinks.openOutside(parentActivityRef.get(), url, bannerUrl);
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
        }

        public void onReceivedError(WebView view, int errorCode,
                                    String description, String failingUrl) {
            if (layout != null) {
                layout.setVisibility(View.GONE);
            }
        }
    }
}