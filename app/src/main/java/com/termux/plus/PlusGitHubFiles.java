package com.termux.plus;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** File operations on one branch of a GitHub repo (Contents API + Git Data API). All calls block: run off the UI thread. */
public final class PlusGitHubFiles {

    private PlusGitHubFiles() { }

    public static final class Entry {
        public String name = "", path = "", type = "file";
        public long size;
        public boolean isDir() { return "dir".equals(type); }
    }

    public static final class FileData {
        public byte[] bytes = new byte[0];
        public String sha = "";
    }

    // ------------------------------------------------------------------ path helpers
    /** Normalise a repo path: forward slashes, no leading/trailing slash, no "." or ".." segments. */
    public static String clean(String p) {
        if (p == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String s : p.trim().replace('\\', '/').split("/")) {
            if (s.isEmpty() || s.equals(".") || s.equals("..")) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(s);
        }
        return sb.toString();
    }

    public static String parent(String p) {
        String c = clean(p);
        int i = c.lastIndexOf('/');
        return i < 0 ? "" : c.substring(0, i);
    }

    public static String baseName(String p) {
        if (p == null) return "";
        String s = p.replace('\\', '/');
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s.substring(s.lastIndexOf('/') + 1);
    }

    /** Heuristic: no NUL byte in the first 8 KB means text. */
    public static boolean isText(byte[] d) {
        int n = Math.min(d.length, 8192);
        for (int i = 0; i < n; i++) if (d[i] == 0) return false;
        return true;
    }

    private static String enc(String path) {
        StringBuilder sb = new StringBuilder();
        for (String s : path.split("/")) {
            if (s.isEmpty()) continue;
            if (sb.length() > 0) sb.append('/');
            try { sb.append(URLEncoder.encode(s, "UTF-8").replace("+", "%20")); }
            catch (Exception e) { sb.append(s); }
        }
        return sb.toString();
    }

    private static String q(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String contents(String repo, String path, String branch) {
        String p = enc(path);
        return "/repos/" + repo + "/contents" + (p.isEmpty() ? "" : "/" + p) + "?ref=" + q(branch);
    }

    // ------------------------------------------------------------------ read
    public static List<Entry> list(Context c, String repo, String branch, String dir) throws Exception {
        PlusGitHub.Res r = PlusGitHub.get(c, contents(repo, clean(dir), branch));
        List<Entry> out = new ArrayList<>();
        if (r.code == 404 && clean(dir).isEmpty()) return out; // empty repository
        if (!r.ok()) throw new Exception(r.err());
        JSONArray a = r.arr();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Entry e = new Entry();
            e.name = o.optString("name");
            e.path = o.optString("path");
            e.type = o.optString("type", "file");
            e.size = o.optLong("size");
            out.add(e);
        }
        Collections.sort(out, (x, y) -> {
            if (x.isDir() != y.isDir()) return x.isDir() ? -1 : 1;
            return x.name.toLowerCase(Locale.ROOT).compareTo(y.name.toLowerCase(Locale.ROOT));
        });
        return out;
    }

    public static FileData read(Context c, String repo, String branch, String path) throws Exception {
        PlusGitHub.Res r = PlusGitHub.get(c, contents(repo, clean(path), branch));
        if (!r.ok()) throw new Exception(r.err());
        JSONObject o = r.obj();
        if (!"file".equals(o.optString("type"))) throw new Exception("not a file: " + path);
        FileData f = new FileData();
        f.sha = o.optString("sha");
        String b64 = o.optString("content", "");
        if (b64.isEmpty() && o.optLong("size") > 0) {
            // Contents API omits the body above 1 MB: use the blob endpoint instead.
            PlusGitHub.Res b = PlusGitHub.get(c, "/repos/" + repo + "/git/blobs/" + f.sha);
            if (!b.ok()) throw new Exception(b.err());
            b64 = b.obj().optString("content", "");
        }
        f.bytes = Base64.decode(b64, Base64.DEFAULT);
        return f;
    }

    /** Blob sha of a file, or "" when it does not exist. */
    public static String sha(Context c, String repo, String branch, String path) throws Exception {
        PlusGitHub.Res r = PlusGitHub.get(c, contents(repo, clean(path), branch));
        if (r.code == 404) return "";
        if (!r.ok()) throw new Exception(r.err());
        return r.obj().optString("sha", "");
    }

