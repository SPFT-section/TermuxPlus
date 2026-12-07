package com.termux.plus;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Lists projects, lets the user pick any folder, create a new project, or clone from GitHub. */
public class PlusProjectsActivity extends PlusBaseActivity {

    public static final String EXTRA_PATH = "path";

    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, tr("โปรเจกต์", "Projects")));
        root.addView(PlusUi.body(this, tr(
            "เลือกโปรเจกต์เพื่อดูไฟล์ที่เปลี่ยน เลือกไฟล์ที่จะส่งขึ้น GitHub สั่ง build และอื่น ๆ "
                + "โปรเจกต์ใหม่จะถูกสร้างใน ~/projects",
            "Pick a project to see changed files, choose what to send to GitHub, build and more. "
                + "New projects are created in ~/projects."), PlusUi.MUTED));
        root.addView(PlusUi.gap(this, 8));

        root.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_plus, tr("สร้างโปรเจกต์ใหม่", "New project"), v -> newProjectDialog()));
        root.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, tr("เลือกโฟลเดอร์", "Pick folder"), v -> pickFolder(new File(PlusSetup.HOME))),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt, tr("โคลนจาก GitHub", "Clone from GitHub"), v -> cloneDialog())));
        root.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_lock, tr("บัญชี GitHub", "GitHub account"),
            v -> startActivity(new Intent(this, PlusGitHubActivity.class))));
        root.addView(PlusUi.gap(this, 8));

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderList();
    }

    private void renderList() {
        listContainer.removeAllViews();
        List<PlusGit.Project> projects = PlusGit.findProjects();
        if (projects.isEmpty()) {
            listContainer.addView(PlusUi.body(this, tr("ยังไม่มีโปรเจกต์ — กด \"สร้างโปรเจกต์ใหม่\" หรือ \"เลือกโฟลเดอร์\"",
                "No projects yet — tap \"New project\" or \"Pick folder\""), PlusUi.MUTED));
            return;
        }
        for (PlusGit.Project p : projects) {
            LinearLayout card = PlusUi.card(this);
            card.addView(PlusUi.heading(this, p.dir.getName()));
            card.addView(PlusUi.body(this, p.dir.getAbsolutePath().replace(PlusSetup.HOME, "~")
                + (p.isGit ? "" : "  · " + tr("ยังไม่ใช่ git repo", "not a git repo")), p.isGit ? PlusUi.MUTED : PlusUi.AMBER));
            card.addView(PlusUi.gap(this, 6));
            final File dir = p.dir;
            card.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, tr("เปิด", "Open"), v -> openProject(dir)));
            listContainer.addView(card);
        }
    }

    private void openProject(File dir) {
        Intent intent = new Intent(this, PlusProjectActivity.class);
        intent.putExtra(EXTRA_PATH, dir.getAbsolutePath());
        startActivity(intent);
    }

    // ------------------------------------------------------------------ folder picker

    /** Simple in-app folder browser. Tap a folder to go in, choose "Use this folder" to open it. */
    private void pickFolder(final File start) {
        final File here = start;
        File[] kids = here.listFiles();
        final List<File> dirs = new ArrayList<>();
        if (kids != null) {
            for (File f : kids) if (f.isDirectory() && !f.getName().startsWith(".")) dirs.add(f);
        }
        java.util.Collections.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        final File parent = here.getParentFile();
        final boolean canUp = parent != null && here.getAbsolutePath().startsWith(PlusSetup.HOME) && !here.getAbsolutePath().equals(PlusSetup.HOME);

        List<String> labels = new ArrayList<>();
        if (canUp) labels.add("..");
        for (File d : dirs) labels.add(d.getName() + "/");

        new AlertDialog.Builder(this)
            .setTitle(here.getAbsolutePath().replace(PlusSetup.HOME, "~"))
            .setItems(labels.toArray(new String[0]), (d, which) -> {
                if (canUp && which == 0) pickFolder(parent);
                else pickFolder(dirs.get(canUp ? which - 1 : which));
            })
            .setPositiveButton(tr("ใช้โฟลเดอร์นี้", "Use this folder"), (d, w) -> openProject(here))
            .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
            .show();
    }

    // ------------------------------------------------------------------ new project

    private void newProjectDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = PlusUi.dp(this, 16);
        content.setPadding(pad, pad, pad, 0);

        final EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint(tr("ชื่อโปรเจกต์ เช่น my-app", "Project name, e.g. my-app"));
        name.setTypeface(Typeface.MONOSPACE);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        content.addView(name);

        final EditText desc = new EditText(this);
        desc.setSingleLine(true);
        desc.setHint(tr("คำอธิบายสั้น ๆ (ไม่บังคับ)", "Short description (optional)"));
        content.addView(desc);

        final Spinner template = new Spinner(this);
        final boolean thai = PlusLocale.isThai(this);
        List<String> names = new ArrayList<>();
        for (String id : PlusGit.TEMPLATE_IDS) names.add(PlusGit.templateLabel(id, thai));
        template.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        content.addView(template);

        final CheckBox github = new CheckBox(this);
        github.setText(tr("สร้าง repo บน GitHub แล้ว push", "Create a GitHub repo and push"));
        github.setEnabled(PlusGit.isSignedIn());
        if (!PlusGit.isSignedIn()) github.setText(tr("สร้าง repo บน GitHub (ต้องลงชื่อเข้าใช้ก่อน)", "Create a GitHub repo (sign in first)"));
        content.addView(github);

        final CheckBox priv = new CheckBox(this);
        priv.setText(tr("repo ส่วนตัว (private)", "Private repository"));
        priv.setChecked(true);
        content.addView(priv);

        new AlertDialog.Builder(this)
            .setTitle(tr("สร้างโปรเจกต์ใหม่", "New project"))
            .setView(content)
            .setPositiveButton(tr("สร้าง", "Create"), (d, w) -> createProject(
                name.getText().toString().trim(), PlusGit.TEMPLATE_IDS[template.getSelectedItemPosition()],
                desc.getText().toString(), github.isChecked(), priv.isChecked()))
            .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
            .show();
    }

    private void createProject(final String name, final String template, final String description,
                               final boolean github, final boolean isPrivate) {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, tr("เปิด Terminal หนึ่งครั้งเพื่อติดตั้ง Termux ก่อน", "Open Terminal once to finish the bootstrap install first"), Toast.LENGTH_LONG).show();
            return;
        }
        if (!PlusGit.validProjectName(name)) {
            Toast.makeText(this, tr("ชื่อใช้ได้เฉพาะ a-z 0-9 . _ - ", "Use letters, digits, . _ - only"), Toast.LENGTH_LONG).show();
            return;
        }
        if (!PlusGit.gitInstalled()) {
            // git is needed for the initial commit; install it visibly, then the user retries.
            launchInTerminal("pkg install -y git", tr("กำลังติดตั้ง git", "Installing git"));
            Toast.makeText(this, tr("กำลังติดตั้ง git — เสร็จแล้วกดสร้างอีกครั้ง", "Installing git — tap Create again when it finishes"), Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, tr("กำลังสร้าง...", "Creating..."), Toast.LENGTH_SHORT).show();
        PlusGit.async(() -> {
            File dir = PlusGit.createProject(name, template, description);
            if (github) {
                String url = PlusGit.createRepo(name, isPrivate, description);
                PlusGit.addRemote(dir, url);
            }
            return dir;
        }, (dir, error) -> {
            if (isFinishing() || isDestroyed()) return;
            if (error != null) {
                new AlertDialog.Builder(this).setTitle(tr("สร้างไม่สำเร็จ", "Could not create"))
                    .setMessage(error).setPositiveButton("OK", null).show();
                renderList();
                return;
            }
            renderList();
            if (github) {
                // The repo exists and the remote is set; push the first commit in a visible terminal.
                launchInTerminal(PlusGit.pushCommand(dir), tr("กำลัง push ", "Pushing ") + name);
            }
            openProject(dir);
        });
    }

    // ------------------------------------------------------------------ clone

    private void cloneDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = PlusUi.dp(this, 16);
        content.setPadding(pad, pad, pad, 0);
        final EditText url = new EditText(this);
        url.setSingleLine(true);
        url.setHint("https://github.com/user/repo.git");
        url.setTypeface(Typeface.MONOSPACE);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        content.addView(url);

        new AlertDialog.Builder(this)
            .setTitle(tr("โคลนจาก GitHub", "Clone from GitHub"))
            .setView(content)
            .setPositiveButton(tr("โคลน", "Clone"), (d, w) -> {
                String u = url.getText().toString().trim();
                if (!u.startsWith("https://")) {
                    Toast.makeText(this, tr("ใช้ลิงก์ https:// เท่านั้น", "Use an https:// URL"), Toast.LENGTH_LONG).show();
                    return;
                }
                String n = u.replaceAll("/+$", "");
                n = n.substring(n.lastIndexOf('/') + 1).replaceAll("\\.git$", "");
                if (!PlusGit.validProjectName(n)) {
                    Toast.makeText(this, tr("อ่านชื่อ repo จากลิงก์ไม่ได้", "Could not read the repo name from the URL"), Toast.LENGTH_LONG).show();
                    return;
                }
                launchInTerminal(PlusGit.cloneCommand(u, n), tr("กำลังโคลน ", "Cloning ") + n);
            })
            .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
            .show();
    }
}
