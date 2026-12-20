# Consumer ProGuard / R8 rules packaged into the Gleap AAR.
# Keep WebView JavaScript bridge methods invoked by name from the Gleap messenger, banners, and modals.
-keepclassmembers class io.gleap.GleapWidgetBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class io.gleap.GleapBanner$GleapBannerJSBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class io.gleap.GleapModal$GleapModalJSBridge {
    @android.webkit.JavascriptInterface <methods>;
}
