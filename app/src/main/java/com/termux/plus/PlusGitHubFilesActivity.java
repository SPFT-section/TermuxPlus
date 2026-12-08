package com.termux.plus;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.Callable;

/** Browse and manage the files of one GitHub repo branch: open, edit, create, rename, move, delete, upload. */
public class PlusGitHubFilesActivity extends PlusGitHubBase {

    private String repo;
    private String branch = "main";
    private String dir = "";
    private TextView pathView;
    private LinearLayout listBox;
    private boolean started;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repo = getIntent().getStringExtra("repo");
        String b = getIntent().getStringExtra("branch");
        if (b != null && !b.isEmpty()) branch = b;
        String d = getIntent().getStringExtra("dir");
        if (d != null) dir = PlusGitHubFiles.clean(d);
        if (repo == null || !repo.contains("/")) { finish(); return; }

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);
        root.addView(PlusUi.title(this, th("ไฟล์", "Files") + " · " + repo));

        LinearLayout bar = PlusUi.card(this);
        pathView = PlusUi.heading(this, "/");
        bar.addView(pathView);
        bar.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, th("ขึ้นไป", "Up"), v -> up()),
            PlusUi.secondaryButton(this, th("รีเฟรช", "Refresh"), v -> load(null))));
        bar.addView(PlusUi.twoButtons(this,
            PlusUi.button(this, th("ไฟล์ใหม่", "New file"), v -> newFile()),
            PlusUi.secondaryButton(this, th("โฟลเดอร์ใหม่", "New folder"), v -> newFolder())));
        bar.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, th("อัปโหลดจากเครื่อง", "Upload local"), v -> upload()),
            PlusUi.secondaryButton(this, "Branch", v -> setBranch())));
        output = PlusUi.body(this, "", PlusUi.MUTED);
        output.setTextIsSelectable(true);
        bar.addView(output);
        root.addView(bar);

        listBox = PlusUi.column(this);
        root.addView(listBox);
        load(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (started) load(null);
        started = true;
    }

    @Override
    public void onBackPressed() {
        if (!dir.isEmpty()) up(); else super.onBackPressed();
    }

    // ------------------------------------------------------------------ list
    private void up() {
        dir = PlusGitHubFiles.parent(dir);
        load(null);
    }

    private void load(String note) {
        pathView.setText("/" + dir + "  @" + branch);
        show("…");
        PlusGitHub.EXEC.execute(() -> {
            List<PlusGitHubFiles.Entry> es = null;
            String err = null;
            try { es = PlusGitHubFiles.list(this, repo, branch, dir); }
            catch (Exception e) { err = e.getMessage(); }
            final List<PlusGitHubFiles.Entry> fes = es;
            final String ferr = err;
            runOnUiThread(() -> render(fes, ferr, note));
        });
    }

    private void render(List<PlusGitHubFiles.Entry> es, String err, String note) {
        listBox.removeAllViews();
        if (err != null) { show(err); return; }
        int dirs = 0;
        for (PlusGitHubFiles.Entry e : es) {
            Button b = PlusUi.secondaryButton(this, label(e), v -> {
                if (e.isDir()) { dir = e.path; load(null); } else menu(e);
            });
            b.setOnLongClickListener(v -> { menu(e); return true; });
            b.setAllCaps(false);
            listBox.addView(b);
            if (e.isDir()) dirs++;
        }
        String info = (es.size() - dirs) + " " + th("ไฟล์", "files") + ", " + dirs + " " + th("โฟลเดอร์", "folders");
        show(note == null || note.isEmpty() ? info : note + "\n" + info);
    }

    private String label(PlusGitHubFiles.Entry e) {
        if (e.isDir()) return "▸ " + e.name + "/";
        return e.name + "   " + human(e.size);
    }

    private static String human(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return (n / 1024) + " KB";
        return String.format(java.util.Locale.US, "%.1f MB", n / 1048576.0);
    }

    // ------------------------------------------------------------------ run an operation, then reload
    private void op(Callable<String> work) {
        show("…");
        PlusGitHub.EXEC.execute(() -> {
            String r;
            try { r = work.call(); } catch (Exception e) { r = String.valueOf(e.getMessage()); }
            final String out = r;
            runOnUiThread(() -> load(out));
        });
    }

    // ------------------------------------------------------------------ entry menu
    private void menu(PlusGitHubFiles.Entry e) {
        String[] labels = e.isDir()
            ? new String[] { th("เปิดโฟลเดอร์", "Open folder"), th("ย้าย / เปลี่ยนชื่อ", "Rename / move"), th("ลบโฟลเดอร์", "Delete folder"), th("คัดลอก path", "Copy path") }
            : new String[] { th("เปิด / แก้ไข", "Open / edit"), th("ย้าย / เปลี่ยนชื่อ", "Rename / move"), th("ลบ", "Delete"), th("ดาวน์โหลดลงเครื่อง", "Download to device"), th("คัดลอก path", "Copy path") };
        choose(e.path, labels, i -> {
            if (e.isDir()) {
                switch (i) {
                    case 0: dir = e.path; load(null); break;
                    case 1: rename(e); break;
                    case 2: delete(e); break;
                    default: copy(e.path);
                }
            } else {
                switch (i) {
                    case 0: edit(e.path, false); break;
                    case 1: rename(e); break;
                    case 2: delete(e); break;
                    case 3: download(e); break;
                    default: copy(e.path);
                }
            }
        });
    }

    private void edit(String path, boolean isNew) {
        Intent it = new Intent(this, PlusCodeEditorActivity.class);
        it.putExtra("repo", repo);
        it.putExtra("branch", branch);
        it.putExtra("path", path);
        it.putExtra("new", isNew);
        startActivity(it);
    }

    private void rename(PlusGitHubFiles.Entry e) {
        ask(th("path ใหม่", "New path"), "dir/name", e.path, false, np ->
            op(() -> "moved " + e.path + " → " + PlusGitHubFiles.clean(np) + "  (" +
                PlusGitHubFiles.move(this, repo, branch, e.path, np, "Move " + e.path + " to " + PlusGitHubFiles.clean(np)) + ")"));
    }

    private void delete(PlusGitHubFiles.Entry e) {
        confirm(th("ลบ ", "Delete ") + e.path + " @" + branch + "?", () ->
            op(() -> "deleted " + e.path + "  (" +
                PlusGitHubFiles.deletePath(this, repo, branch, e.path, "Delete " + e.path) + ")"));
    }

    private void download(PlusGitHubFiles.Entry e) {
        op(() -> {
            PlusGitHubFiles.FileData f = PlusGitHubFiles.read(this, repo, branch, e.path);
            String name = repo.substring(repo.indexOf('/') + 1);
            File out = new File(PlusGitHub.workDir(name), e.path);
            out.getParentFile().mkdirs();
            try (FileOutputStream o = new FileOutputStream(out)) { o.write(f.bytes); }
            return "saved " + out;
        });
    }

    // ------------------------------------------------------------------ create / upload
    private String inDir(String name) {
        String n = PlusGitHubFiles.clean(name);
        return dir.isEmpty() ? n : dir + "/" + n;
    }

    private void newFile() {
        ask(th("ชื่อไฟล์ใหม่", "New file name"), "Main.java", "", false, name -> {
            if (name.isEmpty()) return;
            edit(inDir(name), true);
        });
    }

    private void newFolder() {
        ask(th("ชื่อโฟลเดอร์ใหม่", "New folder name"), "src", "", false, name -> {
            if (name.isEmpty()) return;
            String path = inDir(name) + "/.gitkeep";
            op(() -> {
                PlusGitHubFiles.write(this, repo, branch, path, new byte[0], "Create folder " + inDir(name), null);
                dir = inDir(name);
                return "created " + inDir(name) + "/";
            });
        });
    }

    private File local(String p) {
        if (p.startsWith("/")) return new File(p);
        return new File(TermuxConstants.TERMUX_HOME_DIR_PATH, p.startsWith("~/") ? p.substring(2) : p);
    }

    private void upload() {
        ask(th("ไฟล์ในเครื่อง", "Local file"), "~/file.txt", "", false, lp ->
            ask(th("path ใน repo", "Path in repo"), "dir/file.txt", inDir(PlusGitHubFiles.baseName(lp)), false, rp -> {
                if (lp.isEmpty() || rp.isEmpty()) return;
                op(() -> {
                    File f = local(lp);
                    if (!f.isFile()) return "not a file: " + f;
                    if (f.length() > 20L * 1024 * 1024) return "file too large (>20 MB)";
                    byte[] data;
                    try (FileInputStream in = new FileInputStream(f)) { data = PlusGitHub.readAll(in); }
                    String target = PlusGitHubFiles.clean(rp);
                    String sha = PlusGitHubFiles.sha(this, repo, branch, target);
                    PlusGitHubFiles.write(this, repo, branch, target, data, (sha.isEmpty() ? "Add " : "Update ") + target, sha);
                    return (sha.isEmpty() ? "added " : "updated ") + target;
                });
            }));
    }

    private void setBranch() {
        ask("branch", "main", branch, false, b -> {
            if (b.isEmpty()) return;
            branch = b;
            load(null);
        });
    }
}
