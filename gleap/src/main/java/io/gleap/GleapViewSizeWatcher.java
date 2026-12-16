package io.gleap;

import android.view.View;

/**
 * Tells when a view changes size after it had one: a rotation or a resized window that the app
 * handles without a new activity. One view at a time; watching another one drops the first.
 */
final class GleapViewSizeWatcher {
    private View watched;
    private View.OnLayoutChangeListener listener;
    private boolean callPosted;

    /**
     * Runs {@code onResize} on the main thread after {@code view} changed size, once per burst
     * of changes, for as long as this watcher still watches that view.
     */
    void watch(final View view, final Runnable onResize) {
        stop();
        if (view == null) {
            return;
        }
        listener = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View changed, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (callPosted || !sizeChanged(right - left, bottom - top, oldRight - oldLeft, oldBottom - oldTop)) {
                    return;
                }
                callPosted = true;
                // After this layout pass: the callback may change the view tree.
                GleapMainThread.post(new Runnable() {
                    @Override
                    public void run() {
                        callPosted = false;
                        if (watched == view) {
                            onResize.run();
                        }
                    }
                });
            }
        };
        watched = view;
        view.addOnLayoutChangeListener(listener);
    }

    void stop() {
        if (watched != null && listener != null) {
            watched.removeOnLayoutChangeListener(listener);
        }
        watched = null;
        listener = null;
    }

    /**
     * Whether a layout pass changed a view's size; its first layout, from no size, is no change.
     */
    static boolean sizeChanged(int width, int height, int oldWidth, int oldHeight) {
        boolean hadSize = oldWidth > 0 && oldHeight > 0;
        return hadSize && (width != oldWidth || height != oldHeight);
    }
}
