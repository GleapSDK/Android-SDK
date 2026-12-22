package io.gleap;

import android.graphics.Bitmap;

import androidx.annotation.Nullable;

/** Called on the main thread once an image has loaded, or with null when it could not be loaded. */
interface GleapImageLoaded {
    void invoke(@Nullable Bitmap bitmap);
}
