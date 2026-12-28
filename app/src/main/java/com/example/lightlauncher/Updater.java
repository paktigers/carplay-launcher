package com.example.lightlauncher;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal self-updater: asks the GitHub Releases API for the latest release,
 * downloads the APK and hands it to the system PackageInstaller.
 * Android only accepts the update if it is signed with the same key as the installed app.
 */
final class Updater {

    interface ProgressListener {
        void onProgress(int percent);
    }

    static class Result {
        String error;
        boolean available;
        int latestCode;
        String latestName = "";
        String apkUrl;
        long size;
        String notes = "";
    }

    private Updater() {
    }

    /** Blocking network call - run it on a background thread. */
    static Result check(String repo, int currentCode) {
        Result r = new Result();
        HttpURLConnection con = null;
        try {
            URL url = new URL("https://api.github.com/repos/" + repo + "/releases/latest");
            con = (HttpURLConnection) url.openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            con.setRequestProperty("Accept", "application/vnd.github+json");
            con.setRequestProperty("User-Agent", "LightLauncher");
            int code = con.getResponseCode();
            if (code == 404) {
                r.error = "no release published yet";
                return r;
            }
            if (code != 200) {
                r.error = "server returned " + code;
                return r;
            }
            JSONObject o = new JSONObject(readAll(con.getInputStream()));
            String tag = o.optString("tag_name", "");
            Matcher m = Pattern.compile("(\\d+)\\D*$").matcher(tag);
            if (!m.find()) {
                r.error = "unrecognised version tag";
                return r;
            }
            r.latestCode = Integer.parseInt(m.group(1));
            r.latestName = tag.startsWith("v") ? tag.substring(1) : tag;
            r.notes = o.optString("body", "").replaceAll("[#*`>]", "");

            JSONArray assets = o.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String name = a.optString("name", "");
                    if (name.toLowerCase().endsWith(".apk")) {
                        r.apkUrl = a.optString("browser_download_url", "");
                        r.size = a.optLong("size", 0);
                        break;
                    }
                }
            }
            if (r.apkUrl == null || r.apkUrl.length() == 0) {
                r.error = "release has no APK file";
                return r;
            }
            r.available = r.latestCode > currentCode;
        } catch (Throwable t) {
            r.error = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
        return r;
    }

    /** Blocking download - run it on a background thread. */
    static File download(Context ctx, String apkUrl, ProgressListener listener) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(apkUrl).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setInstanceFollowRedirects(true);
        con.setRequestProperty("User-Agent", "LightLauncher");
        try {
            int code = con.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            long total = con.getContentLength();
            File out = new File(ctx.getCacheDir(), "update.apk");
            InputStream in = con.getInputStream();
            OutputStream os = new FileOutputStream(out);
            try {
                byte[] buf = new byte[65536];
                long done = 0;
                int lastPct = -1;
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    done += n;
                    if (total > 0 && listener != null) {
                        int pct = (int) (done * 100L / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            listener.onProgress(pct);
                        }
                    }
                }
            } finally {
                in.close();
                os.close();
            }
            return out;
        } finally {
            con.disconnect();
        }
    }

    /** Hands the APK to the system installer. The result is delivered to {@code resultAction}. */
    static void install(Context ctx, File apk, String resultAction) throws IOException {
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        try {
            OutputStream os = session.openWrite("update", 0, apk.length());
            InputStream is = new FileInputStream(apk);
            try {
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) {
                    os.write(buf, 0, n);
                }
                session.fsync(os);
            } finally {
                is.close();
                os.close();
            }
            Intent i = new Intent(resultAction);
            i.setPackage(ctx.getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(ctx, id, i, flags);
            session.commit(pi.getIntentSender());
        } finally {
            session.close();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        in.close();
        return out.toString("UTF-8");
    }
}
