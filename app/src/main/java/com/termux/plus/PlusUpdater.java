package com.termux.plus;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * In-place GitHub release updater. Android enforces package name and signing
 * certificate equality when the installer applies the update; user data stays
 * in the existing app sandbox.
 */
public final class PlusUpdater {
    public interface Listener {
        void onStatus(String message, int percent);
        void onError(String message);
        void onReadyToInstall();
    }

    private static final String API =
        "https://api.github.com/repos/SPFT-section/TermuxPlus/releases/latest";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private PlusUpdater() { }

    public static void checkAndDownload(Context context, Listener listener) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        EXECUTOR.execute(() -> {
            File apk = null;
            try {
                main.post(() -> listener.onStatus("กำลังตรวจสอบเวอร์ชัน...", 0));
                HttpURLConnection api = (HttpURLConnection) new URL(API).openConnection();
                api.setConnectTimeout(15000);
                api.setReadTimeout(20000);
                api.setRequestProperty("Accept", "application/vnd.github+json");
                api.setRequestProperty("User-Agent", "TermuxPlus-Updater");
                JSONObject release;
                try (InputStream in = api.getInputStream()) {
                    byte[] data = readAll(in);
                    release = new JSONObject(new String(data, java.nio.charset.StandardCharsets.UTF_8));
                } finally { api.disconnect(); }

                String latestTag = release.optString("tag_name", "");
                String currentVersion = app.getPackageManager()
                    .getPackageInfo(app.getPackageName(), 0).versionName;
                if (!isNewer(latestTag, currentVersion)) {
                    String currentMessage = "ใช้งานเวอร์ชันล่าสุดแล้ว (" + currentVersion + ")";
                    main.post(() -> listener.onStatus(currentMessage, 100));
                    return;
                }

                JSONArray assets = release.optJSONArray("assets");
                String downloadUrl = null;
                String assetName = null;
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.optString("name", "");
                        if (name.toLowerCase().endsWith(".apk") && name.toLowerCase().contains("arm64")) {
                            downloadUrl = asset.optString("browser_download_url", null);
                            assetName = name;
                            break;
                        }
                    }
                }
                if (downloadUrl == null) throw new Exception("ไม่พบไฟล์ APK arm64 ใน GitHub Release ล่าสุด");
                final String selectedAssetName = assetName;

                apk = new File(app.getCacheDir(), "termuxplus-update.apk");
                HttpURLConnection conn = (HttpURLConnection) new URL(downloadUrl).openConnection();
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                long total = conn.getContentLength();
                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream out = new FileOutputStream(apk)) {
                    byte[] buffer = new byte[64 * 1024];
                    long done = 0;
                    int n;
                    int last = -1;
                    while ((n = in.read(buffer)) != -1) {
                        out.write(buffer, 0, n);
                        done += n;
                        int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
                        if (pct != last) {
                            last = pct;
                            final int progress = pct;
                            main.post(() -> listener.onStatus(
                                "กำลังดาวน์โหลด " + selectedAssetName + (progress >= 0 ? " · " + progress + "%" : ""), progress));
                        }
                    }
                    out.getFD().sync();
                } finally { conn.disconnect(); }

                final File ready = apk;
                final String readyName = selectedAssetName;
                main.post(() -> {
                    listener.onStatus("ดาวน์โหลดเสร็จ · พร้อมติดตั้ง (" + readyName + ")", 100);
                    install(app, ready, listener);
                });
            } catch (Exception e) {
                if (apk != null) apk.delete();
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                main.post(() -> listener.onError(message));
            }
        });
    }

    private static void install(Context context, File apk, Listener listener) {
        PackageInstaller.Session session = null;
        try {
            PackageInstaller installer = context.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(context.getPackageName());
            int id = installer.createSession(params);
            session = installer.openSession(id);

            // The write stream must be closed BEFORE commit(); committing while it is still open
            // fails with "Files still open".
            try (InputStream in = new FileInputStream(apk);
                 java.io.OutputStream out = session.openWrite("termuxplus.apk", 0, apk.length())) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                session.fsync(out);
            }

            Intent callback = new Intent(context, PlusInstallResultReceiver.class);
            callback.setAction(context.getPackageName() + ".UPDATE_RESULT");
            PendingIntent pending = PendingIntent.getBroadcast(context, id, callback,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            session.commit(pending.getIntentSender());
            session.close();
            session = null;
            apk.delete();
            listener.onReadyToInstall();
        } catch (Exception e) {
            if (session != null) {
                try { session.abandon(); } catch (Exception ignored) { }
                try { session.close(); } catch (Exception ignored) { }
            }
            listener.onError("ติดตั้งอัปเดตไม่ได้: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    private static boolean isNewer(String remote, String local) {
        try {
            String[] a = remote.replaceFirst("^[vV]", "").split("[.+-]");
            String[] b = local.replaceFirst("^[vV]", "").split("[.+-]");
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                int x = i < a.length ? Integer.parseInt(a[i]) : 0;
                int y = i < b.length ? Integer.parseInt(b[i]) : 0;
                if (x != y) return x > y;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) out.write(b, 0, n);
        return out.toByteArray();
    }
}
