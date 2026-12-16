package io.gleap;

import android.app.Activity;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowInsets;
import android.view.WindowMetrics;

import androidx.annotation.RequiresApi;

/**
 * The size of an activity's window as {@code Display#getMetrics} reports it from the activity,
 * without the call that Android 11 deprecated.
 */
final class GleapWindowSize {
    private GleapWindowSize() {}

    /** The smaller of the window's width and height, in pixels. */
    static int smallerSidePx(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return smallerSideFromWindowMetrics(activity);
        }
        DisplayMetrics metrics = legacyDisplayMetrics(activity);
        return Math.min(metrics.widthPixels, metrics.heightPixels);
    }

    // Display#getMetrics from an activity reports the whole window for apps that target Android 15
    // on Android 15 and later, else the window without navigation bars and display cutout.
    @RequiresApi(Build.VERSION_CODES.R)
    private static int smallerSideFromWindowMetrics(Activity activity) {
        WindowMetrics metrics = activity.getWindowManager().getCurrentWindowMetrics();
        Rect bounds = metrics.getBounds();
        int width = bounds.width();
        int height = bounds.height();
        boolean wholeWindow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
                && activity.getApplicationInfo().targetSdkVersion >= Build.VERSION_CODES.VANILLA_ICE_CREAM;
        if (!wholeWindow) {
            Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout());
            width -= insets.left + insets.right;
            height -= insets.top + insets.bottom;
        }
        return Math.min(width, height);
    }

    /** Display#getMetrics from the activity: for Android 10 and older, where it is not deprecated. */
    @SuppressWarnings("deprecation")
    static DisplayMetrics legacyDisplayMetrics(Activity activity) {
        DisplayMetrics metrics = new DisplayMetrics();
        activity.getWindowManager().getDefaultDisplay().getMetrics(metrics);
        return metrics;
    }
}
