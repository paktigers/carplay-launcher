package com.example.lightlauncher;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

/** Latest turn-by-turn info read from the Google Maps navigation notification. */
final class NavState {
    static volatile boolean active = false;
    /** True while the launcher's own navigation is running (notification data is ignored then). */
    static volatile boolean internalActive = false;
    static volatile String title = "";
    static volatile String text = "";
    static volatile String sub = "";
    static volatile Bitmap icon = null;
    static volatile Runnable onChange = null;

    private static final Handler H = new Handler(Looper.getMainLooper());

    private NavState() {
    }

    static void set(String t, String x, String s, Bitmap i) {
        title = t;
        text = x;
        sub = s;
        icon = i;
        active = true;
        fire();
    }

    static void clear() {
        active = false;
        title = "";
        text = "";
        sub = "";
        icon = null;
        fire();
    }

    private static void fire() {
        final Runnable r = onChange;
        if (r != null) {
            H.post(r);
        }
    }
}
