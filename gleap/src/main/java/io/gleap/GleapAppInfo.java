package io.gleap;

import android.content.pm.PackageInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * The app's version and build (versionName and versionCode), sent with session start and identify
 * so audience rules in the dashboard can target contacts by the app version they run.
 */
final class GleapAppInfo {
    private static volatile boolean overridden;
    private static volatile String overrideVersion;
    private static volatile String overrideBuild;

    private GleapAppInfo() {
    }

    /** {@code version} and {@code build}, trimmed; a missing or empty value is left out. */
    @NonNull
    static JSONObject of(@Nullable String version, @Nullable String build) {
        JSONObject app = new JSONObject();
        try {
            String trimmedVersion = textOf(version);
            if (trimmedVersion != null) {
                app.put("version", trimmedVersion);
            }
            String trimmedBuild = textOf(build);
            if (trimmedBuild != null) {
                app.put("build", trimmedBuild);
            }
        } catch (JSONException ignored) {
            // put() only throws for a null key or a non-finite number: neither can happen here.
        }
        return app;
    }

    @NonNull
    static JSONObject of(@Nullable PackageInfo info) {
        throw new UnsupportedOperationException("not implemented");
    }

    /** The running app's version and build, as PhoneMeta read them at initialization. */
    @NonNull
    static JSONObject current() {
        if (overridden) {
            return of(overrideVersion, overrideBuild);
        }
        return of(PhoneMeta.getReleaseVersionNumber(), PhoneMeta.getBuildVersionNumber());
    }

    /** Unit tests run without a package manager; null for both values returns to PhoneMeta. */
    static void setForTesting(@Nullable String version, @Nullable String build) {
        overrideVersion = version;
        overrideBuild = build;
        overridden = version != null || build != null;
    }

    @Nullable
    private static String textOf(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }
}
