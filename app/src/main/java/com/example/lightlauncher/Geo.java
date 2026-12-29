package com.example.lightlauncher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Free OpenStreetMap services: Nominatim (search) and the public OSRM demo server (routing).
 * Both are fair-use services: light personal use only. Run these on a background thread.
 */
final class Geo {

    static class Place {
        String name;
        double lat;
        double lon;
    }

    private Geo() {
    }

    static List<Place> geocode(String query, double nearLat, double nearLon) throws Exception {
        String url = "https://nominatim.openstreetmap.org/search?format=json&limit=5&q="
                + URLEncoder.encode(query, "UTF-8")
                + String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f&bounded=0",
                nearLon - 1.5, nearLat + 1.5, nearLon + 1.5, nearLat - 1.5);
        JSONArray a = new JSONArray(get(url));
        List<Place> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Place p = new Place();
            p.name = o.optString("display_name", query);
            p.lat = Double.parseDouble(o.getString("lat"));
            p.lon = Double.parseDouble(o.getString("lon"));
            out.add(p);
        }
        return out;
    }

    static Navigator.Route route(double la1, double lo1, double la2, double lo2) throws Exception {
        String url = String.format(Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f"
                        + "?overview=full&geometries=geojson&steps=true", lo1, la1, lo2, la2);
        JSONObject o = new JSONObject(get(url));
        if (!"Ok".equals(o.optString("code"))) {
            throw new IOException("no route found");
        }
        JSONObject r0 = o.getJSONArray("routes").getJSONObject(0);
        Navigator.Route r = new Navigator.Route();
        JSONArray co = r0.getJSONObject("geometry").getJSONArray("coordinates");
        int n = co.length();
        if (n < 2) {
            throw new IOException("route too short");
        }
        r.lat = new double[n];
        r.lon = new double[n];
        for (int i = 0; i < n; i++) {
            JSONArray p = co.getJSONArray(i);
            r.lon[i] = p.getDouble(0);
            r.lat[i] = p.getDouble(1);
        }
        r.distance = r0.optDouble("distance", 0);
        r.duration = r0.optDouble("duration", 0);
        JSONArray legs = r0.getJSONArray("legs");
        for (int l = 0; l < legs.length(); l++) {
            JSONArray steps = legs.getJSONObject(l).getJSONArray("steps");
            for (int i = 0; i < steps.length(); i++) {
                JSONObject s = steps.getJSONObject(i);
                JSONObject m = s.getJSONObject("maneuver");
                Navigator.Step st = new Navigator.Step();
                st.type = m.optString("type", "");
                st.modifier = m.optString("modifier", "");
                st.exit = m.optInt("exit", 0);
                st.name = s.optString("name", "");
                st.distance = s.optDouble("distance", 0);
                st.duration = s.optDouble("duration", 0);
                r.steps.add(st);
            }
        }
        r.destLat = la2;
        r.destLon = lo2;
        Navigator.finish(r);
        return r;
    }

    private static String get(String url) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(12000);
        con.setReadTimeout(20000);
        con.setRequestProperty("User-Agent", "LightLauncher/1.0 (Android head unit launcher)");
        con.setRequestProperty("Accept", "application/json");
        try {
            int code = con.getResponseCode();
            if (code != 200) {
                throw new IOException("server returned " + code);
            }
            InputStream in = con.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            return out.toString("UTF-8");
        } finally {
            con.disconnect();
        }
    }
}
