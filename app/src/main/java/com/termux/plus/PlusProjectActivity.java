package com.termux.plus;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** One project: choose which changed files to send, commit, push/pull, build and run any command. */
public class PlusProjectActivity extends PlusBaseActivity {

    private static final String PREFS = "plus_projects";

    private File dir;
    private TextView infoView;
    private TextView buildView;
    private LinearLayout filesContainer;
    private EditText messageInput;
    private CheckBox pushAfter;
    private final List<CheckBox> boxes = new ArrayList<>();
    private final List<PlusGit.Change> changeList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(PlusProjectsActivity.EXTRA_PATH);
        if (path == null) {
            finish();
            return;
        }
        dir = new File(path);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, dir.getName()));
        infoView = PlusUi.body(this, "", PlusUi.MUTED);
        root.addView(infoView);
        root.addView(PlusUi.gap(this, 8));

        // ------------------------------------------------------------------ files to send
        LinearLayout files = PlusUi.card(this);
        files.addView(PlusUi.heading(this, tr("ไฟล์ที่จะส่งขึ้น GitHub", "Files to send to GitHub")));
        files.addView(PlusUi.body(this, tr("ติ๊กเฉพาะไฟล์ที่ต้องการ — ไฟล์ที่ไม่ติ๊กจะไม่ถูก commit",
            "Tick only what you want — unticked files are not committed."), PlusUi.MUTED));
        files.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_check, tr("เลือกทั้งหมด", "Select all"), v -> setAll(true)),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, tr("ล้างที่เลือก", "Clear"), v -> setAll(false))));
        filesContainer = new LinearLayout(this);
        filesContainer.setOrientation(LinearLayout.VERTICAL);
        files.addView(filesContainer);

        messageInput = new EditText(this);
        messageInput.setHint(tr("ข้อความ commit", "Commit message"));
        messageInput.setHintTextColor(PlusUi.MUTED);
        messageInput.setTextColor(PlusUi.TEXT);
        messageInput.setTypeface(Typeface.MONOSPACE);
        messageInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        files.addView(messageInput);
        pushAfter = new CheckBox(this);
        pushAfter.setText(tr("push ขึ้น GitHub ทันทีหลัง commit", "Push to GitHub right after committing"));
        pushAfter.setTextColor(PlusUi.TEXT);
        pushAfter.setChecked(true);
        files.addView(pushAfter);
        files.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_bolt, tr("Commit ไฟล์ที่เลือก", "Commit selected files"), v -> commitSelected()));
        root.addView(files);

        // ------------------------------------------------------------------ git actions
        root.addView(PlusUi.gap(this, 8));
        LinearLayout git = PlusUi.card(this);
        git.addView(PlusUi.heading(this, "Git"));
        git.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt, "Push", v -> gitAction(PlusGit.pushCommand(dir), "git push")),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt, "Pull", v -> gitAction(PlusGit.pullCommand(dir), "git pull"))));
        git.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_check, "Status / log", v -> gitAction(PlusGit.statusCommand(dir), "git status")),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_lock, tr("บัญชี", "Account"),
                v -> startActivity(new android.content.Intent(this, PlusGitHubActivity.class)))));
        git.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_terminal, tr("รันคำสั่งในโฟลเดอร์นี้", "Run a command here"), v -> customCommand()));
        root.addView(git);

        // ------------------------------------------------------------------ build
        root.addView(PlusUi.gap(this, 8));
        LinearLayout build = PlusUi.card(this);
        build.addView(PlusUi.heading(this, tr("Build", "Build")));
        buildView = PlusUi.body(this, "", PlusUi.MUTED);
        build.addView(buildView);
        build.addView(PlusUi.gap(this, 6));
        build.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_play, tr("สั่ง Build", "Build"), v -> build()));
        build.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_gear, tr("ตั้งคำสั่ง build เอง", "Set build command"), v -> setBuildCommand()));
        root.addView(build);

        root.addView(PlusUi.gap(this, 8));
        root.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_terminal, tr("เปิดเทอร์มินัลที่นี่", "Open terminal here"),
            v -> launchInTerminal("cd " + PlusGit.q(dir.getAbsolutePath()) + "\n", dir.getName())));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dir != null) refresh();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private String buildKey() {
        return "build:" + dir.getAbsolutePath();
    }

    private void refresh() {
        String custom = prefs().getString(buildKey(), null);
        String detected = PlusGit.detectBuildSystem(dir);
        if (custom != null) {
            buildView.setText(tr("คำสั่งที่ตั้งไว้: ", "Custom command: ") + custom);
            buildView.setTextColor(PlusUi.TEXT);
        } else if (detected != null) {
            buildView.setText(tr("ตรวจพบ: ", "Detected: ") + detected);
            buildView.setTextColor(PlusUi.GREEN);
        } else {
            buildView.setText(tr("ไม่พบระบบ build — ตั้งคำสั่งเองได้", "No build system found — set a command yourself"));
            buildView.setTextColor(PlusUi.AMBER);
        }

        filesContainer.removeAllViews();
        boxes.clear();
        changeList.clear();
        if (!new File(dir, ".git").exists()) {
            infoView.setText(tr("โฟลเดอร์นี้ยังไม่ใช่ git repo", "This folder is not a git repo yet"));
            infoView.setTextColor(PlusUi.AMBER);
            Button init = PlusUi.button(this, com.termux.R.drawable.ic_px_plus, tr("เริ่มเป็น git repo (git init)", "Start a git repo (git init)"),
                v -> gitAction("git init -b main && git add -A && git commit -m 'Initial commit'", "git init"));
            filesContainer.addView(init);
            return;
        }
        if (!PlusGit.gitInstalled()) {
            infoView.setText(tr("ยังไม่ได้ติดตั้ง git — กดปุ่ม Status เพื่อติดตั้งอัตโนมัติ", "git is not installed — tap Status to install it"));
            infoView.setTextColor(PlusUi.AMBER);
            return;
        }
        infoView.setText(tr("กำลังอ่านไฟล์ที่เปลี่ยน...", "Reading changed files..."));
        infoView.setTextColor(PlusUi.MUTED);
        PlusGit.async(() -> PlusGit.changes(dir), (list, error) -> {
            if (isFinishing() || isDestroyed()) return;
            if (error != null) {
                infoView.setText(error);
                infoView.setTextColor(PlusUi.RED);
                return;
            }
            changeList.addAll(list);
            infoView.setText(list.isEmpty() ? tr("ไม่มีไฟล์ที่เปลี่ยน", "No changes")
                : list.size() + tr(" ไฟล์ที่เปลี่ยน", " changed file(s)"));
            infoView.setTextColor(list.isEmpty() ? PlusUi.GREEN : PlusUi.TEXT);
            for (PlusGit.Change c : list) {
                CheckBox box = new CheckBox(this);
                box.setText(label(c) + "  " + c.path);
                box.setTextColor(PlusUi.TEXT);
                box.setTypeface(Typeface.MONOSPACE);
                box.setChecked(true);
                boxes.add(box);
                filesContainer.addView(box);
            }
        });
    }

    private String label(PlusGit.Change c) {
        if (c.untracked()) return "[new]";
        char x = c.status.charAt(0), y = c.status.charAt(1);
        if (x == 'D' || y == 'D') return "[del]";
        if (x == 'A') return "[add]";
        if (x == 'R') return "[ren]";
        return "[mod]";
    }

    private void setAll(boolean value) {
        for (CheckBox b : boxes) b.setChecked(value);
    }

    private void commitSelected() {
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isChecked()) paths.add(changeList.get(i).path);
        String message = messageInput.getText().toString().trim();
        if (paths.isEmpty()) {
            Toast.makeText(this, tr("ยังไม่ได้เลือกไฟล์", "No files selected"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (message.isEmpty()) {
            Toast.makeText(this, tr("ใส่ข้อความ commit", "Enter a commit message"), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean push = pushAfter.isChecked();
        if (push && !PlusGit.isSignedIn()) {
            Toast.makeText(this, tr("ลงชื่อเข้าใช้ GitHub ก่อนจึงจะ push ได้", "Sign in to GitHub before pushing"), Toast.LENGTH_LONG).show();
            startActivity(new android.content.Intent(this, PlusGitHubActivity.class));
            return;
        }
        launchInTerminal(PlusGit.commitCommand(dir, paths, message, push), "git commit");
    }

    /** Run a git script from the project folder in a visible terminal. */
    private void gitAction(String body, String label) {
        if (body.startsWith("cd ")) {
            launchInTerminal(body, label);
        } else {
            launchInTerminal(PlusGit.runCommandIn(dir, body), label);
        }
    }

    private void build() {
        String custom = prefs().getString(buildKey(), null);
        String script = custom != null ? PlusGit.runCommandIn(dir, custom) : PlusGit.defaultBuildCommand(dir);
        launchInTerminal(script, tr("Build ", "Build ") + dir.getName());
    }

    private void setBuildCommand() {
        final EditText input = new EditText(this);
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setText(prefs().getString(buildKey(), ""));
        input.setHint("./gradlew assembleRelease");
        LinearLayout content = new LinearLayout(this);
        int pad = PlusUi.dp(this, 16);
        content.setPadding(pad, pad, pad, 0);
        content.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
            .setTitle(tr("คำสั่ง build", "Build command"))
            .setMessage(tr("เว้นว่างเพื่อใช้การตรวจจับอัตโนมัติ", "Leave empty to use auto-detect"))
            .setView(content)
            .setPositiveButton(tr("บันทึก", "Save"), (d, w) -> {
                String v = input.getText().toString().trim();
                if (v.isEmpty()) prefs().edit().remove(buildKey()).apply();
                else prefs().edit().putString(buildKey(), v).apply();
                refresh();
            })
            .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
            .show();
    }

    private void customCommand() {
        final EditText input = new EditText(this);
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint("git branch -a");
        LinearLayout content = new LinearLayout(this);
        int pad = PlusUi.dp(this, 16);
        content.setPadding(pad, pad, pad, 0);
        content.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
            .setTitle(tr("รันคำสั่ง", "Run command"))
            .setMessage(dir.getAbsolutePath().replace(PlusSetup.HOME, "~"))
            .setView(content)
            .setPositiveButton(tr("รัน", "Run"), (d, w) -> {
                String v = input.getText().toString().trim();
                if (!v.isEmpty()) launchInTerminal(PlusGit.runCommandIn(dir, v), v);
            })
            .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
            .show();
    }
}
