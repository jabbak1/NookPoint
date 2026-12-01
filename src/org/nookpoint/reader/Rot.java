package org.nookpoint.reader;

import android.app.Activity;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;

/**
 * Manual screen rotation (the Nook has no rotation sensor). Works like the Rotation Locker app Phoenix uses: an invisible
 * system overlay asks Android for a fixed orientation, which then applies to every app. NookPoint's own screens also
 * request it directly.
 */
class Rot {
    private static final int[] ORIENT = {1, 0, 9, 8};      // portrait, landscape, reverse portrait, reverse landscape
    private static View overlay;
    private static int overlayMode = -1;

    /** Old Android (2.1) only knows portrait and landscape. */
    static int count() { return Build.VERSION.SDK_INT >= 9 ? 4 : 2; }

    static int mode() {
        try {
            int m = Integer.parseInt(Prefs.get("rot", "0"));
            return m >= 0 && m < count() ? m : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Applies the saved orientation; does nothing until the user has chosen one. */
    static void apply(Activity a) {
        try {
            if (Prefs.get("rot", null) == null) return;
            int m = mode();
            a.setRequestedOrientation(ORIENT[m]);
            if (overlay == null || overlayMode != m) overlay(a, m);
        } catch (Throwable t) {
            Diag.e("rotation", t);
        }
    }

    private static void overlay(Context c, int m) {
        try {
            Context app = c.getApplicationContext();
            WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            if (overlay != null) {
                try { wm.removeView(overlay); } catch (Throwable t) { }
                overlay = null;
            }
            View v = new View(app);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(0, 0, WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSPARENT);
            lp.screenOrientation = ORIENT[m];
            wm.addView(v, lp);
            overlay = v;
            overlayMode = m;
        } catch (Throwable t) {
            Diag.e("rotation overlay", t);
        }
    }

    /** Next orientation; the screen turns at once. */
    static void next(Activity a) {
        Prefs.put("rot", String.valueOf((mode() + 1) % count()));
        apply(a);
    }

    static String label() {
        int m = mode();
        return T.t(m == 0 ? "Portrait" : (m == 1 ? "Landscape" : (m == 2 ? "Portrait (flipped)" : "Landscape (flipped)")));
    }
}
