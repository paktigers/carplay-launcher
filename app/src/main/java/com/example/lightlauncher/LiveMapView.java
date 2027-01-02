package com.example.lightlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A small native map: OpenStreetMap tiles (memory + disk cache), pan, pinch/double-tap zoom,
 * your live position, a route line and a destination marker. No WebView and no web page involved.
 */
final class LiveMapView extends View {

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(48);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Set<String> PENDING = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final ConcurrentHashMap<String, Long> FAILED = new ConcurrentHashMap<>();
    private static int writes = 0;

    private final float d;
    private final File tileDir;
    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector gestures;
    private final ScaleGestureDetector scaler;
    private final RectF dst = new RectF();

    private double centerLat = 30.0;
    private double centerLon = 70.0;
    private float zoom = 5f;
    private boolean follow = true;
    private boolean dark = true;
    private boolean hasMe = false;
    private double meLat;
    private double meLon;
    private float bearing = -1f;
    private double[] ru;
    private double[] rv;
    private double destU;
    private double destV;

    LiveMapView(Context ctx, float density) {
        super(ctx);
        d = density;
        tileDir = new File(ctx.getCacheDir(), "tiles");
        label.setTextSize(10 * d);
        label.setColor(0xDDFFFFFF);
        label.setShadowLayer(2 * d, 0, 0, 0xFF000000);
        gestures = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                panBy(-dx, -dy);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                zoomBy(1f);
                return true;
            }
        });
        scaler = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector sd) {
                zoomBy((float) (Math.log(sd.getScaleFactor()) / Math.log(2)));
                return true;
            }
        });
        applyStyle();
    }

    // ------------------------------------------------------------- public API

    void setDark(boolean on) {
        dark = on;
        applyStyle();
        invalidate();
    }

    void setMyLocation(double lat, double lon, float bearingDeg) {
        meLat = lat;
        meLon = lon;
        bearing = bearingDeg;
        hasMe = true;
        if (follow) {
            centerLat = lat;
            centerLon = lon;
            if (zoom < 5.5f) {
                zoom = 16f;
            }
        }
        invalidate();
    }

    void recenter() {
        follow = true;
        zoom = 16f;
        if (hasMe) {
            centerLat = meLat;
            centerLon = meLon;
        }
        invalidate();
    }

    void zoomBy(float delta) {
        zoom = Math.max(3f, Math.min(18.4f, zoom + delta));
        invalidate();
    }

    void clearRoute() {
        ru = null;
        rv = null;
        invalidate();
    }

    /** Shows a route, fits it on screen for a moment, then goes back to following you. */
    void setRoute(double[] lat, double[] lon, double destLat, double destLon) {
        int n = lat.length;
        int stride = Math.max(1, n / 1500);
        int m = (n + stride - 1) / stride + 1;
        double[] u = new double[m];
        double[] v = new double[m];
        int k = 0;
        for (int i = 0; i < n; i += stride) {
            u[k] = TileMath.unitX(lon[i]);
            v[k] = TileMath.unitY(lat[i]);
            k++;
        }
        u[k] = TileMath.unitX(lon[n - 1]);
        v[k] = TileMath.unitY(lat[n - 1]);
        k++;
        ru = Arrays.copyOf(u, k);
        rv = Arrays.copyOf(v, k);
        destU = TileMath.unitX(destLon);
        destV = TileMath.unitY(destLat);
        post(new Runnable() {
            @Override
            public void run() {
                fitRoute();
            }
        });
    }

    // ------------------------------------------------------------- internals

    private void applyStyle() {
        if (dark) {
            ColorMatrix inv = new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0});
            ColorMatrix hue = new ColorMatrix(new float[]{
                    -0.574f, 1.430f, 0.144f, 0, 0,
                    0.426f, 0.430f, 0.144f, 0, 0,
                    0.426f, 1.430f, -0.856f, 0, 0,
                    0, 0, 0, 1, 0});
            ColorMatrix dim = new ColorMatrix();
            dim.setScale(0.92f, 0.92f, 0.92f, 1f);
            inv.postConcat(hue);
            inv.postConcat(dim);
            tilePaint.setColorFilter(new ColorMatrixColorFilter(inv));
        } else {
            tilePaint.setColorFilter(null);
        }
    }

    private void fitRoute() {
        if (ru == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        double minU = 1e9;
        double maxU = -1e9;
        double minV = 1e9;
        double maxV = -1e9;
        for (int i = 0; i < ru.length; i++) {
            minU = Math.min(minU, ru[i]);
            maxU = Math.max(maxU, ru[i]);
            minV = Math.min(minV, rv[i]);
            maxV = Math.max(maxV, rv[i]);
        }
        double du = Math.max(1e-9, maxU - minU);
        double dv = Math.max(1e-9, maxV - minV);
        double zw = Math.log((getWidth() - 120) / (du * TileMath.TILE)) / Math.log(2);
        double zh = Math.log((getHeight() - 120) / (dv * TileMath.TILE)) / Math.log(2);
        zoom = (float) Math.max(3, Math.min(17, Math.min(zw, zh)));
        centerLon = TileMath.unitToLon((minU + maxU) / 2);
        centerLat = TileMath.unitToLat((minV + maxV) / 2);
        follow = false;
        invalidate();
        postDelayed(new Runnable() {
            @Override
            public void run() {
                if (ru != null) {
                    recenter();
                }
            }
        }, 3500);
    }

    private void panBy(float dx, float dy) {
        follow = false;
        double ws = TileMath.worldSize(zoom);
        double cx = TileMath.unitX(centerLon) * ws - dx;
        double cy = TileMath.unitY(centerLat) * ws - dy;
        centerLon = TileMath.unitToLon(cx / ws);
        centerLat = TileMath.unitToLat(Math.max(0.001, Math.min(0.999, cy / ws)));
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        scaler.onTouchEvent(e);
        if (!scaler.isInProgress()) {
            gestures.onTouchEvent(e);
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        c.drawColor(dark ? 0xFF111827 : 0xFFE5E7EB);

        int z = Math.max(3, Math.min(18, Math.round(zoom)));
        float scale = (float) Math.pow(2, zoom - z);
        double tileWs = TileMath.worldSize(z);
        double cx = TileMath.unitX(centerLon) * tileWs;
        double cy = TileMath.unitY(centerLat) * tileWs;
        int count = 1 << z;
        int tx0 = (int) Math.floor((cx - w / 2.0 / scale) / TileMath.TILE);
        int tx1 = (int) Math.floor((cx + w / 2.0 / scale) / TileMath.TILE);
        int ty0 = (int) Math.floor((cy - h / 2.0 / scale) / TileMath.TILE);
        int ty1 = (int) Math.floor((cy + h / 2.0 / scale) / TileMath.TILE);
        fill.setStyle(Paint.Style.FILL);
        for (int ty = ty0; ty <= ty1; ty++) {
            if (ty < 0 || ty >= count) {
                continue;
            }
            for (int tx = tx0; tx <= tx1; tx++) {
                int wx = ((tx % count) + count) % count;
                float sx = (float) (w / 2.0 + (tx * (double) TileMath.TILE - cx) * scale);
                float sy = (float) (h / 2.0 + (ty * (double) TileMath.TILE - cy) * scale);
                dst.set(sx, sy, sx + TileMath.TILE * scale + 1f, sy + TileMath.TILE * scale + 1f);
                Bitmap b = tile(z, wx, ty);
                if (b != null) {
                    c.drawBitmap(b, null, dst, tilePaint);
                } else {
                    fill.setColor(dark ? 0xFF1B2433 : 0xFFD1D5DB);
                    c.drawRect(dst, fill);
                }
            }
        }

        double ws = TileMath.worldSize(zoom);
        double cxw = TileMath.unitX(centerLon) * ws;
        double cyw = TileMath.unitY(centerLat) * ws;

        if (ru != null && ru.length > 1) {
            Path p = new Path();
            for (int i = 0; i < ru.length; i++) {
                float x = (float) (w / 2.0 + ru[i] * ws - cxw);
                float y = (float) (h / 2.0 + rv[i] * ws - cyw);
                if (i == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(11 * d);
            c.drawPath(p, line);
            line.setColor(0xFF4DA3FF);
            line.setStrokeWidth(7 * d);
            c.drawPath(p, line);
            float dx = (float) (w / 2.0 + destU * ws - cxw);
            float dy = (float) (h / 2.0 + destV * ws - cyw);
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(dx, dy, 12 * d, fill);
            fill.setColor(0xFFEF4444);
            c.drawCircle(dx, dy, 8.5f * d, fill);
        }

        if (hasMe) {
            float sx = (float) (w / 2.0 + TileMath.unitX(meLon) * ws - cxw);
            float sy = (float) (h / 2.0 + TileMath.unitY(meLat) * ws - cyw);
            fill.setColor(0x553B82F6);
            c.drawCircle(sx, sy, 22 * d, fill);
            fill.setColor(0xFFFFFFFF);
            c.drawCircle(sx, sy, 11 * d, fill);
            fill.setColor(0xFF3B82F6);
            c.drawCircle(sx, sy, 8 * d, fill);
            if (bearing >= 0) {
                c.save();
                c.rotate(bearing, sx, sy);
                Path t = new Path();
                t.moveTo(sx, sy - 24 * d);
                t.lineTo(sx - 8 * d, sy - 11 * d);
                t.lineTo(sx + 8 * d, sy - 11 * d);
                t.close();
                c.drawPath(t, fill);
                c.restore();
            }
        }
        c.drawText("\u00a9 OpenStreetMap contributors", 8 * d, h - 8 * d, label);
    }

    // ---------------------------------------------------------------- tiles

    private Bitmap tile(final int z, final int x, final int y) {
        final String key = z + "/" + x + "/" + y;
        Bitmap b = CACHE.get(key);
        if (b != null) {
            return b;
        }
        Long failedAt = FAILED.get(key);
        if (failedAt != null && System.currentTimeMillis() - failedAt < 20000L) {
            return null;
        }
        if (PENDING.add(key)) {
            POOL.execute(new Runnable() {
                @Override
                public void run() {
                    Bitmap nb = loadTile(z, x, y);
                    if (nb != null) {
                        CACHE.put(key, nb);
                        FAILED.remove(key);
                    } else {
                        FAILED.put(key, System.currentTimeMillis());
                    }
                    PENDING.remove(key);
                    postInvalidate();
                }
            });
        }
        return null;
    }

    private Bitmap loadTile(int z, int x, int y) {
        File f = new File(tileDir, z + "_" + x + "_" + y + ".png");
        try {
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < 7L * 24 * 3600 * 1000) {
                Bitmap cached = BitmapFactory.decodeFile(f.getPath());
                if (cached != null) {
                    return cached;
                }
            }
            HttpURLConnection con = (HttpURLConnection) new URL(
                    "https://tile.openstreetmap.org/" + z + "/" + x + "/" + y + ".png").openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(12000);
            con.setRequestProperty("User-Agent", "LightLauncher/1.0 (Android head unit launcher)");
            try {
                if (con.getResponseCode() != 200) {
                    return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
                }
                InputStream in = con.getInputStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                in.close();
                byte[] data = out.toByteArray();
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (b != null) {
                    tileDir.mkdirs();
                    FileOutputStream os = new FileOutputStream(f);
                    os.write(data);
                    os.close();
                    prune();
                }
                return b;
            } finally {
                con.disconnect();
            }
        } catch (Throwable t) {
            try {
                return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private void prune() {
        synchronized (CACHE) {
            writes++;
            if (writes % 100 != 0) {
                return;
            }
        }
        File[] files = tileDir.listFiles();
        if (files == null || files.length < 3000) {
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (int i = 0; i < 1000; i++) {
            files[i].delete();
        }
    }
}
