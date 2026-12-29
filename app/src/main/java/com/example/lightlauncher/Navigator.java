package com.example.lightlauncher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turn-by-turn guidance engine (pure Java, no Android classes).
 * It follows a route (polyline + steps) and, for each GPS fix, works out the next manoeuvre,
 * the distance to it, the remaining distance/time, whether the driver left the route, and what to say.
 */
final class Navigator {

    static class Step {
        String type = "";
        String modifier = "";
        String name = "";
        int exit = 0;
        double distance;
        double duration;
        double startCum;
    }

    static class Route {
        double[] lat;
        double[] lon;
        double[] cum;
        final List<Step> steps = new ArrayList<>();
        double distance;
        double duration;
        double destLat;
        double destLon;
    }

    static class Guidance {
        boolean arrived;
        boolean offRoute;
        double toManeuver;
        double remaining;
        double remainingSec;
        String instruction = "";
        String type = "";
        String modifier = "";
        String speak;
    }

    private final Route route;
    private int seg = 0;
    private int offCount = 0;
    private int lastStep = -1;
    private int spokenStage = 0;
    private boolean arrivedSpoken = false;

    Navigator(Route route) {
        this.route = route;
    }

    Route route() {
        return route;
    }

    /** Call once after filling lat, lon and steps: computes cumulative distances. */
    static void finish(Route r) {
        int n = r.lat.length;
        r.cum = new double[n];
        for (int i = 1; i < n; i++) {
            r.cum[i] = r.cum[i - 1] + dist(r.lat[i - 1], r.lon[i - 1], r.lat[i], r.lon[i]);
        }
        double acc = 0;
        for (Step s : r.steps) {
            s.startCum = acc;
            acc += s.distance;
        }
        double k = acc > 0 ? r.cum[n - 1] / acc : 1;
        for (Step s : r.steps) {
            s.startCum *= k;
        }
        if (r.distance <= 0) {
            r.distance = r.cum[n - 1];
        }
    }

