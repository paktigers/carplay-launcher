package com.example.lightlauncher;

/** Web Mercator maths for slippy-map tiles (pure Java). */
final class TileMath {
    static final int TILE = 256;

    private TileMath() {
    }

    static double worldSize(double zoom) {
        return TILE * Math.pow(2, zoom);
    }

    /** Longitude to 0..1 across the world. */
    static double unitX(double lon) {
        return (lon + 180.0) / 360.0;
    }

    /** Latitude to 0..1 down the world (0 = north pole side). */
    static double unitY(double lat) {
        double s = Math.sin(Math.toRadians(lat));
        s = Math.max(-0.9999, Math.min(0.9999, s));
        return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
    }

    static double unitToLon(double u) {
        return u * 360.0 - 180.0;
    }

    static double unitToLat(double v) {
        double n = Math.PI * (1 - 2 * v);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }
}
