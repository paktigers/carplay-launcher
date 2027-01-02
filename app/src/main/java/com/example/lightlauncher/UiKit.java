package com.example.lightlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;

/** Small drawing helpers. Everything is drawn in code: no image resources, no libraries. */
final class UiKit {

    static final int PIN = 0;
    static final int NOTE = 1;
    static final int REFRESH = 2;
    static final int GEAR = 3;
    static final int GRID = 4;
    static final int HOME = 5;
    static final int PLAY = 6;
    static final int PAUSE = 7;
    static final int NEXT = 8;
    static final int PREV = 9;
    static final int LOCATE = 10;
    static final int NAV = 11;
    static final int SPARK = 12;
    static final int DOTS = 13;
    static final int PLUS = 14;
    static final int LAYERS = 15;
    static final int ARROW = 16;
    static final int TURNL = 17;
    static final int UTURN = 18;
    static final int RBOUT = 19;
    static final int MINUS = 20;

    static final String[] THEME_NAMES = {"Aurora", "Midnight", "Ocean", "Sunset", "Waves", "Dusk"};

    /** base1, base2, glow1, glow2, glow3 */
    private static final int[][] THEMES = {
            {0xFF070B1A, 0xFF16103A, 0x663B82F6, 0x669B5CF6, 0x3322D3EE},
            {0xFF050506, 0xFF14161C, 0x55334155, 0x44475569, 0x331E293B},
            {0xFF021B2B, 0xFF06384F, 0x660EA5E9, 0x6014B8A6, 0x3A22D3EE},
            {0xFF1A0B2E, 0xFF3B1141, 0x55F97316, 0x66EC4899, 0x30FBBF24}
    };

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);

    private UiKit() {
    }

    private static void reset() {
        P.reset();
        P.setAntiAlias(true);
    }

    /** Low-resolution, soft wallpaper. It is stretched to the screen, so it costs almost no RAM. */
    static Bitmap wallpaper(int theme) {
        if (theme == 4) {
            return waves(0xFF0B1B3A, 0xFF1E3A8A, 0xFF38BDF8);
        }
        if (theme >= 5) {
            return waves(0xFF2A0B3A, 0xFF7C1D6F, 0xFFFB923C);
        }
        int[] t = THEMES[Math.max(0, Math.min(THEMES.length - 1, theme))];
        int w = 384;
        int h = 216;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, t[0], t[1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        glow(c, p, w * 0.12f, h * 0.05f, w * 0.55f, t[2]);
        glow(c, p, w * 0.92f, h * 0.95f, w * 0.60f, t[3]);
        glow(c, p, w * 0.75f, h * 0.10f, w * 0.35f, t[4]);
        return b;
    }

    /** Flowing ribbons, similar to the wallpapers on a car display. */
    private static Bitmap waves(int base1, int base2, int accent) {
        int w = 384;
        int h = 216;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, base1, base2, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        for (int i = 0; i < 4; i++) {
            Path path = new Path();
            float y0 = h * (0.15f + 0.17f * i);
            path.moveTo(0, y0);
            path.cubicTo(w * 0.30f, y0 - h * 0.35f, w * 0.60f, y0 + h * 0.55f, w, y0 - h * 0.10f);
            path.lineTo(w, h);
            path.lineTo(0, h);
            path.close();
            int a = 0x18 + 0x10 * i;
            p.setShader(new LinearGradient(0, 0, w, h,
                    (a << 24) | (accent & 0x00FFFFFF), ((a / 2) << 24) | 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
        }
        return b;
    }

    /** Manoeuvre arrow for the navigation box, from an OSRM manoeuvre type and modifier. */
    static Bitmap maneuverBitmap(String type, String mod, int size, int color) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float cx = size / 2f;
        float s = size * 0.86f;
        String t = type == null ? "" : type;
        String m = mod == null ? "" : mod;
        c.save();
        if (t.equals("arrive")) {
            drawGlyph(c, PIN, cx, cx, s, color, 0xFF2563EB);
        } else if (t.contains("roundabout") || t.contains("rotary")) {
            drawGlyph(c, RBOUT, cx, cx, s, color, 0x00000000);
        } else if (m.equals("uturn")) {
            drawGlyph(c, UTURN, cx, cx, s, color, 0x00000000);
        } else if (m.equals("left") || m.equals("sharp left")) {
            drawGlyph(c, TURNL, cx, cx, s, color, 0x00000000);
        } else if (m.equals("right") || m.equals("sharp right")) {
            c.scale(-1f, 1f, cx, cx);
            drawGlyph(c, TURNL, cx, cx, s, color, 0x00000000);
        } else if (m.equals("slight left")) {
            c.rotate(-40f, cx, cx);
            drawGlyph(c, ARROW, cx, cx, s, color, 0x00000000);
        } else if (m.equals("slight right")) {
            c.rotate(40f, cx, cx);
            drawGlyph(c, ARROW, cx, cx, s, color, 0x00000000);
        } else {
            drawGlyph(c, ARROW, cx, cx, s, color, 0x00000000);
        }
        c.restore();
        return b;
    }

    /** A glyph on a transparent background. */
    static Bitmap glyphOnly(int kind, int size, int color) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        drawGlyph(c, kind, size / 2f, size / 2f, size * 0.8f, color, 0x00000000);
        return b;
    }

    private static void glow(Canvas c, Paint p, float x, float y, float r, int col) {
        p.setShader(new RadialGradient(x, y, r, col, col & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    /** Translucent "glass" panel. */
    static GradientDrawable glass(float radiusPx, float d) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x26FFFFFF);
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(d)), 0x2AFFFFFF);
        return g;
    }

    /** Light frosted panel (widgets over the map). */
    static GradientDrawable frost(float radiusPx, float d) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xD6E4ECF8);
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(d)), 0x66FFFFFF);
        return g;
    }

    static GradientDrawable frostOval(float d) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xE6E4ECF8);
        g.setStroke(Math.max(1, Math.round(d)), 0x66FFFFFF);
        return g;
    }

    /** Dark translucent side rail. */
    static GradientDrawable rail(float radiusPx, float d) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x8C0E1220);
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(d)), 0x22FFFFFF);
        return g;
    }

    /** Dark, nearly opaque panel (used over the map). */
    static GradientDrawable dark(float radiusPx, float d) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xE60F172A);
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(d)), 0x33FFFFFF);
        return g;
    }

    static GradientDrawable gradient(int c1, int c2, float radiusPx, float d) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(d)), 0x30FFFFFF);
        return g;
    }

    /** A rounded gradient tile with a glyph in the middle (placeholder art, fallback arrows). */
    static Bitmap tile(int kind, int size, int c1, int c2) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, size, size, c1, c2, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, size, size), size * 0.2f, size * 0.2f, p);
        drawGlyph(c, kind, size / 2f, size / 2f, size * 0.55f, 0xFFFFFFFF, c1);
        return b;
    }

    /** Scales a bitmap to a square and rounds its corners. */
    static Bitmap roundBitmap(Bitmap src, int size, float radius) {
        Bitmap scaled = Bitmap.createScaledBitmap(src, size, size, true);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, size, size), radius, radius, p);
        return out;
    }

    /** Simple vector glyphs, drawn with canvas primitives. s = glyph size in px. */
    static void drawGlyph(Canvas c, int kind, float cx, float cy, float s, int color, int hole) {
        reset();
        P.setColor(color);
        switch (kind) {
            case PIN: {
                float r = s * 0.32f;
                float py = cy - s * 0.12f;
                c.drawCircle(cx, py, r, P);
                Path t = new Path();
                t.moveTo(cx - r * 0.85f, py + r * 0.5f);
                t.lineTo(cx, cy + s * 0.46f);
                t.lineTo(cx + r * 0.85f, py + r * 0.5f);
                t.close();
                c.drawPath(t, P);
                P.setColor(hole);
                c.drawCircle(cx, py, r * 0.42f, P);
                break;
            }
            case NOTE: {
                c.drawOval(new RectF(cx - s * 0.34f, cy + s * 0.10f, cx + s * 0.10f, cy + s * 0.42f), P);
                c.drawRect(cx, cy - s * 0.40f, cx + s * 0.10f, cy + s * 0.26f, P);
                Path f = new Path();
                f.moveTo(cx + s * 0.10f, cy - s * 0.40f);
                f.quadTo(cx + s * 0.42f, cy - s * 0.28f, cx + s * 0.34f, cy + s * 0.04f);
                f.quadTo(cx + s * 0.30f, cy - s * 0.18f, cx + s * 0.10f, cy - s * 0.16f);
                f.close();
                c.drawPath(f, P);
                break;
            }
            case REFRESH: {
                float r = s * 0.34f;
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.11f);
                P.setStrokeCap(Paint.Cap.ROUND);
                c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -60f, 270f, false, P);
                double a = Math.toRadians(210);
                float ex = cx + (float) (r * Math.cos(a));
                float ey = cy + (float) (r * Math.sin(a));
                float tx = -(float) Math.sin(a);
                float ty = (float) Math.cos(a);
                float nx = (float) Math.cos(a);
                float ny = (float) Math.sin(a);
                float hl = s * 0.20f;
                float hw = s * 0.16f;
                P.setStyle(Paint.Style.FILL);
                Path h = new Path();
                h.moveTo(ex + tx * hl, ey + ty * hl);
                h.lineTo(ex + nx * hw, ey + ny * hw);
                h.lineTo(ex - nx * hw, ey - ny * hw);
                h.close();
                c.drawPath(h, P);
                break;
            }
            case GEAR: {
                float ring = s * 0.25f;
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.14f);
                c.drawCircle(cx, cy, ring, P);
                P.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 8; i++) {
                    c.save();
                    c.rotate(i * 45f, cx, cy);
                    c.drawRoundRect(new RectF(cx - s * 0.075f, cy - s * 0.44f, cx + s * 0.075f, cy - s * 0.26f),
                            s * 0.03f, s * 0.03f, P);
                    c.restore();
                }
                break;
            }
            case GRID: {
                float q = s * 0.36f;
                float g = s * 0.10f;
                float x0 = cx - g / 2f - q;
                float x1 = cx + g / 2f;
                float y0 = cy - g / 2f - q;
                float y1 = cy + g / 2f;
                float rr = s * 0.08f;
                c.drawRoundRect(new RectF(x0, y0, x0 + q, y0 + q), rr, rr, P);
                c.drawRoundRect(new RectF(x1, y0, x1 + q, y0 + q), rr, rr, P);
                c.drawRoundRect(new RectF(x0, y1, x0 + q, y1 + q), rr, rr, P);
                c.drawRoundRect(new RectF(x1, y1, x1 + q, y1 + q), rr, rr, P);
                break;
            }
            case HOME: {
                Path roof = new Path();
                roof.moveTo(cx - s * 0.46f, cy - s * 0.02f);
                roof.lineTo(cx, cy - s * 0.44f);
                roof.lineTo(cx + s * 0.46f, cy - s * 0.02f);
                roof.close();
                c.drawPath(roof, P);
                c.drawRect(cx - s * 0.32f, cy - s * 0.04f, cx + s * 0.32f, cy + s * 0.38f, P);
                P.setColor(hole);
                c.drawRect(cx - s * 0.08f, cy + s * 0.12f, cx + s * 0.08f, cy + s * 0.38f, P);
                break;
            }
            case PLAY: {
                Path t = new Path();
                t.moveTo(cx - s * 0.20f, cy - s * 0.32f);
                t.lineTo(cx - s * 0.20f, cy + s * 0.32f);
                t.lineTo(cx + s * 0.34f, cy);
                t.close();
                c.drawPath(t, P);
                break;
            }
            case PAUSE: {
                c.drawRoundRect(new RectF(cx - s * 0.28f, cy - s * 0.32f, cx - s * 0.06f, cy + s * 0.32f),
                        s * 0.04f, s * 0.04f, P);
                c.drawRoundRect(new RectF(cx + s * 0.06f, cy - s * 0.32f, cx + s * 0.28f, cy + s * 0.32f),
                        s * 0.04f, s * 0.04f, P);
                break;
            }
            case NEXT: {
                Path t = new Path();
                t.moveTo(cx - s * 0.32f, cy - s * 0.28f);
                t.lineTo(cx - s * 0.32f, cy + s * 0.28f);
                t.lineTo(cx + s * 0.16f, cy);
                t.close();
                c.drawPath(t, P);
                c.drawRect(cx + s * 0.20f, cy - s * 0.28f, cx + s * 0.32f, cy + s * 0.28f, P);
                break;
            }
            case PREV: {
                Path t = new Path();
                t.moveTo(cx + s * 0.32f, cy - s * 0.28f);
                t.lineTo(cx + s * 0.32f, cy + s * 0.28f);
                t.lineTo(cx - s * 0.16f, cy);
                t.close();
                c.drawPath(t, P);
                c.drawRect(cx - s * 0.32f, cy - s * 0.28f, cx - s * 0.20f, cy + s * 0.28f, P);
                break;
            }
            case LOCATE: {
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.09f);
                P.setStrokeCap(Paint.Cap.ROUND);
                c.drawCircle(cx, cy, s * 0.26f, P);
                c.drawLine(cx, cy - s * 0.44f, cx, cy - s * 0.32f, P);
                c.drawLine(cx, cy + s * 0.32f, cx, cy + s * 0.44f, P);
                c.drawLine(cx - s * 0.44f, cy, cx - s * 0.32f, cy, P);
                c.drawLine(cx + s * 0.32f, cy, cx + s * 0.44f, cy, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, s * 0.10f, P);
                break;
            }
            case SPARK: {
                Path t = new Path();
                t.moveTo(cx, cy - s * 0.46f);
                t.quadTo(cx + s * 0.05f, cy - s * 0.05f, cx + s * 0.46f, cy);
                t.quadTo(cx + s * 0.05f, cy + s * 0.05f, cx, cy + s * 0.46f);
                t.quadTo(cx - s * 0.05f, cy + s * 0.05f, cx - s * 0.46f, cy);
                t.quadTo(cx - s * 0.05f, cy - s * 0.05f, cx, cy - s * 0.46f);
                t.close();
                c.drawPath(t, P);
                break;
            }
            case ARROW: {
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.14f);
                P.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(cx, cy + s * 0.42f, cx, cy - s * 0.08f, P);
                P.setStyle(Paint.Style.FILL);
                Path h = new Path();
                h.moveTo(cx, cy - s * 0.46f);
                h.lineTo(cx + s * 0.30f, cy - s * 0.06f);
                h.lineTo(cx - s * 0.30f, cy - s * 0.06f);
                h.close();
                c.drawPath(h, P);
                break;
            }
            case TURNL: {
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.14f);
                P.setStrokeCap(Paint.Cap.ROUND);
                P.setStrokeJoin(Paint.Join.ROUND);
                Path l = new Path();
                l.moveTo(cx + s * 0.14f, cy + s * 0.44f);
                l.lineTo(cx + s * 0.14f, cy - s * 0.04f);
                l.lineTo(cx - s * 0.12f, cy - s * 0.04f);
                c.drawPath(l, P);
                P.setStyle(Paint.Style.FILL);
                Path h = new Path();
                h.moveTo(cx - s * 0.44f, cy - s * 0.04f);
                h.lineTo(cx - s * 0.10f, cy - s * 0.30f);
                h.lineTo(cx - s * 0.10f, cy + s * 0.22f);
                h.close();
                c.drawPath(h, P);
                break;
            }
            case UTURN: {
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.14f);
                P.setStrokeCap(Paint.Cap.ROUND);
                P.setStrokeJoin(Paint.Join.ROUND);
                Path u = new Path();
                u.moveTo(cx + s * 0.18f, cy + s * 0.44f);
                u.lineTo(cx + s * 0.18f, cy - s * 0.10f);
                u.arcTo(new RectF(cx - s * 0.18f, cy - s * 0.28f, cx + s * 0.18f, cy + s * 0.08f), 0f, -180f);
                u.lineTo(cx - s * 0.18f, cy + s * 0.12f);
                c.drawPath(u, P);
                P.setStyle(Paint.Style.FILL);
                Path h = new Path();
                h.moveTo(cx - s * 0.18f, cy + s * 0.42f);
                h.lineTo(cx - s * 0.38f, cy + s * 0.10f);
                h.lineTo(cx + s * 0.02f, cy + s * 0.10f);
                h.close();
                c.drawPath(h, P);
                break;
            }
            case RBOUT: {
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.11f);
                P.setStrokeCap(Paint.Cap.ROUND);
                c.drawCircle(cx, cy + s * 0.12f, s * 0.22f, P);
                c.drawLine(cx, cy + s * 0.46f, cx, cy + s * 0.34f, P);
                c.drawLine(cx, cy - s * 0.10f, cx, cy - s * 0.26f, P);
                P.setStyle(Paint.Style.FILL);
                Path h = new Path();
                h.moveTo(cx, cy - s * 0.46f);
                h.lineTo(cx + s * 0.20f, cy - s * 0.22f);
                h.lineTo(cx - s * 0.20f, cy - s * 0.22f);
                h.close();
                c.drawPath(h, P);
                break;
            }
            case LAYERS: {
                Path top = new Path();
                top.moveTo(cx, cy - s * 0.38f);
                top.lineTo(cx + s * 0.44f, cy - s * 0.14f);
                top.lineTo(cx, cy + s * 0.10f);
                top.lineTo(cx - s * 0.44f, cy - s * 0.14f);
                top.close();
                c.drawPath(top, P);
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(s * 0.09f);
                P.setStrokeCap(Paint.Cap.ROUND);
                P.setStrokeJoin(Paint.Join.ROUND);
                Path low = new Path();
                low.moveTo(cx - s * 0.44f, cy + s * 0.12f);
                low.lineTo(cx, cy + s * 0.36f);
                low.lineTo(cx + s * 0.44f, cy + s * 0.12f);
                c.drawPath(low, P);
                break;
            }
            case MINUS: {
                c.drawRoundRect(new RectF(cx - s * 0.40f, cy - s * 0.07f, cx + s * 0.40f, cy + s * 0.07f),
                        s * 0.04f, s * 0.04f, P);
                break;
            }
            case PLUS: {
                c.drawRoundRect(new RectF(cx - s * 0.40f, cy - s * 0.07f, cx + s * 0.40f, cy + s * 0.07f),
                        s * 0.04f, s * 0.04f, P);
                c.drawRoundRect(new RectF(cx - s * 0.07f, cy - s * 0.40f, cx + s * 0.07f, cy + s * 0.40f),
                        s * 0.04f, s * 0.04f, P);
                break;
            }
            case DOTS: {
                float r = s * 0.075f;
                float g = s * 0.28f;
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        c.drawCircle(cx + i * g, cy + j * g, r, P);
                    }
                }
                break;
            }
            default: {
                Path t = new Path();
                t.moveTo(cx, cy - s * 0.44f);
                t.lineTo(cx + s * 0.32f, cy + s * 0.40f);
                t.lineTo(cx, cy + s * 0.20f);
                t.lineTo(cx - s * 0.32f, cy + s * 0.40f);
                t.close();
                c.drawPath(t, P);
                break;
            }
        }
    }

    /** A round button that shows one glyph. */
    static class GlyphButton extends View {
        private int kind;
        private int color = 0xFFFFFFFF;

        GlyphButton(Context ctx, int kind) {
            super(ctx);
            this.kind = kind;
        }

        void setColor(int c) {
            color = c;
            invalidate();
        }

        void setKind(int k) {
            if (k != kind) {
                kind = k;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()) * 0.55f;
            drawGlyph(c, kind, getWidth() / 2f, getHeight() / 2f, s, color, 0xFF1E293B);
        }
    }

    /** Page indicator dots. */
    static class Dots extends View {
        private int count = 2;
        private int sel = 0;
        private final float d;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Dots(Context ctx, float d) {
            super(ctx);
            this.d = d;
        }

        void setCount(int n) {
            count = n;
            invalidate();
        }

        void setSelectedPage(int s) {
            sel = s;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float r = 3.5f * d;
            float gap = 14 * d;
            float total = (count - 1) * gap;
            float x = getWidth() / 2f - total / 2f;
            float y = getHeight() / 2f;
            for (int i = 0; i < count; i++) {
                paint.setColor(i == sel ? 0xFFFFFFFF : 0x66FFFFFF);
                c.drawCircle(x + i * gap, y, i == sel ? r * 1.2f : r, paint);
            }
        }
    }

    /** A rounded gradient card with a decorative pattern and a glyph in the top-left corner. */
    static class FeatureCard extends FrameLayout {
        private final int kind;
        private final int hole;
        private final float d;

        FeatureCard(Context ctx, int kind, int hole, float d) {
            super(ctx);
            this.kind = kind;
            this.hole = hole;
            this.d = d;
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            c.save();
            Path clip = new Path();
            clip.addRoundRect(new RectF(0, 0, w, h), 22 * d, 22 * d, Path.Direction.CW);
            c.clipPath(clip);
            if (kind == PIN) {
                decorateMap(c, w, h);
            } else if (kind == NOTE) {
                decorateMusic(c, w, h);
            } else {
                decorateUpdate(c, w, h);
            }
            c.restore();
            drawGlyph(c, kind, 36 * d, 36 * d, 34 * d, 0xFFFFFFFF, hole);
        }

        private void decorateMap(Canvas c, float w, float h) {
            reset();
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(Math.max(1f, d));
            P.setColor(0x1AFFFFFF);
            for (int i = 1; i < 6; i++) {
                float x = w * i / 6f;
                c.drawLine(x, 0, x, h, P);
            }
            for (int j = 1; j < 4; j++) {
                float y = h * j / 4f;
                c.drawLine(0, y, w, y, P);
            }
            Path path = new Path();
            path.moveTo(w * 0.42f, h * 0.88f);
            path.cubicTo(w * 0.55f, h * 0.80f, w * 0.52f, h * 0.42f, w * 0.74f, h * 0.40f);
            path.cubicTo(w * 0.86f, h * 0.39f, w * 0.88f, h * 0.24f, w * 0.95f, h * 0.16f);
            P.setColor(0xFF5EE1FF);
            P.setStrokeWidth(5 * d);
            P.setStrokeCap(Paint.Cap.ROUND);
            P.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(path, P);
            reset();
            P.setColor(0xFFFFFFFF);
            c.drawCircle(w * 0.95f, h * 0.16f, 6 * d, P);
        }

        private void decorateMusic(Canvas c, float w, float h) {
            reset();
            P.setColor(0x33FFFFFF);
            float bw = 7 * d;
            float gap = 5 * d;
            int n = 9;
            float x0 = w - 18 * d - n * (bw + gap);
            for (int i = 0; i < n; i++) {
                float bh = (22 + 44 * Math.abs((float) Math.sin(i * 0.9f + 0.6f))) * d;
                float x = x0 + i * (bw + gap);
                c.drawRoundRect(new RectF(x, h - 16 * d - bh, x + bw, h - 16 * d), bw / 2, bw / 2, P);
            }
        }

        private void decorateUpdate(Canvas c, float w, float h) {
            reset();
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(10 * d);
            P.setColor(0x22FFFFFF);
            c.drawCircle(w - 46 * d, h - 40 * d, 44 * d, P);
            P.setColor(0x16FFFFFF);
            c.drawCircle(w - 46 * d, h - 40 * d, 70 * d, P);
        }
    }
}
