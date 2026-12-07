package com.termux.plus;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.util.List;

public class PlusBootActivity extends PlusBaseActivity {

    private LinearLayout listContainer;

    private String th(String th, String en) {
        return PlusLocale.isThai(this) ? th : en;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, th("สคริปต์ตอนเปิดเครื่อง", "Boot scripts")));
        root.addView(PlusUi.body(this, th(
            "Termux:Boot ถูกรวมอยู่ในแอปนี้แล้ว สคริปต์ในโฟลเดอร์ ~/.termux/boot "
                + "จะถูกรันอัตโนมัติหลังเครื่องบูตเสร็จ (เรียงตามชื่อไฟล์) "
                + "ต้องเปิดแอปอย่างน้อยหนึ่งครั้งหลังติดตั้ง และไม่บังคับหยุดแอป",
            "Termux:Boot is bundled into this app. Scripts in ~/.termux/boot run automatically after "
                + "the device boots (ordered by file name). Open the app at least once after installing "
                + "and do not force-stop it."), PlusUi.MUTED));
        root.addView(PlusUi.gap(this, 6));
        root.addView(PlusUi.body(this, PlusSetup.BOOT_DIR, PlusUi.ACCENT_DARK));

        LinearLayout actions = PlusUi.card(this);
        actions.addView(PlusUi.heading(this, th("จัดการ", "Manage")));
        actions.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_plus, th("สร้างสคริปต์ตัวอย่าง", "Create sample script"), v -> {
            PlusSetup.createSampleBootScript();
            Toast.makeText(this, th("สร้าง 00-termuxplus-hello.sh แล้ว", "Created 00-termuxplus-hello.sh"), Toast.LENGTH_SHORT).show();
            rebuildList();
        }));
        actions.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, th("เปิดโฟลเดอร์ใน Terminal", "Open folder in Terminal"),
            v -> openFolderInTerminal()));
        root.addView(actions);

        root.addView(PlusUi.heading(this, th("สคริปต์ที่มีอยู่", "Installed scripts")));
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuildList();
    }

    private void rebuildList() {
        if (listContainer == null) return;
        listContainer.removeAllViews();
        List<File> scripts = PlusSetup.listBootScripts();
        if (scripts.isEmpty()) {
            LinearLayout empty = PlusUi.mascotCard(this, th("ยังไม่มีสคริปต์", "No scripts yet"), 96);
            empty.addView(PlusUi.body(this, th(
                "ยังไม่มีสคริปต์ ใช้ปุ่มด้านบนเพื่อสร้างตัวอย่าง",
                "No scripts yet. Use the button above to create a sample."), PlusUi.MUTED));
            listContainer.addView(empty);
            return;
        }
        for (File script : scripts) {
            listContainer.addView(buildScriptCard(script));
        }
    }

    private LinearLayout buildScriptCard(File script) {
        LinearLayout card = PlusUi.card(this);
        card.addView(PlusUi.heading(this, script.getName()));
        card.addView(PlusUi.body(this, PlusSetup.humanSize(script.length()) + " • "
            + (script.canExecute() ? th("เปิดใช้งาน", "enabled") : th("ปิดใช้งาน", "disabled")), PlusUi.MUTED));

        final Switch toggle = new Switch(this);
        toggle.setText(th("รันตอนเปิดเครื่อง", "Run at boot"));
        toggle.setChecked(script.canExecute());
        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            PlusSetup.setExecutable(script, isChecked);
            if (script.canExecute() != isChecked) {
                Toast.makeText(this, th("เปลี่ยนสิทธิ์ไฟล์ไม่สำเร็จ", "Could not change the file permission"),
                    Toast.LENGTH_SHORT).show();
            }
            // Rebuild after the switch callback returns, not inside it.
            listContainer.post(this::rebuildList);
        });
        card.addView(toggle);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_play, th("ทดสอบรัน", "Test run"), v -> testRun(script)),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(PlusUi.secondaryButton(this, th("ลบ", "Delete"), v -> confirmDelete(script)),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(buttons);
        return card;
    }

    private void testRun(File script) {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, th("ติดตั้ง bootstrap ก่อน", "Install the bootstrap first"), Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, th("กำลังรันสคริปต์...", "Running script..."), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            PlusSetup.CommandResult result = PlusSetup.runCommand(60,
                PlusSetup.PREFIX_BIN + "/bash", script.getAbsolutePath());
            String output = result.combinedOutput();
            if (output.isEmpty()) output = th("(ไม่มีผลลัพธ์) exit code ", "(no output) exit code ") + result.exitCode;
            final String text = output;
            runOnUiThread(() -> {
                // The activity may have been closed while the script ran.
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this)
                    .setTitle(script.getName())
                    .setMessage(text)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            });
        }, "TermuxPlusBootTest").start();
    }

    private void confirmDelete(File script) {
        new AlertDialog.Builder(this)
            .setTitle(th("ลบสคริปต์?", "Delete script?"))
            .setMessage(script.getName())
            .setPositiveButton(th("ลบ", "Delete"), (d, w) -> {
                if (!script.delete()) {
                    Toast.makeText(this, th("ลบไฟล์ไม่สำเร็จ", "Could not delete the file"), Toast.LENGTH_SHORT).show();
                }
                rebuildList();
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private void openFolderInTerminal() {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, th("ติดตั้ง bootstrap ก่อน", "Install the bootstrap first"), Toast.LENGTH_LONG).show();
            return;
        }
        PlusSetup.ensureBootDir();
        try {
            PlusSetup.runInTerminalSession(this, "cd ~/.termux/boot && ls -la && exec bash", th("โฟลเดอร์ boot", "Boot folder"), false);
        } catch (Exception e) {
            Toast.makeText(this, e.toString(), Toast.LENGTH_LONG).show();
        }
    }
}
