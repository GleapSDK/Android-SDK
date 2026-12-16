package io.gleap;

import android.app.Application;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * The app's version and build (versionName and versionCode), sent with session start, the session
 * handover and identify so audience rules in the dashboard can target contacts by app version.
 */
final class GleapAppInfo {
    // Read once: the version cannot change while the process runs.
    private static volatile JSONObject cached;
    private static volatile JSONObject testOverride;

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

    /** The version and build of a package; versionCodeMajor counts from Android 9 on. */
    @NonNull
    static JSONObject of(@Nullable PackageInfo info) {
        if (info == null) {
            return new JSONObject();
        }
        long build = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
        return of(info.versionName, build > 0 ? Long.toString(build) : null);
    }

    /**
     * The running app's version and build. Read from the package itself: session start runs before
     * the SDK's own device data is collected.
     */
    @NonNull
    static JSONObject current() {
        JSONObject override = testOverride;
        if (override != null) {
            return copyOf(override);
        }
        JSONObject known = cached;
        if (known == null) {
            known = read();
            if (known.length() > 0) {
                cached = known;
            }
        }
        return copyOf(known);
    }

    /** Unit tests run without a package manager; null for both values reads the package again. */
    static void setForTesting(@Nullable String version, @Nullable String build) {
        testOverride = version == null && build == null ? null : of(version, build);
    }

    @NonNull
    private static JSONObject read() {
        Application app = GleapInitializer.getApplication();
        if (app == null) {
            return new JSONObject();
        }
        try {
            PackageManager packageManager = app.getPackageManager();
            if (packageManager == null) {
                return new JSONObject();
            }
            return of(packageManager.getPackageInfo(app.getPackageName(), 0));
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            GleapLog.w("Could not read the app version", e);
            return new JSONObject();
        }
    }

    @NonNull
    private static JSONObject copyOf(@NonNull JSONObject source) {
        return of(source.optString("version", null), source.optString("build", null));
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
