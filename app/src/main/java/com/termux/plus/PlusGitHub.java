package com.termux.plus;

import android.content.Context;
import android.util.Base64;

import com.termux.shared.termux.TermuxConstants;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ProtocolException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** GitHub REST client + action log for TermuxPlus. Token is stored only in app-private prefs. */
public final class PlusGitHub {

    public static final String API = "https://api.github.com";
    private static final String PREFS = "plus_github";
    private static final String LOG_NAME = "github_actions.log";
    private static final long LOG_MAX = 512 * 1024;
    public static final ExecutorService EXEC = Executors.newFixedThreadPool(3);

    private PlusGitHub() { }

    public static final class Res {
        public int code;
        public String body = "";
        public boolean ok() { return code >= 200 && code < 300; }
        public JSONObject obj() { try { return new JSONObject(body); } catch (Exception e) { return new JSONObject(); } }
        public JSONArray arr() { try { return new JSONArray(body); } catch (Exception e) { return new JSONArray(); } }
        public String err() {
            try { return code + " " + new JSONObject(body).optString("message", body); }
            catch (Exception e) { return code + " " + body; }
        }
    }

    // ------------------------------------------------------------------ token
    public static String token(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("token", ""); }
    public static void setToken(Context c, String t) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("token", t.trim()).apply();
        log(c, "token", t.trim().isEmpty() ? "removed" : "saved", "ok");
    }

    // ------------------------------------------------------------------ log
    private static File logFile(Context c) { return new File(c.getFilesDir(), LOG_NAME); }

    public static synchronized void log(Context c, String action, String target, String result) {
        try {
            File f = logFile(c);
            if (f.length() > LOG_MAX) f.renameTo(new File(c.getFilesDir(), LOG_NAME + ".1"));
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            fmt.setTimeZone(TimeZone.getDefault());
            try (FileWriter w = new FileWriter(f, true)) {
                w.write(fmt.format(new Date()) + " | " + action + " | " + target + " | " + result + "\n");
            }
        } catch (Exception ignored) { }
    }

    public static String readLog(Context c, int maxChars) {
        try {
            File f = logFile(c);
            if (!f.exists()) return "";
            byte[] b = readAll(new FileInputStream(f));
            String s = new String(b, StandardCharsets.UTF_8);
            return s.length() > maxChars ? s.substring(s.length() - maxChars) : s;
        } catch (Exception e) { return ""; }
    }

    public static void clearLog(Context c) { logFile(c).delete(); new File(c.getFilesDir(), LOG_NAME + ".1").delete(); }

    // ------------------------------------------------------------------ http
    static byte[] readAll(InputStream in) throws Exception {
        try (InputStream i = in) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) o.write(buf, 0, n);
            return o.toByteArray();
        }
    }

    public static Res request(Context c, String method, String path, String json) {
        Res r = new Res();
        try {
            String url = path.startsWith("http") ? path : API + (path.startsWith("/") ? path : "/" + path);
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(20000);
            h.setReadTimeout(60000);
            try { h.setRequestMethod(method); }
            catch (ProtocolException e) { h.setRequestMethod("POST"); h.setRequestProperty("X-HTTP-Method-Override", method); }
            String t = token(c);
            if (!t.isEmpty()) h.setRequestProperty("Authorization", "Bearer " + t);
            h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            h.setRequestProperty("User-Agent", "TermuxPlus");
            if (json != null) {
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = h.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
            }
            r.code = h.getResponseCode();
            InputStream in = r.code >= 400 ? h.getErrorStream() : h.getInputStream();
            if (in != null) r.body = new String(readAll(in), StandardCharsets.UTF_8);
        } catch (Exception e) {
            r.code = -1;
            r.body = e.toString();
        }
        log(c, method, path, r.code + "");
        return r;
    }

    public static Res get(Context c, String path) { return request(c, "GET", path, null); }

    /** GET all pages of a list endpoint (up to maxPages * 100 items). */
    public static JSONArray getAll(Context c, String path, int maxPages) {
        JSONArray all = new JSONArray();
        String sep = path.contains("?") ? "&" : "?";
        for (int p = 1; p <= maxPages; p++) {
            Res r = get(c, path + sep + "per_page=100&page=" + p);
            if (!r.ok()) break;
            JSONArray a = r.arr();
            for (int i = 0; i < a.length(); i++) all.put(a.opt(i));
            if (a.length() < 100) break;
        }
        return all;
    }

    /** Download url to file; follows redirects manually so Authorization never leaks to other hosts. */
    public static boolean download(Context c, String url, File out) {
        try {
            String cur = url;
            boolean first = true;
            for (int hop = 0; hop < 5; hop++) {
                HttpURLConnection h = (HttpURLConnection) new URL(cur).openConnection();
                h.setInstanceFollowRedirects(false);
                h.setConnectTimeout(20000);
                h.setReadTimeout(120000);
                h.setRequestProperty("User-Agent", "TermuxPlus");
                if (first && cur.startsWith(API)) {
                    String t = token(c);
                    if (!t.isEmpty()) h.setRequestProperty("Authorization", "Bearer " + t);
                    h.setRequestProperty("Accept", "application/vnd.github+json");
                }
                first = false;
                int code = h.getResponseCode();
                if (code >= 300 && code < 400) { cur = h.getHeaderField("Location"); continue; }
                if (code != 200) { log(c, "DOWNLOAD", url, code + ""); return false; }
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                log(c, "DOWNLOAD", url, "ok " + out.length() + "B");
                return true;
            }
        } catch (Exception e) { log(c, "DOWNLOAD", url, e.toString()); }
        return false;
    }

    // ------------------------------------------------------------------ local dirs
    public static File workDir(String repoName) {
        return new File(TermuxConstants.TERMUX_HOME_DIR_PATH + "/github/" + repoName);
    }

    /** Pull = download branch zipball and extract into ~/github/<repo>. */
    public static String pull(Context c, String fullName, String ref) {
        String name = fullName.substring(fullName.indexOf('/') + 1);
        File zip = new File(c.getCacheDir(), name + ".zip");
        String path = API + "/repos/" + fullName + "/zipball" + (ref == null || ref.isEmpty() ? "" : "/" + ref);
        if (!download(c, path, zip)) return "pull failed";
        File dest = workDir(name);
        int files = 0;
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String n = e.getName();
                int slash = n.indexOf('/');
                if (slash < 0 || e.isDirectory()) continue;
                File out = new File(dest, n.substring(slash + 1));
                if (!out.getCanonicalPath().startsWith(dest.getCanonicalPath())) continue; // zip-slip guard
                out.getParentFile().mkdirs();
                try (FileOutputStream o = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int k;
                    while ((k = z.read(buf)) > 0) o.write(buf, 0, k);
                }
                files++;
            }
        } catch (Exception ex) { log(c, "PULL", fullName, ex.toString()); return "pull failed: " + ex; }
        zip.delete();
        log(c, "PULL", fullName + "@" + ref, files + " files -> " + dest);
        return files + " files -> " + dest;
    }

    private static void collect(File dir, File root, java.util.List<File> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.getName().equals(".git")) continue;
            if (f.isDirectory()) collect(f, root, out); else out.add(f);
        }
    }

    /** Push = one commit containing all files of a local folder (Git Data API). */
    public static String push(Context c, String fullName, String branch, String message, File dir) {
        try {
            if (!dir.isDirectory()) return "not a folder: " + dir;
            Res ref = get(c, "/repos/" + fullName + "/git/ref/heads/" + branch);
            String parent = null, baseTree = null;
            if (ref.ok()) {
                parent = ref.obj().getJSONObject("object").getString("sha");
                baseTree = get(c, "/repos/" + fullName + "/git/commits/" + parent).obj().getJSONObject("tree").getString("sha");
            } else if (ref.code != 404 && ref.code != 409) return ref.err();
            java.util.List<File> files = new java.util.ArrayList<>();
            collect(dir, dir, files);
            if (files.isEmpty()) return "folder is empty";
            JSONArray tree = new JSONArray();
            String root = dir.getCanonicalPath();
            for (File f : files) {
                if (f.length() > 50L * 1024 * 1024) continue;
                String b64 = Base64.encodeToString(readAll(new FileInputStream(f)), Base64.NO_WRAP);
                Res blob = request(c, "POST", "/repos/" + fullName + "/git/blobs",
                    new JSONObject().put("content", b64).put("encoding", "base64").toString());
                if (!blob.ok()) return "blob " + f.getName() + ": " + blob.err();
                String rel = f.getCanonicalPath().substring(root.length() + 1);
                tree.put(new JSONObject().put("path", rel).put("mode", f.canExecute() ? "100755" : "100644")
                    .put("type", "blob").put("sha", blob.obj().getString("sha")));
            }
            JSONObject tb = new JSONObject().put("tree", tree);
            if (baseTree != null) tb.put("base_tree", baseTree);
            Res tr = request(c, "POST", "/repos/" + fullName + "/git/trees", tb.toString());
            if (!tr.ok()) return "tree: " + tr.err();
            JSONObject cb = new JSONObject().put("message", message).put("tree", tr.obj().getString("sha"));
            cb.put("parents", parent == null ? new JSONArray() : new JSONArray().put(parent));
            Res cm = request(c, "POST", "/repos/" + fullName + "/git/commits", cb.toString());
            if (!cm.ok()) return "commit: " + cm.err();
            String sha = cm.obj().getString("sha");
            Res up = parent == null
                ? request(c, "POST", "/repos/" + fullName + "/git/refs", new JSONObject().put("ref", "refs/heads/" + branch).put("sha", sha).toString())
                : request(c, "PATCH", "/repos/" + fullName + "/git/refs/heads/" + branch, new JSONObject().put("sha", sha).toString());
            if (!up.ok()) return "ref: " + up.err();
            log(c, "PUSH", fullName + "@" + branch, sha.substring(0, 7) + " " + files.size() + " files");
            return "pushed " + sha.substring(0, 7) + " (" + files.size() + " files)";
        } catch (Exception e) {
            log(c, "PUSH", fullName, e.toString());
            return "push failed: " + e;
        }
    }

    public static String short7(String s) { return s == null || s.length() < 7 ? String.valueOf(s) : s.substring(0, 7); }
}