    static double dist(double la1, double lo1, double la2, double lo2) {
        double r = 6371000.0;
        double p1 = Math.toRadians(la1);
        double p2 = Math.toRadians(la2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lo2 - lo1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Returns {distance to the polyline in metres, segment index, position on the segment 0..1}. */
    private double[] project(double la, double lo, int from, int to) {
        double bestD = Double.MAX_VALUE;
        int bestI = Math.max(0, from);
        double bestT = 0;
        double cosLat = Math.cos(Math.toRadians(la));
        for (int i = Math.max(0, from); i <= to; i++) {
            double ax = (route.lon[i] - lo) * cosLat * 111320.0;
            double ay = (route.lat[i] - la) * 110574.0;
            double bx = (route.lon[i + 1] - lo) * cosLat * 111320.0;
            double by = (route.lat[i + 1] - la) * 110574.0;
            double dx = bx - ax;
            double dy = by - ay;
            double len2 = dx * dx + dy * dy;
            double t = len2 == 0 ? 0 : -(ax * dx + ay * dy) / len2;
            t = Math.max(0, Math.min(1, t));
            double px = ax + t * dx;
            double py = ay + t * dy;
            double d = Math.sqrt(px * px + py * py);
            if (d < bestD) {
                bestD = d;
                bestI = i;
                bestT = t;
            }
        }
        return new double[]{bestD, bestI, bestT};
    }

    Guidance update(double la, double lo) {
        Guidance g = new Guidance();
        int n = route.lat.length;
        if (n < 2) {
            g.arrived = true;
            return g;
        }
        int from = Math.max(0, seg - 3);
        int to = Math.max(from, Math.min(n - 2, seg + 80));
        double[] best = project(la, lo, from, to);
        if (best[0] > 150) {
            double[] all = project(la, lo, 0, n - 2);
            if (all[0] < best[0]) {
                best = all;
            }
        }
        seg = (int) best[1];
        double progress = route.cum[seg] + best[2] * (route.cum[seg + 1] - route.cum[seg]);
        offCount = best[0] > 60 ? offCount + 1 : 0;
        g.offRoute = offCount >= 3;

        double total = route.cum[n - 1];
        g.remaining = Math.max(0, total - progress);
        g.remainingSec = route.duration * (total > 0 ? g.remaining / total : 0);

        List<Step> st = route.steps;
        if (g.remaining < 25) {
            g.arrived = true;
            g.instruction = "You have arrived";
            g.type = "arrive";
            if (!arrivedSpoken) {
                arrivedSpoken = true;
                g.speak = "You have arrived";
            }
            return g;
        }
        if (st.isEmpty()) {
            g.instruction = "Continue";
            g.toManeuver = g.remaining;
            return g;
        }
        int idx = 0;
        for (int i = 0; i < st.size(); i++) {
            if (st.get(i).startCum <= progress + 1) {
                idx = i;
            } else {
                break;
            }
        }
        Step next = st.get(Math.min(idx + 1, st.size() - 1));
        g.toManeuver = Math.max(0, next.startCum - progress);
        g.instruction = instruction(next);
        g.type = next.type;
        g.modifier = next.modifier;

        if (idx != lastStep) {
            lastStep = idx;
            spokenStage = 0;
        }
        double stepLen = next.startCum - st.get(idx).startCum;
        if (spokenStage < 2 && g.toManeuver <= 120) {
            g.speak = "arrive".equals(next.type) ? "Your destination is ahead" : g.instruction;
            spokenStage = 2;
        } else if (spokenStage < 1 && g.toManeuver <= 450 && stepLen > 700) {
            if ("arrive".equals(next.type)) {
                g.speak = "Your destination is in " + spokenDistance(g.toManeuver);
            } else {
                g.speak = "In " + spokenDistance(g.toManeuver) + ", " + lowerFirst(g.instruction);
            }
            spokenStage = 1;
        }
        return g;
    }

    // ----------------------------------------------------------------- text

    static String instruction(Step s) {
        String name = s.name == null ? "" : s.name.trim();
        String onto = name.length() > 0 ? " onto " + name : "";
        String mod = s.modifier == null ? "" : s.modifier;
        String type = s.type == null ? "" : s.type;
        if (mod.equals("uturn")) {
            return "Make a U-turn" + onto;
        }
        switch (type) {
            case "arrive":
                return "You have arrived" + (mod.equals("left") || mod.equals("right") ? ", destination on the " + mod : "");
            case "depart":
                return "Head out" + onto;
            case "turn":
                return mod.length() == 0 || mod.equals("straight") ? "Continue straight" + onto : "Turn " + mod + onto;
            case "end of road":
                return "Turn " + (mod.length() == 0 ? "ahead" : mod) + " at the end of the road" + onto;
            case "new name":
                return "Continue" + onto;
            case "continue":
                return (mod.length() == 0 || mod.equals("straight") ? "Continue straight" : "Continue " + mod) + onto;
            case "merge":
                return "Merge" + (mod.length() == 0 ? "" : " " + mod) + onto;
            case "on ramp":
                return "Take the ramp" + onto;
            case "off ramp":
                return "Take the exit" + onto;
            case "fork":
                return "Keep " + (mod.contains("left") ? "left" : mod.contains("right") ? "right" : "straight") + onto;
            case "roundabout":
            case "rotary":
            case "roundabout turn":
                return s.exit > 0 ? "At the roundabout, take exit " + s.exit + onto : "Enter the roundabout" + onto;
            case "exit roundabout":
            case "exit rotary":
                return "Exit the roundabout" + onto;
            default:
                return (mod.length() == 0 ? "Continue" : "Go " + mod) + onto;
        }
    }

    private static String lowerFirst(String s) {
        return s.length() == 0 ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    static String formatDistance(double m) {
        if (m >= 1000) {
            return String.format(Locale.US, "%.1f km", m / 1000.0);
        }
        long r = m < 100 ? Math.round(m / 10.0) * 10 : Math.round(m / 50.0) * 50;
        return r + " m";
    }

    static String spokenDistance(double m) {
        if (m >= 1000) {
            return String.format(Locale.US, "%.1f kilometers", m / 1000.0);
        }
        return (Math.round(m / 50.0) * 50) + " meters";
    }
}