    // ------------------------------------------------------------------ write
    /** Create or update one file as a commit. Pass the current sha to update, null/"" to create. Returns the new blob sha. */
    public static String write(Context c, String repo, String branch, String path, byte[] data, String message, String sha) throws Exception {
        String p = clean(path);
        if (p.isEmpty()) throw new Exception("empty path");
        JSONObject body = new JSONObject()
            .put("message", message == null || message.isEmpty() ? "Update " + p : message)
            .put("content", Base64.encodeToString(data, Base64.NO_WRAP))
            .put("branch", branch);
        if (sha != null && !sha.isEmpty()) body.put("sha", sha);
        PlusGitHub.Res r = PlusGitHub.request(c, "PUT", "/repos/" + repo + "/contents/" + enc(p), body.toString());
        if (!r.ok()) throw new Exception(r.err());
        PlusGitHub.log(c, "WRITE", repo + "@" + branch + ":" + p, r.code + "");
        return r.obj().optJSONObject("content") == null ? "" : r.obj().optJSONObject("content").optString("sha", "");
    }

    // ------------------------------------------------------------------ move / delete (one commit, works for files and folders)
    private static final class Blob { String path, sha, mode; }

    /** Move or rename a file or a whole folder in a single commit. Returns the short commit sha. */
    public static String move(Context c, String repo, String branch, String from, String to, String message) throws Exception {
        String f = clean(from), t = clean(to);
        if (f.isEmpty() || t.isEmpty()) throw new Exception("empty path");
        if (f.equals(t)) throw new Exception("same path");
        if (t.startsWith(f + "/")) throw new Exception("cannot move a folder into itself");
        return commitTree(c, repo, branch, f, t, message);
    }

    /** Delete a file or a whole folder in a single commit. Returns the short commit sha. */
    public static String deletePath(Context c, String repo, String branch, String path, String message) throws Exception {
        String p = clean(path);
        if (p.isEmpty()) throw new Exception("empty path");
        return commitTree(c, repo, branch, p, null, message);
    }

    private static String commitTree(Context c, String repo, String branch, String from, String to, String message) throws Exception {
        PlusGitHub.Res ref = PlusGitHub.get(c, "/repos/" + repo + "/git/ref/heads/" + q(branch).replace("%2F", "/"));
        if (!ref.ok()) throw new Exception(ref.err());
        String parent = ref.obj().getJSONObject("object").getString("sha");
        PlusGitHub.Res pc = PlusGitHub.get(c, "/repos/" + repo + "/git/commits/" + parent);
        if (!pc.ok()) throw new Exception(pc.err());
        String baseTree = pc.obj().getJSONObject("tree").getString("sha");

        PlusGitHub.Res tr = PlusGitHub.get(c, "/repos/" + repo + "/git/trees/" + baseTree + "?recursive=1");
        if (!tr.ok()) throw new Exception(tr.err());
        JSONObject trObj = tr.obj();
        if (trObj.optBoolean("truncated")) throw new Exception("repo tree too large for a bulk move/delete");

        List<Blob> hit = new ArrayList<>();
        JSONArray items = trObj.optJSONArray("tree");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.getJSONObject(i);
                String type = o.optString("type");
                String p = o.optString("path");
                if (!type.equals("blob") && !type.equals("commit")) continue; // trees are implied by their blobs
                if (p.equals(from) || p.startsWith(from + "/")) {
                    Blob b = new Blob();
                    b.path = p; b.sha = o.optString("sha"); b.mode = o.optString("mode", "100644");
                    hit.add(b);
                }
            }
        }
        if (hit.isEmpty()) throw new Exception("not found: " + from);

        JSONArray entries = new JSONArray();
        for (Blob b : hit) {
            entries.put(new JSONObject().put("path", b.path).put("mode", b.mode).put("type", "blob").put("sha", JSONObject.NULL));
            if (to != null) {
                String np = to + b.path.substring(from.length());
                entries.put(new JSONObject().put("path", np).put("mode", b.mode).put("type", "blob").put("sha", b.sha));
            }
        }
        PlusGitHub.Res nt = PlusGitHub.request(c, "POST", "/repos/" + repo + "/git/trees",
            new JSONObject().put("base_tree", baseTree).put("tree", entries).toString());
        if (!nt.ok()) throw new Exception(nt.err());

        String msg = message == null || message.isEmpty() ? (to == null ? "Delete " + from : "Move " + from + " to " + to) : message;
        PlusGitHub.Res cm = PlusGitHub.request(c, "POST", "/repos/" + repo + "/git/commits",
            new JSONObject().put("message", msg).put("tree", nt.obj().getString("sha"))
                .put("parents", new JSONArray().put(parent)).toString());
        if (!cm.ok()) throw new Exception(cm.err());
        String sha = cm.obj().getString("sha");

        PlusGitHub.Res up = PlusGitHub.request(c, "PATCH", "/repos/" + repo + "/git/refs/heads/" + q(branch).replace("%2F", "/"),
            new JSONObject().put("sha", sha).toString());
        if (!up.ok()) throw new Exception(up.err());
        PlusGitHub.log(c, to == null ? "DELETE" : "MOVE", repo + "@" + branch + ":" + from + (to == null ? "" : " -> " + to), PlusGitHub.short7(sha));
        return PlusGitHub.short7(sha) + ", " + hit.size() + " file(s)";
    }
}
