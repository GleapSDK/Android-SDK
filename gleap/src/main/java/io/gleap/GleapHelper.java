package io.gleap;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.util.DisplayMetrics;

public class GleapHelper {
    /**
     * This method converts device specific pixels to density independent pixels.
     *
     * @param px A value in px (pixels) unit. Which we need to convert into db
     * @param context Context to get resources and device specific display metrics
     * @return A float value to represent dp equivalent to px value
     */
    public static int convertPixelsToDp(float px, Context context){
        return Math.round(px / ((float) context.getResources().getDisplayMetrics().densityDpi / DisplayMetrics.DENSITY_DEFAULT));
    }

    /**
     * This method converts dp unit to equivalent pixels, depending on device density.
     *
     * @param dp A value in dp (density independent pixels) unit. Which we need to convert into pixels
     * @param context Context to get resources and device specific display metrics
     * @return A float value to represent px equivalent to dp depending on device density
     */
    public static int convertDpToPixel(float dp, Context context){
        return Math.round(dp * ((float) context.getResources().getDisplayMetrics().densityDpi / DisplayMetrics.DENSITY_DEFAULT));
    }

    /**
     * Returns the device type for Android devices ({@code "tablet"} when smallest screen width is
     * at least 600dp, otherwise {@code "mobile"}).
     *
     * @return {@code "tablet"} or {@code "mobile"}
     */
    public static String getDeviceType() {
        try {
            Application app = GleapInitializer.getApplication();
            if (app != null && app.getResources() != null) {
                Configuration config = app.getResources().getConfiguration();
                if (config != null) {
                    return isTabletSmallestWidthDp(config.smallestScreenWidthDp) ? "tablet" : "mobile";
                }
            }
        } catch (Exception ignore) {
            // Fall back to mobile if application resources cannot be read.
        }
        return "mobile";
    }

    static boolean isTabletSmallestWidthDp(int smallestScreenWidthDp) {
        return smallestScreenWidthDp >= 600;
    }

}
