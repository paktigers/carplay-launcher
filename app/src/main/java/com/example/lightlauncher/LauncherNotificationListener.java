package com.example.lightlauncher;

import android.app.Notification;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Optional. Once the user grants "Notification access", this lets the launcher
 * (1) read the Google Maps navigation notification to show turn-by-turn info and
 * (2) look up active media sessions to show now-playing info.
 * Nothing is stored or sent anywhere.
 */
public class LauncherNotificationListener extends NotificationListenerService {

    private static final String MAPS = "com.google.android.apps.maps";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) {
                for (StatusBarNotification sbn : all) {
                    handle(sbn);
                }
            }
        } catch (Throwable ignored) {
            // service not ready yet
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        handle(sbn);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (!NavState.internalActive && sbn != null && MAPS.equals(sbn.getPackageName())
                && looksLikeNav(sbn.getNotification())) {
            NavState.clear();
        }
    }

    private static boolean looksLikeNav(Notification n) {
        if (n == null) {
            return false;
        }
        return Notification.CATEGORY_NAVIGATION.equals(n.category)
                || (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
    }

    private void handle(StatusBarNotification sbn) {
        try {
            if (NavState.internalActive || sbn == null || !MAPS.equals(sbn.getPackageName())) {
                return;
            }
            Notification n = sbn.getNotification();
            if (!looksLikeNav(n)) {
                return;
            }
            Bundle ex = n.extras;
            String title = str(ex, Notification.EXTRA_TITLE);
            String text = str(ex, Notification.EXTRA_TEXT);
            if (text.length() == 0) {
                text = str(ex, Notification.EXTRA_BIG_TEXT);
            }
            String sub = str(ex, Notification.EXTRA_SUB_TEXT);
            if (sub.length() == 0) {
                sub = str(ex, Notification.EXTRA_INFO_TEXT);
            }
            if (title.length() == 0 && text.length() == 0) {
                title = "Navigation active";
                text = "Open Google Maps for details";
            }
            NavState.set(title, text, sub, largeIcon(n));
        } catch (Throwable ignored) {
            // never crash the listener
        }
    }

    private Bitmap largeIcon(Notification n) {
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                Icon ic = n.getLargeIcon();
                if (ic != null) {
                    Drawable dr = ic.loadDrawable(this);
                    if (dr != null) {
                        return toBitmap(dr);
                    }
                }
            }
            Object o = n.extras.get(Notification.EXTRA_LARGE_ICON);
            if (o instanceof Bitmap) {
                return (Bitmap) o;
            }
        } catch (Throwable ignored) {
            // no icon
        }
        return null;
    }

    private static Bitmap toBitmap(Drawable dr) {
        int w = Math.max(1, Math.min(256, dr.getIntrinsicWidth()));
        int h = Math.max(1, Math.min(256, dr.getIntrinsicHeight()));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        dr.setBounds(0, 0, w, h);
        dr.draw(c);
        return b;
    }

    private static String str(Bundle ex, String key) {
        if (ex == null) {
            return "";
        }
        CharSequence cs = ex.getCharSequence(key);
        return cs == null ? "" : cs.toString();
    }
}
