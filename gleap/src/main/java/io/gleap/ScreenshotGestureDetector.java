package io.gleap;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import androidx.annotation.RequiresApi;

import java.util.Locale;

class ScreenshotGestureDetector extends GleapDetector {

    public ScreenshotGestureDetector(Application application) {
        super(application);
    }

    @Override
    public void initialize() {
        resume();
    }

    @Override
    public void resume() {
        application.getContentResolver().registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, contentObserver);
    }

    @Override
    public void pause() {
        application.getContentResolver().unregisterContentObserver(contentObserver);
    }

    @Override
    public void unregister() {
        application.getContentResolver().unregisterContentObserver(contentObserver);
    }

    private void startBugReporting() {
        this.takeScreenshot();
    }

    private static final String STORAGE_PERMISSION =
            Manifest.permission.READ_EXTERNAL_STORAGE;

    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private static final String MEDIA_IMAGES_PERMISSION =
            Manifest.permission.READ_MEDIA_IMAGES;

    private static String permissions() {
        String p;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            p = MEDIA_IMAGES_PERMISSION;
        } else {
            p = STORAGE_PERMISSION;
        }
        return p;
    }

    static boolean isScreenshotMetadata(String... values) {
        if (values == null) {
            return false;
        }
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains("screenshot")) {
                return true;
            }
        }
        return false;
    }

    private final ContentObserver contentObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange, Uri uri) {
            super.onChange(selfChange, uri);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return;
            }
            if (application.checkSelfPermission(permissions()) != PackageManager.PERMISSION_GRANTED) {
                // Without the media permission the image cannot be read, so any new image counts.
                try {
                    startBugReporting();
                } catch (Exception error) {
                    GleapLog.w("Could not start the bug report for a screenshot", error);
                }
                return;
            }
            if (uri == null) {
                return;
            }
            try {
                if (!uri.toString().matches(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString() + "/[0-9]+")) {
                    return;
                }
                String[] projection = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        ? new String[]{
                        MediaStore.Images.Media.DISPLAY_NAME,
                        MediaStore.Images.Media.DATA,
                        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                        MediaStore.Images.Media.RELATIVE_PATH
                }
                        : new String[]{
                        MediaStore.Images.Media.DISPLAY_NAME,
                        MediaStore.Images.Media.DATA,
                        MediaStore.Images.Media.BUCKET_DISPLAY_NAME
                };

                Cursor cursor = null;
                try {
                    cursor = application.getContentResolver().query(uri, projection, null, null, null);
                    if (cursor != null && cursor.moveToFirst()) {
                        String displayName = columnString(cursor, MediaStore.Images.Media.DISPLAY_NAME);
                        String path = columnString(cursor, MediaStore.Images.Media.DATA);
                        String bucket = columnString(cursor, MediaStore.Images.Media.BUCKET_DISPLAY_NAME);
                        String relativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                                ? columnString(cursor, MediaStore.Images.Media.RELATIVE_PATH)
                                : null;
                        if (isScreenshotMetadata(displayName, path, bucket, relativePath)) {
                            startBugReporting();
                        }
                    }
                } finally {
                    if (cursor != null) {
                        cursor.close();
                    }
                }
            } catch (Exception error) {
                GleapLog.w("Could not check the new image for a screenshot", error);
            }
        }
    };

    private static String columnString(Cursor cursor, String column) {
        int index = cursor.getColumnIndex(column);
        return index >= 0 ? cursor.getString(index) : null;
    }
}
