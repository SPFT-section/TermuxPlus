package com.termux.plus;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.List;

public class PlusBootActivity extends PlusBaseActivity {

    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, th("สคริปต์ตอนเปิดเครื่อง", "Boot scripts")));
        root.addView(PlusUi.subtitle(this, th(
            "สคริปต์ที่เปิดใช้งานจะรันหลังเครื่องบูตเสร็จ เรียงตามชื่อไฟล์ ต้องเปิดแอปอย่างน้อยหนึ่งครั้งหลังติดตั้ง "
                + "และอย่าบังคับหยุดแอป",
            "Enabled scripts run after the device finishes booting, in file name order. Open the app at "
                + "least once after installing and do not force-stop it.")));
        root.addView(PlusUi.code(this, PlusSetup.BOOT_DIR));
        root.addView(PlusUi.gap(this, 14));

        root.addView(PlusUi.button(this, th("สคริปต์ใหม่", "New script"), v -> showEditor(null)));
        root.addView(PlusUi.gap(this, 6));

        root.addView(PlusUi.section(this, th("สคริปต์ที่มีอยู่", "Scripts")));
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
            LinearLayout empty = PlusUi.card(this);
            empty.addView(PlusUi.heading(this, th("ยังไม่มีสคริปต์", "No scripts yet")));
            empty.addView(PlusUi.mutedText(this, th(
                "สร้างสคริปต์แรกด้วยปุ่ม \"สคริปต์ใหม่\" หรือเริ่มจากตัวอย่างที่แสดง toast ตอนบูต",
                "Create your first one with \"New script\", or start from a sample that shows a toast at boot.")));
            empty.addView(PlusUi.gap(this, 10));
            empty.addView(PlusUi.secondaryButton(this, th("สร้างสคริปต์ตัวอย่าง", "Create sample script"), v -> {
                PlusSetup.createSampleBootScript();
                rebuildList();
            }));
            listContainer.addView(empty);
            return;
        }
        for (File script : scripts) {
            listContainer.addView(buildScriptCard(script));
        }
    }

    private LinearLayout buildScriptCard(final File script) {
        final boolean enabled = PlusSetup.isBootScriptEnabled(script);
        LinearLayout card = PlusUi.card(this);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        String shown = enabled ? script.getName()
            : script.getName().substring(0, script.getName().length() - PlusSetup.DISABLED_SUFFIX.length());
        TextView name = PlusUi.heading(this, shown);
        name.setPadding(0, 0, 0, 0);
        names.addView(name);
        names.addView(PlusUi.mutedText(this, PlusSetup.humanSize(script.length()) + "  ·  "
            + (enabled ? th("รันตอนเปิดเครื่อง", "runs at boot") : th("ปิดอยู่", "off"))));
        header.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch toggle = new Switch(this);
        toggle.setChecked(enabled);
        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            File renamed = PlusSetup.setBootScriptEnabled(script, isChecked);
            if (renamed == null) {
                toast(th("เปลี่ยนสถานะไม่สำเร็จ (มีไฟล์ชื่อเดียวกันอยู่)", "Could not change it (a file with that name exists)"));
            }
            rebuildList();
        });
        header.addView(toggle);
        card.addView(header);
        card.addView(PlusUi.gap(this, 12));

        card.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, th("แก้ไข", "Edit"), v -> showEditor(script)),
            PlusUi.secondaryButton(this, th("ทดสอบรัน", "Test run"), v -> testRun(script))));
        card.addView(PlusUi.outlineButton(this, th("ลบ", "Delete"), v -> confirmDelete(script)));
        return card;
    }

    /** Create (script == null) or edit a boot script. */
    private void showEditor(final File script) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = PlusUi.dp(this, 20);
        content.setPadding(pad, PlusUi.dp(this, 8), pad, 0);

        final EditText nameInput = new EditText(this);
        nameInput.setHint(th("ชื่อไฟล์ เช่น 10-start-sshd.sh", "File name, e.g. 10-start-sshd.sh"));
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (script != null) {
            String shown = script.getName();
            if (shown.endsWith(PlusSetup.DISABLED_SUFFIX)) {
                shown = shown.substring(0, shown.length() - PlusSetup.DISABLED_SUFFIX.length());
            }
            nameInput.setText(shown);
            nameInput.setEnabled(false);
        }
        content.addView(nameInput);

        final EditText body = new EditText(this);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(13);
        body.setGravity(Gravity.TOP);
        body.setMinLines(8);
        body.setHorizontallyScrolling(true);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        body.setText(script != null ? PlusSetup.readText(script) : PlusSetup.sampleBootScript());
        content.addView(body);

        new AlertDialog.Builder(this)
            .setTitle(script == null ? th("สคริปต์ใหม่", "New script") : th("แก้ไขสคริปต์", "Edit script"))
            .setView(content)
            .setPositiveButton(th("บันทึก", "Save"), (d, w) -> {
                File target = script;
                if (target == null) {
                    String name = nameInput.getText().toString().trim();
                    if (!PlusSetup.isValidScriptName(name)) {
                        toast(th("ชื่อไฟล์ไม่ถูกต้อง", "Invalid file name"));
                        return;
                    }
                    target = new File(PlusSetup.BOOT_DIR, name);
                    if (target.exists() || new File(PlusSetup.BOOT_DIR, name + PlusSetup.DISABLED_SUFFIX).exists()) {
                        toast(th("มีไฟล์ชื่อนี้อยู่แล้ว", "A script with that name already exists"));
                        return;
                    }
                }
                if (!PlusSetup.writeBootScript(target, body.getText().toString())) {
                    toast(th("บันทึกไม่สำเร็จ", "Could not save"));
                }
                rebuildList();
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private void testRun(final File script) {
        if (!PlusSetup.isBootstrapInstalled()) {
            toast(th("ติดตั้ง bootstrap ก่อน (เปิด Terminal หนึ่งครั้ง)", "Install the bootstrap first (open Terminal once)"));
            return;
        }
        toast(th("กำลังรันสคริปต์...", "Running script..."));
        new Thread(() -> {
            PlusSetup.CommandResult result = PlusSetup.runCommand(this, 60,
                PlusSetup.PREFIX_BIN + "/bash", script.getAbsolutePath());
            String output = result.combinedOutput();
            if (output.isEmpty()) output = th("(ไม่มีผลลัพธ์)", "(no output)");
            final String text = output + "\n\nexit code " + result.exitCode;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this)
                    .setTitle(script.getName())
                    .setMessage(text)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            });
        }, "TermuxPlusBootTest").start();
    }

    private void confirmDelete(final File script) {
        new AlertDialog.Builder(this)
            .setTitle(th("ลบสคริปต์?", "Delete script?"))
            .setMessage(script.getName())
            .setPositiveButton(th("ลบ", "Delete"), (d, w) -> {
                //noinspection ResultOfMethodCallIgnored
                script.delete();
                rebuildList();
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }
}
