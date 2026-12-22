package io.gleap;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The black boxes in a picture of one window: the screenshots of bug reports and the frames of
 * replays. The captures of capture requests ({@link GleapWindowCapture}) follow the same rules.
 */
final class GleapCaptureMasks {
    private GleapCaptureMasks() {
    }

    /**
     * Where the masked views ({@link Gleap#maskView}) and the sensitive fields of a window are, in
     * its pixels, or all of it with FLAG_SECURE. Main thread. Throws when that cannot be worked
     * out: the picture must not be used then.
     */
    static List<RectF> of(View root) {
        List<RectF> masks = new ArrayList<>();
        WindowManager.LayoutParams params = GleapWindowCapture.windowParams(root);
        if (params != null && (params.flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
            masks.add(new RectF(0, 0, root.getWidth(), root.getHeight()));
            return masks;
        }
        List<View> sensitive = new ArrayList<>();
        GleapWindowCapture.scan(root, GleapCapture.maskedViews(), new ArrayList<SurfaceView>(), sensitive);
        float padding = GleapWindowCapture.MASK_PADDING_DP * root.getResources().getDisplayMetrics().density;
        Rect visible = new Rect();
        for (View view : sensitive) {
            if (view.getGlobalVisibleRect(visible)) {
                RectF mask = new RectF(visible);
                mask.inset(-padding, -padding);
                masks.add(mask);
            }
        }
        return masks;
    }

    /**
     * Paints the masks on the picture.
     */
    static void draw(Canvas canvas, List<RectF> masks) {
        Paint black = new Paint();
        black.setColor(Color.BLACK);
        for (RectF mask : masks) {
            canvas.drawRect(mask, black);
        }
    }
}
