package com.termux.plus;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** GitHub hub: token, all repos, create repo, raw REST console, action log. */
public class PlusGitHubActivity extends PlusGitHubBase {

    private TextView account;
    private LinearLayout repoList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, "GitHub"));

        LinearLayout acc = PlusUi.card(this);
        acc.addView(PlusUi.heading(this, th("บัญชี", "Account")));
        account = PlusUi.body(this, "", PlusUi.MUTED);
        acc.addView(account);
        acc.addView(PlusUi.twoButtons(this,
            PlusUi.button(this, com.termux.R.drawable.ic_px_lock, th("ตั้งโทเคน", "Set token"),
                v -> ask(th("GitHub Personal Access Token", "GitHub Personal Access Token"), "ghp_… / github_pat_…", "", true, t -> {
                    PlusGitHub.setToken(this, t);
                    verify();
                })),
            PlusUi.secondaryButton(this, th("ลบโทเคน", "Remove"), v -> {
                PlusGitHub.setToken(this, "");
                verify();
                repoList.removeAllViews();
            })));
        root.addView(acc);

        LinearLayout tools = PlusUi.card(this);
        tools.addView(PlusUi.heading(this, th("เครื่องมือ", "Tools")));
        tools.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_plus, th("สร้าง Repo", "New repo"), v -> newRepo()),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_terminal, "REST console", v -> rest())));
        tools.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_grid, th("ดูบันทึกการใช้งาน", "View log"),
                v -> show(PlusGitHub.readLog(this, 12000).isEmpty() ? "(empty)" : PlusGitHub.readLog(this, 12000))),
            PlusUi.secondaryButton(this, th("ล้างบันทึก", "Clear log"), v -> confirm(th("ล้างบันทึกทั้งหมด?", "Clear all logs?"), () -> {
                PlusGitHub.clearLog(this);
                show("(cleared)");
            }))));
        root.addView(tools);
        root.addView(outputCard());

        LinearLayout repos = PlusUi.card(this);
        repos.addView(PlusUi.heading(this, th("โปรเจกต์ทั้งหมด", "All repositories")));
        repos.addView(PlusUi.secondaryButton(this, th("รีเฟรช", "Refresh"), v -> loadRepos()));
        repoList = new LinearLayout(this);
        repoList.setOrientation(LinearLayout.VERTICAL);
        repos.addView(repoList);
        root.addView(repos);
    }

    @Override
    protected void onResume() {
        super.onResume();
        verify();
    }

    private void verify() {
        if (PlusGitHub.token(this).isEmpty()) {
            account.setText(th("ยังไม่ได้ตั้งโทเคน", "No token set"));
            return;
        }
        account.setText("…");
        PlusGitHub.EXEC.execute(() -> {
            PlusGitHub.Res r = PlusGitHub.get(this, "/user");
            String s = r.ok() ? "@" + r.obj().optString("login") + " · " + r.obj().optInt("public_repos") + "+" + r.obj().optInt("total_private_repos") + " repos"
                : r.err();
            runOnUiThread(() -> {
                account.setText(s);
                if (r.ok() && repoList.getChildCount() == 0) loadRepos();
            });
        });
    }

    private void loadRepos() {
        PlusGitHub.EXEC.execute(() -> {
            JSONArray a = PlusGitHub.getAll(this, "/user/repos?affiliation=owner,collaborator,organization_member&sort=pushed", 10);
            runOnUiThread(() -> {
                repoList.removeAllViews();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    final String full = o.optString("full_name");
                    String label = full + (o.optBoolean("private") ? "  🔒" : "");
                    repoList.addView(PlusUi.secondaryButton(this, label, v ->
                        startActivity(new Intent(this, PlusGitHubRepoActivity.class).putExtra("repo", full))));
                }
                if (a.length() == 0) repoList.addView(PlusUi.body(this, "—", PlusUi.MUTED));
            });
        });
    }

    private void newRepo() {
        ask(th("ชื่อ Repo ใหม่", "New repo name"), "name", "", false, name -> {
            if (name.isEmpty()) return;
            confirm(th("สร้างแบบ private?", "Create as private?"), () -> task(() -> {
                PlusGitHub.Res r = PlusGitHub.request(this, "POST", "/user/repos",
                    new JSONObject().put("name", name).put("private", true).put("auto_init", true).toString());
                return r.ok() ? "created " + r.obj().optString("full_name") : r.err();
            }));
        });
    }

    private void rest() {
        ask("METHOD /path", "GET /user/orgs", "GET /user", false, line -> {
            String[] p = line.split("\\s+", 2);
            if (p.length < 2) { show("format: METHOD /path"); return; }
            if (p[0].equalsIgnoreCase("GET")) {
                task(() -> pretty(PlusGitHub.get(this, p[1])));
            } else {
                ask("JSON body", "{}", "", false, body -> task(() ->
                    pretty(PlusGitHub.request(this, p[0].toUpperCase(), p[1], body.isEmpty() ? null : body))));
            }
        });
    }

    static String pretty(PlusGitHub.Res r) {
        String b = r.body;
        try { b = b.trim().startsWith("[") ? new JSONArray(b).toString(2) : new JSONObject(b).toString(2); } catch (Exception ignored) { }
        if (b.length() > 20000) b = b.substring(0, 20000) + "\n…";
        return r.code + "\n" + b;
    }
}
