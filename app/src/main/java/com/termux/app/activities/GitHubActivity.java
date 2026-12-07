package com.termux.app.activities;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.termux.shared.github.GitHubActionLog;
import com.termux.shared.github.GitHubClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Simple GitHub manager: list repos, trigger Actions builds, view runs/branches and the action log. */
public final class GitHubActivity extends AppCompatActivity {

    private static final String PREFS = "github_manager";
    private static final String KEY_TOKEN = "token";

    private EditText mTokenInput;
    private TextView mStatus;
    private ListView mList;
    private ArrayAdapter<String> mAdapter;
    private final List<String> mNames = new ArrayList<>();
    private final List<String> mBranches = new ArrayList<>();
    private GitHubActionLog mLog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mLog = new GitHubActionLog(new File(getFilesDir(), "home/.termuxplus/github.log"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        mTokenInput = new EditText(this);
        mTokenInput.setHint("GitHub token");
        mTokenInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        mTokenInput.setText(prefs().getString(KEY_TOKEN, ""));
        root.addView(mTokenInput);

        Button load = new Button(this);
        load.setText("Save token & load repos");
        load.setOnClickListener(v -> {
            prefs().edit().putString(KEY_TOKEN, mTokenInput.getText().toString().trim()).apply();
            loadRepos();
        });
        root.addView(load);

        Button logBtn = new Button(this);
        logBtn.setText("View action log");
        logBtn.setOnClickListener(v -> showLog());
        root.addView(logBtn);

        mStatus = new TextView(this);
        root.addView(mStatus);

        mAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, mNames);
        mList = new ListView(this);
        mList.setAdapter(mAdapter);
        mList.setOnItemClickListener((p, v, pos, id) -> showRepoActions(pos));
        root.addView(mList, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        setTitle("GitHub");
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private GitHubClient client() {
        String token = prefs().getString(KEY_TOKEN, "");
        if (token.isEmpty()) { mStatus.setText("Enter a token first"); return null; }
        return new GitHubClient(token, mLog);
    }

    private void loadRepos() {
        GitHubClient c = client();
        if (c == null) return;
        mStatus.setText("Loading...");
        new Thread(() -> {
            GitHubClient.Response r = c.listRepos();
            List<String> names = new ArrayList<>();
            List<String> branches = new ArrayList<>();
            String err = null;
            if (r.ok()) {
                try {
                    JSONArray arr = new JSONArray(r.body);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        names.add(o.getString("full_name"));
                        branches.add(o.optString("default_branch", "main"));
                    }
                } catch (Exception e) { err = "Parse error"; }
            } else {
                err = "HTTP " + r.code;
            }
            final String e = err;
            runOnUiThread(() -> {
                mNames.clear(); mNames.addAll(names);
                mBranches.clear(); mBranches.addAll(branches);
                mAdapter.notifyDataSetChanged();
                mStatus.setText(e != null ? e : names.size() + " repos");
            });
        }).start();
    }

    private void showRepoActions(int pos) {
        String full = mNames.get(pos);
        String branch = mBranches.get(pos);
        String[] items = {"Build (GitHub Actions)", "Recent runs", "Branches", "Open in browser", "Delete repo..."};
        new AlertDialog.Builder(this).setTitle(full).setItems(items, (d, which) -> {
            String[] ownerRepo = full.split("/", 2);
            switch (which) {
                case 0: confirmBuild(ownerRepo[0], ownerRepo[1], branch); break;
                case 1: callAndShow("Runs", c -> c.listWorkflowRuns(ownerRepo[0], ownerRepo[1]), "workflow_runs", "name", "status", "conclusion"); break;
                case 2: callAndShow("Branches", c -> c.listBranches(ownerRepo[0], ownerRepo[1]), null, "name"); break;
                case 3: startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + full))); break;
                default: confirmDeleteStep1(ownerRepo[0], ownerRepo[1]);
            }
        }).show();
    }

    private void confirmBuild(String owner, String repo, String branch) {
        new AlertDialog.Builder(this)
                .setMessage("Trigger build.yml on " + owner + "/" + repo + "@" + branch + "?")
                .setPositiveButton("Build", (d, w) -> {
                    GitHubClient c = client();
                    if (c == null) return;
                    new Thread(() -> {
                        GitHubClient.Response r = c.dispatchWorkflow(owner, repo, "build.yml", branch);
                        runOnUiThread(() -> mStatus.setText(r.code == 204 ? "Build triggered" : "Build failed: HTTP " + r.code));
                    }).start();
                })
                .setNegativeButton("Cancel", null).show();
    }

    /** Delete step 1: warning dialog. */
    private void confirmDeleteStep1(String owner, String repo) {
        new AlertDialog.Builder(this)
                .setTitle("Delete " + owner + "/" + repo + "?")
                .setMessage("This permanently deletes the repository, including all code, issues and releases. It cannot be undone.")
                .setPositiveButton("Continue", (d, w) -> confirmDeleteStep2(owner, repo))
                .setNegativeButton("Cancel", null).show();
    }

    /** Delete step 2: the user must type the exact repo name. */
    private void confirmDeleteStep2(String owner, String repo) {
        EditText input = new EditText(this);
        input.setHint(repo);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Final confirmation")
                .setMessage("Type the repository name to confirm:\n" + repo)
                .setView(input)
                .setPositiveButton("Delete forever", null)
                .setNegativeButton("Cancel", null).create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!input.getText().toString().trim().equals(repo)) {
                input.setError("Name does not match");
                return;
            }
            dialog.dismiss();
            GitHubClient c = client();
            if (c == null) return;
            new Thread(() -> {
                GitHubClient.Response r = c.deleteRepo(owner, repo);
                runOnUiThread(() -> {
                    mStatus.setText(r.code == 204 ? "Deleted " + owner + "/" + repo : "Delete failed: HTTP " + r.code);
                    if (r.code == 204) loadRepos();
                });
            }).start();
        }));
        dialog.show();
    }

    private interface Call { GitHubClient.Response run(GitHubClient c); }

    private void callAndShow(String title, Call call, String arrayKey, String... fields) {
        GitHubClient c = client();
        if (c == null) return;
        new Thread(() -> {
            GitHubClient.Response r = call.run(c);
            StringBuilder sb = new StringBuilder();
            if (!r.ok()) {
                sb.append("HTTP ").append(r.code);
            } else {
                try {
                    JSONArray arr = arrayKey == null ? new JSONArray(r.body)
                            : new JSONObject(r.body).getJSONArray(arrayKey);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        for (int f = 0; f < fields.length; f++) {
                            if (f > 0) sb.append(" · ");
                            sb.append(o.optString(fields[f], "-"));
                        }
                        sb.append('\n');
                    }
                } catch (Exception e) { sb.append("Parse error"); }
            }
            runOnUiThread(() -> new AlertDialog.Builder(this).setTitle(title)
                    .setMessage(sb.length() == 0 ? "(empty)" : sb.toString())
                    .setPositiveButton("OK", null).show());
        }).start();
    }

    private void showLog() {
        String text;
        try {
            File f = new File(getFilesDir(), "home/.termuxplus/github.log");
            if (!f.exists()) { text = "(no log yet)"; }
            else {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (FileInputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[4096]; int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                String[] lines = out.toString("UTF-8").split("\n");
                StringBuilder sb = new StringBuilder();
                for (int i = Math.max(0, lines.length - 30); i < lines.length; i++) sb.append(lines[i]).append('\n');
                text = sb.toString();
            }
        } catch (Exception e) { text = "Cannot read log"; }
        new AlertDialog.Builder(this).setTitle("Action log").setMessage(text).setPositiveButton("OK", null).show();
    }
}
