package io.gleap;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONObject;

/** The app's version and build, sent with session start and identify. */
final class GleapAppInfo {
    private GleapAppInfo() {
    }

    @NonNull
    static JSONObject of(@Nullable String version, @Nullable String build) {
        throw new UnsupportedOperationException("not implemented");
    }

    @NonNull
    static JSONObject current() {
        throw new UnsupportedOperationException("not implemented");
    }

    static void setForTesting(@Nullable String version, @Nullable String build) {
        throw new UnsupportedOperationException("not implemented");
    }
}
