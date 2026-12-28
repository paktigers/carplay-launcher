package com.example.lightlauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * Tiny horizontal pager (no AndroidX). Pages are its children; swipe right-to-left for the next page.
 * Swipes that start inside the "no-swipe" view (the map) are left to that view, except near the screen edges.
 */
final class Pager extends FrameLayout {

    interface Listener {
        void onPage(int page);
    }

    private final int slop;
    private final float edge;
    private final float minVelocity;
    private int page = 0;
    private float pos = 0f;
    private float downX;
    private float downY;
    private float startPos;
    private boolean allow;
    private boolean dragging;
    private VelocityTracker tracker;
    private View noSwipe;
    private View swipeOk;
    private Runnable sizeListener;
    private Listener listener;
    private ValueAnimator anim;

    Pager(Context ctx, float density) {
        super(ctx);
        slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        edge = 56 * density;
        minVelocity = 700 * density;
    }

    void setNoSwipe(View v) {
        noSwipe = v;
    }

    void setSwipeOk(View v) {
        swipeOk = v;
    }

    void setSizeListener(Runnable r) {
        sizeListener = r;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (sizeListener != null && w > 0 && h > 0) {
            post(sizeListener);
        }
    }

    void setListener(Listener l) {
        listener = l;
    }

    int getPage() {
        return page;
    }

    void setPage(int p, boolean animate) {
        int target = Math.max(0, Math.min(Math.max(0, getChildCount() - 1), p));
        if (anim != null) {
            anim.cancel();
        }
        if (animate) {
            animateTo(target);
        } else {
            page = target;
            apply(target);
            if (listener != null) {
                listener.onPage(page);
            }
        }
    }

    private void animateTo(int target) {
        if (anim != null) {
            anim.cancel();
        }
        page = target;
        anim = ValueAnimator.ofFloat(pos, target);
        anim.setDuration(240);
        anim.addUpdateListener(a -> apply((Float) a.getAnimatedValue()));
        anim.start();
        if (listener != null) {
            listener.onPage(page);
        }
    }

    private void apply(float p) {
        pos = p;
        int w = getWidth();
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setTranslationX((i - p) * w);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        apply(pos);
    }

    private boolean canStart(float rawX, float rawY) {
        if (noSwipe == null || noSwipe.getVisibility() != View.VISIBLE) {
            return true;
        }
        if (hit(swipeOk, rawX, rawY)) {
            return true;
        }
        if (!hit(noSwipe, rawX, rawY)) {
            return true;
        }
        int[] me = new int[2];
        getLocationOnScreen(me);
        return (rawX - me[0]) < edge || (me[0] + getWidth() - rawX) < edge;
    }

    private static boolean hit(View v, float rawX, float rawY) {
        if (v == null || v.getVisibility() != View.VISIBLE) {
            return false;
        }
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + v.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + v.getHeight();
    }

    private void onDown(MotionEvent ev) {
        downX = ev.getRawX();
        downY = ev.getRawY();
        startPos = pos;
        dragging = false;
        allow = canStart(downX, downY);
        if (tracker != null) {
            tracker.recycle();
        }
        tracker = VelocityTracker.obtain();
        tracker.addMovement(ev);
    }

    private boolean exceeded(MotionEvent ev) {
        float dx = ev.getRawX() - downX;
        float dy = ev.getRawY() - downY;
        return Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.4f;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            onDown(ev);
            return false;
        }
        if (a == MotionEvent.ACTION_MOVE) {
            if (tracker != null) {
                tracker.addMovement(ev);
            }
            if (allow && !dragging && exceeded(ev)) {
                dragging = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            }
            return dragging;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            onDown(ev);
            return true;
        }
        if (tracker == null) {
            tracker = VelocityTracker.obtain();
        }
        tracker.addMovement(ev);
        if (a == MotionEvent.ACTION_MOVE) {
            if (!dragging) {
                if (allow && exceeded(ev)) {
                    dragging = true;
                } else {
                    return true;
                }
            }
            float w = Math.max(1f, getWidth());
            float p = startPos - (ev.getRawX() - downX) / w;
            p = Math.max(0f, Math.min(getChildCount() - 1, p));
            apply(p);
            return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                tracker.computeCurrentVelocity(1000);
                float vx = tracker.getXVelocity();
                int from = Math.round(startPos);
                int target = Math.round(pos);
                if (vx < -minVelocity) {
                    target = from + 1;
                } else if (vx > minVelocity) {
                    target = from - 1;
                }
                target = Math.max(0, Math.min(getChildCount() - 1, target));
                animateTo(target);
            }
            dragging = false;
            tracker.recycle();
            tracker = null;
            return true;
        }
        return true;
    }
}
