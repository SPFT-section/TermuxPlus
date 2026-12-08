package com.termux.plus;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.termux.shared.termux.TermuxConstants;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;

/** Full management of one repository. Every action is written to the action log. */
public class PlusGitHubRepoActivity extends PlusGitHubBase {

    private String repo;
    private String name;
    private String branch = "main";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repo = getIntent().getStringExtra("repo");
        if (repo == null || !repo.contains("/")) { finish(); return; }
        name = repo.substring(repo.indexOf('/') + 1);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);
        root.addView(PlusUi.title(this, repo));
        root.addView(outputCard());

        LinearLayout code = PlusUi.card(this);
        code.addView(PlusUi.heading(this, th("โค้ด", "Code")));
        code.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, th("ข้อมูล", "Info"), v -> task(this::info)),
            PlusUi.secondaryButton(this, "Branches", v -> task(this::branches))));
        code.addView(PlusUi.twoButtons(this,
            PlusUi.button(this, th("ไฟล์ใน repo", "Browse files"), v -> openFiles()),
            PlusUi.secondaryButton(this, th("แก้ไฟล์ในเครื่อง", "Edit local file"), v -> editLocal())));
        code.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, "Commits", v -> task(this::commits)),
            PlusUi.secondaryButton(this, th("เปลี่ยน branch", "Set branch"), v -> ask("branch", "main", branch, false, b -> { if (!b.isEmpty()) { branch = b; show("branch = " + b); } }))));
        code.addView(PlusUi.twoButtons(this,
            PlusUi.button(this, th("Pull", "Pull"), v -> task(() -> PlusGitHub.pull(this, repo, branch))),
            PlusUi.button(this, th("Push", "Push"), v -> push())));
        code.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, th("เขียนไฟล์", "Put file"), v -> putFile()),
            PlusUi.secondaryButton(this, th("ลบไฟล์", "Delete file"), v -> deleteFile())));
        root.addView(code);

        LinearLayout build = PlusUi.card(this);
        build.addView(PlusUi.heading(this, "Actions / Build"));
        build.addView(PlusUi.twoButtons(this,
            PlusUi.button(this, com.termux.R.drawable.ic_px_play, "Build", v -> build()),
            PlusUi.secondaryButton(this, th("สถานะ runs", "Runs"), v -> task(this::runs))));
        build.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, "Re-run", v -> runOp("rerun")),
            PlusUi.secondaryButton(this, "Cancel", v -> runOp("cancel"))));
        build.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, "Artifacts", v -> task(this::artifacts)),
            PlusUi.secondaryButton(this, th("โหลด APK ล่าสุด", "Get latest APK"), v -> task(this::downloadArtifact))));
        build.addView(PlusUi.secondaryButton(this, th("ดู log ของ run ล่าสุดที่พัง", "Failed log of last run"), v -> task(this::failedLog)));
        root.addView(build);

        LinearLayout collab = PlusUi.card(this);
        collab.addView(PlusUi.heading(this, th("ทำงานร่วมกัน", "Collaboration")));
        collab.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, "Releases", v -> task(this::releases)),
            PlusUi.secondaryButton(this, th("สร้าง Release", "New release"), v -> newRelease())));
        collab.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, "Issues", v -> task(() -> issues("issues"))),
            PlusUi.secondaryButton(this, th("สร้าง Issue", "New issue"), v -> newIssue())));
        collab.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, "Pull requests", v -> task(() -> issues("pulls"))),
            PlusUi.secondaryButton(this, "Merge PR", v -> mergePr())));
        root.addView(collab);

        LinearLayout admin = PlusUi.card(this);
        admin.addView(PlusUi.heading(this, th("ตั้งค่า Repo", "Repo admin")));
        admin.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, th("เปลี่ยนชื่อ", "Rename"), v -> rename()),
            PlusUi.secondaryButton(this, "Public/Private", v -> toggleVisibility())));
        admin.addView(PlusUi.secondaryButton(this, th("ลบ Repo", "Delete repo"), v -> deleteRepo()));
        admin.addView(PlusUi.secondaryButton(this, "REST console", v -> rest()));
        root.addView(admin);
    }

    private String p(String suffix) { return "/repos/" + repo + suffix; }

    private String err(PlusGitHub.Res r, String okMsg) { return r.ok() ? okMsg : r.err(); }

    // ------------------------------------------------------------------ code
    private String info() {
        PlusGitHub.Res r = PlusGitHub.get(this, p(""));
        if (!r.ok()) return r.err();
        JSONObject o = r.obj();
        branch = o.optString("default_branch", branch);
        return o.optString("full_name") + (o.optBoolean("private") ? " (private)" : " (public)")
            + "\ndefault: " + branch + "\n★ " + o.optInt("stargazers_count") + "  forks " + o.optInt("forks_count")
            + "  issues " + o.optInt("open_issues_count") + "\npushed: " + o.optString("pushed_at")
            + "\n" + o.optString("description", "");
    }

    private String branches() {
        JSONArray a = PlusGitHub.getAll(this, p("/branches"), 3);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) sb.append(a.optJSONObject(i).optString("name")).append('\n');
        return sb.length() == 0 ? "—" : sb.toString();
    }

    private String commits() throws Exception {
        PlusGitHub.Res r = PlusGitHub.get(this, p("/commits?per_page=15&sha=" + branch));
        if (!r.ok()) return r.err();
        JSONArray a = r.arr();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            String msg = o.getJSONObject("commit").optString("message", "");
            int nl = msg.indexOf('\n');
            sb.append(PlusGitHub.short7(o.optString("sha"))).append(' ').append(nl > 0 ? msg.substring(0, nl) : msg).append('\n');
        }
        return sb.toString();
    }

    private void push() {
        File def = PlusGitHub.workDir(name);
        ask(th("โฟลเดอร์ในเครื่อง", "Local folder"), def.getPath(), def.getPath(), false, dir ->
            ask(th("ข้อความ commit", "Commit message"), "message", "Update from TermuxPlus", false, msg ->
                confirm("push → " + repo + "@" + branch + "\n" + dir, () ->
                    task(() -> PlusGitHub.push(this, repo, branch, msg, new File(dir))))));
    }

    private File resolve(String path) {
        return path.startsWith("/") ? new File(path) : new File(TermuxConstants.TERMUX_HOME_DIR_PATH, path);
    }

    private void putFile() {
        ask(th("ไฟล์ในเครื่อง", "Local file"), "~/file.txt", "", false, local ->
            ask(th("path ใน repo", "Path in repo"), "dir/file.txt", "", false, remote ->
                task(() -> {
                    File f = resolve(local.replace("~/", ""));
                    if (!f.isFile()) return "not a file: " + f;
                    String b64 = android.util.Base64.encodeToString(PlusGitHub.readAll(new java.io.FileInputStream(f)), android.util.Base64.NO_WRAP);
                    PlusGitHub.Res cur = PlusGitHub.get(this, p("/contents/" + remote + "?ref=" + branch));
                    JSONObject body = new JSONObject().put("message", "Update " + remote).put("content", b64).put("branch", branch);
                    if (cur.ok()) body.put("sha", cur.obj().optString("sha"));
                    return err(PlusGitHub.request(this, "PUT", p("/contents/" + remote), body.toString()), "saved " + remote);
                })));
    }

    private void deleteFile() {
        ask(th("path ใน repo", "Path in repo"), "dir/file.txt", "", false, remote ->
            confirm("delete " + remote + " @" + branch + "?", () -> task(() -> {
                PlusGitHub.Res cur = PlusGitHub.get(this, p("/contents/" + remote + "?ref=" + branch));
                if (!cur.ok()) return cur.err();
                JSONObject body = new JSONObject().put("message", "Delete " + remote).put("sha", cur.obj().optString("sha")).put("branch", branch);
                return err(PlusGitHub.request(this, "DELETE", p("/contents/" + remote), body.toString()), "deleted " + remote);
            })));
    }

    // ------------------------------------------------------------------ actions
    private void build() {
        PlusGitHub.EXEC.execute(() -> {
            JSONArray wf = PlusGitHub.get(this, p("/actions/workflows")).obj().optJSONArray("workflows");
            runOnUiThread(() -> {
                if (wf == null || wf.length() == 0) { show("no workflows"); return; }
                String[] labels = new String[wf.length()];
                for (int i = 0; i < wf.length(); i++) labels[i] = wf.optJSONObject(i).optString("name") + "\n" + wf.optJSONObject(i).optString("path");
                choose("Workflow", labels, i -> task(() -> {
                    long id = wf.optJSONObject(i).optLong("id");
                    PlusGitHub.Res r = PlusGitHub.request(this, "POST", p("/actions/workflows/" + id + "/dispatches"),
                        new JSONObject().put("ref", branch).toString());
                    return err(r, "build started: " + wf.optJSONObject(i).optString("name") + " @" + branch);
                }));
            });
        });
    }

    private JSONArray runList(int n) {
        JSONArray a = PlusGitHub.get(this, p("/actions/runs?per_page=" + n)).obj().optJSONArray("workflow_runs");
        return a == null ? new JSONArray() : a;
    }

    private String runs() {
        JSONArray a = runList(10);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            String st = o.optString("status");
            sb.append(o.optLong("id")).append(' ').append("completed".equals(st) ? o.optString("conclusion") : st)
                .append(' ').append(o.optString("name")).append(' ').append(o.optString("head_branch"))
                .append(' ').append(PlusGitHub.short7(o.optString("head_sha"))).append('\n');
        }
        return sb.length() == 0 ? "—" : sb.toString();
    }

    private void runOp(String op) {
        task(() -> {
            JSONArray a = runList(1);
            if (a.length() == 0) return "no runs";
            long id = a.optJSONObject(0).optLong("id");
            return err(PlusGitHub.request(this, "POST", p("/actions/runs/" + id + "/" + op), "{}"), op + " " + id);
        });
    }

    private String artifacts() {
        PlusGitHub.Res r = PlusGitHub.get(this, p("/actions/artifacts?per_page=10"));
        JSONArray a = r.obj().optJSONArray("artifacts");
        if (a == null || a.length() == 0) return r.ok() ? "—" : r.err();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            sb.append(o.optLong("id")).append(' ').append(o.optString("name")).append(' ').append(o.optLong("size_in_bytes") / 1024)
                .append("KB ").append(o.optBoolean("expired") ? "expired" : "").append('\n');
        }
        return sb.toString();
    }

    private String downloadArtifact() {
        JSONArray a = PlusGitHub.get(this, p("/actions/artifacts?per_page=10")).obj().optJSONArray("artifacts");
        if (a == null) return "no artifacts";
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o.optBoolean("expired")) continue;
            File out = new File(TermuxConstants.TERMUX_HOME_DIR_PATH + "/github/" + name + "-" + o.optString("name") + ".zip");
            boolean ok = PlusGitHub.download(this, o.optString("archive_download_url"), out);
            return ok ? "saved " + out + "\n(unzip → install the .apk)" : "download failed";
        }
        return "no artifacts";
    }

    private String failedLog() {
        JSONArray a = runList(5);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (!"failure".equals(o.optString("conclusion"))) continue;
            long id = o.optLong("id");
            JSONArray jobs = PlusGitHub.get(this, p("/actions/runs/" + id + "/jobs")).obj().optJSONArray("jobs");
            if (jobs == null) continue;
            StringBuilder sb = new StringBuilder("run " + id + "\n");
            for (int j = 0; j < jobs.length(); j++) {
                JSONArray steps = jobs.optJSONObject(j).optJSONArray("steps");
                for (int k = 0; steps != null && k < steps.length(); k++)
                    if ("failure".equals(steps.optJSONObject(k).optString("conclusion")))
                        sb.append("✗ ").append(jobs.optJSONObject(j).optString("name")).append(" → ").append(steps.optJSONObject(k).optString("name")).append('\n');
                sb.append(jobs.optJSONObject(j).optString("html_url")).append('\n');
            }
            return sb.toString();
        }
        return "no failed run in last 5";
    }

    // ------------------------------------------------------------------ releases / issues / PRs
    private String releases() {
        JSONArray a = PlusGitHub.get(this, p("/releases?per_page=10")).arr();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) sb.append(a.optJSONObject(i).optString("tag_name")).append(' ').append(a.optJSONObject(i).optString("name")).append('\n');
        return sb.length() == 0 ? "—" : sb.toString();
    }

    private void newRelease() {
        ask("tag", "v1.0.0", "", false, tag -> { if (!tag.isEmpty()) task(() -> err(PlusGitHub.request(this, "POST", p("/releases"),
            new JSONObject().put("tag_name", tag).put("name", tag).put("target_commitish", branch).put("generate_release_notes", true).toString()), "release " + tag)); });
    }

    private String issues(String kind) {
        JSONArray a = PlusGitHub.get(this, p("/" + kind + "?state=open&per_page=20")).arr();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) sb.append('#').append(a.optJSONObject(i).optInt("number")).append(' ').append(a.optJSONObject(i).optString("title")).append('\n');
        return sb.length() == 0 ? "—" : sb.toString();
    }

    private void newIssue() {
        ask("title", "title", "", false, t -> ask("body", "text", "", false, b -> task(() -> err(PlusGitHub.request(this, "POST", p("/issues"),
            new JSONObject().put("title", t).put("body", b).toString()), "issue created"))));
    }

    private void mergePr() {
        ask("PR #", "1", "", false, n -> confirm("merge PR #" + n + "?", () -> task(() ->
            err(PlusGitHub.request(this, "PUT", p("/pulls/" + n + "/merge"), "{}"), "merged #" + n))));
    }

    // ------------------------------------------------------------------ admin
    private void rename() {
        ask(th("ชื่อใหม่", "New name"), name, name, false, n -> { if (!n.isEmpty() && !n.equals(name)) task(() -> {
            PlusGitHub.Res r = PlusGitHub.request(this, "PATCH", p(""), new JSONObject().put("name", n).toString());
            if (r.ok()) { repo = r.obj().optString("full_name", repo); name = n; }
            return err(r, "renamed → " + repo);
        }); });
    }

    private void toggleVisibility() {
        task(() -> {
            PlusGitHub.Res cur = PlusGitHub.get(this, p(""));
            if (!cur.ok()) return cur.err();
            boolean priv = cur.obj().optBoolean("private");
            return err(PlusGitHub.request(this, "PATCH", p(""), new JSONObject().put("private", !priv).toString()), priv ? "now PUBLIC" : "now PRIVATE");
        });
    }

    private void deleteRepo() {
        ask(th("พิมพ์ชื่อ repo เพื่อยืนยันการลบ", "Type repo name to confirm delete"), name, "", false, t -> {
            if (!t.equals(name)) { show("name mismatch"); return; }
            task(() -> err(PlusGitHub.request(this, "DELETE", p(""), null), "deleted " + repo));
        });
    }

    private void rest() {
        ask("METHOD /path", "GET /user", "GET " + p(""), false, line -> {
            String[] s = line.split("\\s+", 2);
            if (s.length < 2) { show("format: METHOD /path"); return; }
            if (s[0].equalsIgnoreCase("GET")) task(() -> PlusGitHubActivity.pretty(PlusGitHub.get(this, s[1])));
            else ask("JSON body", "{}", "", false, body -> task(() ->
                PlusGitHubActivity.pretty(PlusGitHub.request(this, s[0].toUpperCase(), s[1], body.isEmpty() ? null : body))));
        });
    }

    private void openFiles() {
        Intent it = new Intent(this, PlusGitHubFilesActivity.class);
        it.putExtra("repo", repo);
        it.putExtra("branch", branch);
        startActivity(it);
    }

    private void editLocal() {
        ask(th("ไฟล์ในเครื่อง", "Local file"), "~/file.txt", "", false, p -> {
            if (p.isEmpty()) return;
            Intent it = new Intent(this, PlusCodeEditorActivity.class);
            it.putExtra("local", PlusCodeEditorActivity.resolveLocal(p));
            startActivity(it);
        });
    }
}
