package com.termux.plus;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-place GitHub release updater. Android enforces package name and signing
 * certificate equality when the installer applies the update; user data stays
 * in the existing app sandbox.
 *
 * <p>All network and file work runs on a background thread; listener callbacks always arrive
 * on the main thread and exactly one terminal callback ({@link Listener#onUpToDate},
 * {@link Listener#onError} or {@link Listener#onReadyToInstall}) is delivered per run so the
 * UI can always re-enable its button.</p>
 */
public final class PlusUpdater {
    public interface Listener {
        void onStatus(String message, int percent);
        void onUpToDate(String message);
        void onError(String message);
        void onReadyToInstall();
    }

    private static final String API =
        "https://api.github.com/repos/SPFT-section/TermuxPlus/releases/latest";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TermuxPlusUpdater");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private PlusUpdater() { }

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static void checkAndDownload(Context context, Listener listener) {
        final Context app = context.getApplicationContext();
        final boolean thai = PlusLocale.isThai(context);
        final Handler main = new Handler(Looper.getMainLooper());
        if (!RUNNING.compareAndSet(false, true)) {
            main.post(() -> listener.onError(thai ? "กำลังอัปเดตอยู่แล้ว" : "An update is already in progress"));
            return;
        }
        EXECUTOR.execute(() -> {
            File apk = new File(app.getCacheDir(), "termuxplus-update.apk");
            try {
                main.post(() -> listener.onStatus(thai ? "กำลังตรวจสอบเวอร์ชัน..." : "Checking for updates...", 0));
                JSONObject release = fetchLatestRelease();

                String latestTag = release.optString("tag_name", "");
                String currentVersion = app.getPackageManager()
                    .getPackageInfo(app.getPackageName(), 0).versionName;
                if (!isNewer(latestTag, currentVersion)) {
                    final String msg = (thai ? "ใช้งานเวอร์ชันล่าสุดแล้ว (" : "You are on the latest version (")
                        + currentVersion + ")";
                    main.post(() -> listener.onUpToDate(msg));
                    return;
                }

                String downloadUrl = null;
                String assetName = null;
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.optString("name", "");
                        String lower = name.toLowerCase();
                        if (lower.endsWith(".apk") && lower.contains("arm64")) {
                            downloadUrl = asset.optString("browser_download_url", "");
                            assetName = name;
                            break;
                        }
                    }
                }
                if (downloadUrl == null || downloadUrl.isEmpty()) {
                    throw new IOException(thai ? "ไม่พบไฟล์ APK arm64 ใน GitHub Release ล่าสุด"
                        : "No arm64 APK found in the latest GitHub release");
                }
                final String selectedAssetName = assetName;

                download(downloadUrl, apk, thai, (progress) -> main.post(() -> listener.onStatus(
                    (thai ? "กำลังดาวน์โหลด " : "Downloading ") + selectedAssetName
                        + (progress >= 0 ? " · " + progress + "%" : ""), progress)));

                main.post(() -> listener.onStatus(
                    (thai ? "ดาวน์โหลดเสร็จ · กำลังเตรียมติดตั้ง (" : "Download finished · preparing install (")
                        + selectedAssetName + ")", 100));
                // Copy into the PackageInstaller session on this background thread.
                install(app, apk, thai);
                main.post(listener::onReadyToInstall);
            } catch (Exception e) {
                apk.delete();
                final String message = describe(e, thai);
                main.post(() -> listener.onError(message));
            } finally {
                RUNNING.set(false);
            }
        });
    }

    private interface Progress {
        void onProgress(int percent);
    }

    private static JSONObject fetchLatestRelease() throws Exception {
        HttpURLConnection api = (HttpURLConnection) new URL(API).openConnection();
        try {
            api.setConnectTimeout(15000);
            api.setReadTimeout(20000);
            api.setRequestProperty("Accept", "application/vnd.github+json");
            api.setRequestProperty("User-Agent", "TermuxPlus-Updater");
            int code = api.getResponseCode();
            if (code == 404) throw new IOException("ยังไม่มี GitHub Release / No GitHub release published yet");
            if (code == 403 || code == 429) {
                throw new IOException("GitHub จำกัดจำนวนคำขอ ลองใหม่ภายหลัง / GitHub rate limit reached, try again later");
            }
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
            try (InputStream in = api.getInputStream()) {
                return new JSONObject(new String(readAll(in), java.nio.charset.StandardCharsets.UTF_8));
            }
        } finally {
            api.disconnect();
        }
    }

    private static void download(String url, File target, boolean thai, Progress progress) throws Exception {
        if (target.exists() && !target.delete()) {
            throw new IOException(thai ? "ลบไฟล์อัปเดตเก่าไม่ได้" : "Cannot remove the old update file");
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "TermuxPlus-Updater");
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
            final long total = conn.getContentLength();
            long done = 0;
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                int last = -2;
                while ((n = in.read(buffer)) != -1) {
                    out.write(buffer, 0, n);
                    done += n;
                    int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
                    if (pct != last) {
                        last = pct;
                        progress.onProgress(pct);
                    }
                }
                out.getFD().sync();
            }
            // A truncated download would make PackageInstaller fail with a confusing error.
            if (total > 0 && done != total) {
                throw new IOException(thai ? "ดาวน์โหลดไม่สมบูรณ์ (" + done + "/" + total + " ไบต์)"
                    : "Incomplete download (" + done + "/" + total + " bytes)");
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void install(Context context, File apk, boolean thai) throws Exception {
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
                 OutputStream out = session.openWrite("termuxplus.apk", 0, apk.length())) {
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
        } catch (Exception e) {
            if (session != null) {
                try { session.abandon(); } catch (Exception ignored) { }
                try { session.close(); } catch (Exception ignored) { }
            }
            apk.delete();
            throw new IOException((thai ? "ติดตั้งอัปเดตไม่ได้: " : "Could not install the update: ")
                + (e.getMessage() == null ? e.toString() : e.getMessage()), e);
        }
    }

    private static String describe(Exception e, boolean thai) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException
            || e instanceof java.net.ConnectException) {
            return thai ? "เชื่อมต่ออินเทอร์เน็ตไม่ได้ ตรวจสอบเครือข่ายแล้วลองใหม่"
                : "No internet connection. Check your network and try again.";
        }
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    /** Compares dotted versions; a suffix such as "-rc1" is ignored, "v" prefix is optional. */
    static boolean isNewer(String remote, String local) {
        try {
            int[] a = parseVersion(remote);
            int[] b = parseVersion(local);
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                int x = i < a.length ? a[i] : 0;
                int y = i < b.length ? b[i] : 0;
                if (x != y) return x > y;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private static int[] parseVersion(String v) {
        String core = v.trim().replaceFirst("^[vV]", "").split("[-+]")[0];
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = Integer.parseInt(parts[i].trim());
        return out;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) out.write(b, 0, n);
        return out.toByteArray();
    }
}
