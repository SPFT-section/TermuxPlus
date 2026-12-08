package com.termux.plus;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Add-ons screen: install, update, open and remove optional tools such as OpenCode v2. */
public class PlusAddonsActivity extends PlusBaseActivity {

    private TextView installedView;
    private TextView latestView;
    private Button installButton;
    private Button openButton;
    private Button removeButton;
    private Button notesButton;
    private TextView highlightStatus;
    private Button highlightEnable;
    private Button highlightDisable;
    private TextView completeStatus;
    private Button completeEnable;
    private Button completeDisable;

    private TextView qwenStatus;
    private Button qwenSetup;
    private Button qwenStart;
    private Button qwenStop;
    private Button qwenChat;
    private Button qwenRemove;
    private Button qwenDeleteModel;

    private PlusAddons.Release latest;
    private boolean loading;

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

        root.addView(PlusUi.title(this, th("ส่วนเสริม", "Add-ons")));
        root.addView(PlusUi.body(this, th(
            "ติดตั้งเครื่องมือเสริมด้วยการกดครั้งเดียว ไฟล์ดาวน์โหลดจาก GitHub Releases ของ TermuxPlus "
                + "และตรวจ SHA-256 ก่อนติดตั้งทุกครั้ง",
            "Install optional tools with one tap. Files come from the TermuxPlus GitHub Releases "
                + "and their SHA-256 is verified before every install."), PlusUi.MUTED));
        root.addView(PlusUi.gap(this, 8));

        LinearLayout card = PlusUi.card(this);
        card.addView(PlusUi.heading(this, "OpenCode v2"));
        card.addView(PlusUi.body(this, th(
            "ผู้ช่วยเขียนโค้ดด้วย AI ในเทอร์มินัล (native บน Android arm64 ไม่ต้องใช้ PRoot หรือ glibc) "
                + "ใช้คำสั่ง opencode",
            "AI coding assistant for the terminal (native on Android arm64, no PRoot or glibc). "
                + "Run it with the opencode command."), PlusUi.MUTED));
        card.addView(PlusUi.gap(this, 6));
        installedView = PlusUi.body(this, "", PlusUi.MUTED);
        latestView = PlusUi.body(this, "", PlusUi.MUTED);
        card.addView(installedView);
        card.addView(latestView);
        card.addView(PlusUi.gap(this, 8));

        installButton = PlusUi.button(this, com.termux.R.drawable.ic_px_plus, "", v -> onInstallClicked());
        openButton = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_terminal,
            th("เปิด opencode", "Open opencode"), v -> runInTerminal("opencode", "OpenCode"));
        removeButton = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder,
            th("ถอนการติดตั้ง", "Uninstall"), v -> confirmUninstall());
        notesButton = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_sparkle,
            th("ดูรายละเอียดรุ่น", "Release notes"), v -> openReleasePage());
        card.addView(installButton);
        card.addView(openButton);
        card.addView(PlusUi.twoButtons(this, removeButton, notesButton));
        root.addView(card);

        root.addView(PlusUi.body(this, th(
            "โหลดรุ่นทางการจาก anomalyco/opencode (รันผ่าน glibc-runner) ใช้พื้นที่ประมาณ 700 MB ระหว่างติดตั้ง และต้องใช้ Android 9 ขึ้นไป ข้อมูลแชทและการตั้งค่าจะไม่ถูกลบเมื่อถอนการติดตั้ง",
            "Downloads the official build from anomalyco/opencode (runs through glibc-runner). Needs about 700 MB while installing and Android 9 or newer. Chats and settings are kept when you uninstall."),
            PlusUi.MUTED));

        // ------------------------------------------------------------------ code highlighting
        root.addView(PlusUi.gap(this, 8));
        LinearLayout hl = PlusUi.card(this);
        hl.addView(PlusUi.heading(this, th("ไฮไลต์โค้ด (nano / vim)", "Code highlighting (nano / vim)")));
        hl.addView(PlusUi.body(this, th(
            "เปิดสีโค้ดใน nano และ vim ติดตั้งสองโปรแกรมนี้ให้ และเพิ่มค่าลง ~/.nanorc กับ ~/.vimrc "
                + "เฉพาะบล็อกของ TermuxPlus ปิดแล้วค่าเดิมของคุณยังอยู่",
            "Turns on syntax colors in nano and vim. Installs both editors and adds a marked block to "
                + "~/.nanorc and ~/.vimrc only. Turning it off keeps the rest of your config."), PlusUi.MUTED));
        highlightStatus = PlusUi.body(this, "", PlusUi.MUTED);
        hl.addView(highlightStatus);
        hl.addView(PlusUi.gap(this, 8));
        highlightEnable = PlusUi.button(this, com.termux.R.drawable.ic_px_sparkle, "",
            v -> runInTerminal(PlusAddons.highlightEnableCommand(), th("กำลังเปิดไฮไลต์โค้ด", "Enabling code highlighting")));
        highlightDisable = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder,
            th("ปิดไฮไลต์โค้ด", "Turn off highlighting"),
            v -> runInTerminal(PlusAddons.highlightDisableCommand(), th("กำลังปิดไฮไลต์โค้ด", "Disabling code highlighting")));
        hl.addView(highlightEnable);
        hl.addView(highlightDisable);
        root.addView(hl);

        // ------------------------------------------------------------------ auto-complete
        root.addView(PlusUi.gap(this, 8));
        LinearLayout ac = PlusUi.card(this);
        ac.addView(PlusUi.heading(this, th("เติมโค้ดอัตโนมัติและแนะนำโค้ด", "Auto-complete & suggestions")));
        ac.addView(PlusUi.body(this, th(
            "vim: มีรายการแนะนำเด้งขึ้นขณะพิมพ์ (Tab/Shift+Tab เลือก, Enter ยอมรับ, Ctrl+X แล้ว Ctrl+O ดูคำสงวนของภาษา) "
                + "เชลล์: กด Tab เติมคำสั่ง/ตัวเลือก ไม่สนตัวพิมพ์เล็กใหญ่ และพิมพ์ต้นคำสั่งแล้วกดลูกศรขึ้น/ลงเพื่อค้นประวัติ "
                + "(nano ไม่มีระบบเติมอัตโนมัติในตัว)",
            "vim: suggestions pop up as you type (Tab/Shift+Tab to pick, Enter to accept, Ctrl+X then Ctrl+O for the "
                + "language's keywords). Shell: Tab completes commands/options case-insensitively, and Up/Down search "
                + "the history by what you typed. (nano has no built-in auto-complete.)"), PlusUi.MUTED));
        completeStatus = PlusUi.body(this, "", PlusUi.MUTED);
        ac.addView(completeStatus);
        ac.addView(PlusUi.gap(this, 8));
        completeEnable = PlusUi.button(this, com.termux.R.drawable.ic_px_bolt, "",
            v -> runInTerminal(PlusAddons.completeEnableCommand(), th("กำลังเปิดเติมโค้ดอัตโนมัติ", "Enabling auto-complete")));
        completeDisable = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder,
            th("ปิดเติมโค้ดอัตโนมัติ", "Turn off auto-complete"),
            v -> runInTerminal(PlusAddons.completeDisableCommand(), th("กำลังปิดเติมโค้ดอัตโนมัติ", "Disabling auto-complete")));
        ac.addView(completeEnable);
        ac.addView(completeDisable);
        root.addView(ac);

        // ------------------------------------------------------------------ Qwen AI (on-device)
        root.addView(PlusUi.gap(this, 8));
        LinearLayout qw = PlusUi.card(this);
        qw.addView(PlusUi.heading(this, th("Qwen AI บนเครื่อง", "Qwen AI on this device")));
        qw.addView(PlusUi.body(this, th(
            "โมเดล Qwen2.5-Coder 1.5B (q4_k_m) รันในเครื่องด้วย llama.cpp ไม่ส่งโค้ดออกอินเทอร์เน็ต "
                + "ติดตั้งแล้วใช้คำสั่ง qwenai commit / review / pr / ask / chat ในเทอร์มินัล",
            "Qwen2.5-Coder 1.5B (q4_k_m) runs locally through llama.cpp, so your code never leaves the phone. "
                + "After installing, use qwenai commit / review / pr / ask / chat in the terminal."), PlusUi.MUTED));
        qwenStatus = PlusUi.body(this, "", PlusUi.MUTED);
        qw.addView(qwenStatus);
        qw.addView(PlusUi.gap(this, 8));
        qwenSetup = PlusUi.button(this, com.termux.R.drawable.ic_px_plus, "", v -> onQwenSetupClicked());
        qwenStart = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt,
            th("เริ่มโมเดล", "Start model"), v -> runInTerminal(PlusQwen.startCommand(), th("กำลังเปิด Qwen AI", "Starting Qwen AI")));
        qwenStop = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder,
            th("หยุดโมเดล (คืน RAM)", "Stop model (free RAM)"), v -> runInTerminal(PlusQwen.stopCommand(), th("กำลังปิด Qwen AI", "Stopping Qwen AI")));
        qwenChat = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_terminal,
            th("คุยกับโมเดล", "Chat with the model"), v -> runInTerminal(PlusQwen.chatCommand(), "Qwen AI"));
        qwenRemove = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder,
            th("ถอนการติดตั้ง", "Uninstall"), v -> confirmQwenUninstall());
        qwenDeleteModel = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder,
            th("ลบไฟล์โมเดล", "Delete model file"), v -> confirmQwenDeleteModel());
        qw.addView(qwenSetup);
        qw.addView(PlusUi.twoButtons(this, qwenStart, qwenStop));
        qw.addView(qwenChat);
        qw.addView(PlusUi.twoButtons(this, qwenRemove, qwenDeleteModel));
        root.addView(qw);
        root.addView(PlusUi.body(this, th(
            "ต้องใช้พื้นที่ราว 1.5 GB (โมเดลราว 1 GB) และ RAM ว่างราว 2 GB ถ้าเครื่องค้างให้กด หยุดโมเดล "
                + "ดาวน์โหลดโมเดลใหม่ได้ต่อจากที่หลุดเมื่อสั่งซ้ำ",
            "Needs about 1.5 GB of storage (the model is ~1 GB) and about 2 GB of free RAM. Press Stop model if the "
                + "phone slows down. An interrupted model download resumes when you run it again."), PlusUi.MUTED));

        renderState();
        loadLatest();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderState();
    }

    private void loadLatest() {
        loading = true;
        renderState();
        PlusAddons.fetchLatest((release, error) -> {
            if (isFinishing() || isDestroyed()) return;
            loading = false;
            latest = release;
            if (error != null) {
                latestView.setText(th("เช็กรุ่นล่าสุดไม่ได้: ", "Could not check the latest version: ") + error);
                latestView.setTextColor(PlusUi.AMBER);
                installButton.setText(th("ลองเช็กอีกครั้ง", "Retry"));
                installButton.setEnabled(true);
                return;
            }
            renderState();
        });
    }

    private void renderState() {
        if (installedView == null) return;
        String installed = PlusAddons.installedVersion();

        if (installed == null) {
            installedView.setText(th("สถานะ: ยังไม่ได้ติดตั้ง", "Status: not installed"));
            installedView.setTextColor(PlusUi.MUTED);
        } else if (PlusAddons.UNKNOWN_VERSION.equals(installed)) {
            installedView.setText(th("สถานะ: ติดตั้งแล้ว (ไม่ทราบรุ่น — ติดตั้งจากที่อื่น)",
                "Status: installed (unknown version — installed elsewhere)"));
            installedView.setTextColor(PlusUi.AMBER);
        } else {
            installedView.setText(th("สถานะ: ติดตั้งแล้ว v", "Status: installed v") + installed);
            installedView.setTextColor(PlusUi.GREEN);
        }

        if (loading) {
            latestView.setText(th("รุ่นล่าสุด: กำลังตรวจสอบ...", "Latest: checking..."));
            latestView.setTextColor(PlusUi.MUTED);
        } else if (latest != null) {
            String size = latest.archiveSize > 0 ? " · " + PlusSetup.humanSize(latest.archiveSize) : "";
            latestView.setText(th("รุ่นล่าสุด: v", "Latest: v") + latest.version + size);
            latestView.setTextColor(PlusUi.TEXT);
        }

        boolean upToDate = installed != null && latest != null
            && !PlusAddons.UNKNOWN_VERSION.equals(installed)
            && !PlusUpdater.isNewer(latest.version, installed);
        String label;
        if (installed == null) {
            label = th("ติดตั้ง OpenCode v2", "Install OpenCode v2");
        } else if (upToDate) {
            label = th("ติดตั้งทับ (เป็นรุ่นล่าสุดแล้ว)", "Reinstall (already up to date)");
        } else {
            label = th("อัปเดตเป็นรุ่นล่าสุด", "Update to the latest version");
        }
        if (latest == null && !loading) {
            label = th("ลองเช็กอีกครั้ง", "Retry");
        }
        installButton.setText(label);
        installButton.setEnabled(!loading);

        boolean highlight = PlusAddons.isHighlightEnabled();
        highlightStatus.setText(highlight ? th("สถานะ: เปิดอยู่", "Status: on") : th("สถานะ: ปิดอยู่", "Status: off"));
        highlightStatus.setTextColor(highlight ? PlusUi.GREEN : PlusUi.MUTED);
        highlightEnable.setText(highlight ? th("ตั้งค่าใหม่ / ติดตั้งซ้ำ", "Re-apply / reinstall")
            : th("เปิดไฮไลต์โค้ด", "Turn on highlighting"));
        highlightDisable.setEnabled(highlight);

        boolean complete = PlusAddons.isCompleteEnabled();
        completeStatus.setText(complete ? th("สถานะ: เปิดอยู่", "Status: on") : th("สถานะ: ปิดอยู่", "Status: off"));
        completeStatus.setTextColor(complete ? PlusUi.GREEN : PlusUi.MUTED);
        completeEnable.setText(complete ? th("ตั้งค่าใหม่ / ติดตั้งซ้ำ", "Re-apply / reinstall")
            : th("เปิดเติมโค้ดอัตโนมัติ", "Turn on auto-complete"));
        completeDisable.setEnabled(complete);

        boolean present = installed != null;
        openButton.setEnabled(present);
        removeButton.setEnabled(present);
        notesButton.setEnabled(latest != null);
        renderQwen();
    }

    private void renderQwen() {
        if (qwenStatus == null) return;
        boolean helper = PlusQwen.isInstalled();
        boolean model = PlusQwen.isModelInstalled();
        boolean partial = !model && PlusQwen.isModelPartial();
        String modelText = model
            ? th("พร้อมใช้ (", "ready (") + PlusSetup.humanSize(PlusQwen.modelSize()) + ")"
            : partial ? th("ดาวน์โหลดค้างอยู่ สั่งซ้ำเพื่อโหลดต่อ", "partial download, run again to resume")
            : th("ยังไม่มี", "not downloaded");
        qwenStatus.setText(
            th("ตัวช่วย: ", "Helper: ") + (helper ? th("ติดตั้งแล้ว", "installed") : th("ยังไม่ได้ติดตั้ง", "not installed"))
            + "\nllama.cpp: " + (PlusQwen.isLlamaServerInstalled() ? th("ติดตั้งแล้ว", "installed") : th("ยังไม่ได้ติดตั้ง", "not installed"))
            + th("\nโมเดล: ", "\nModel: ") + modelText);
        qwenStatus.setTextColor(helper && model ? PlusUi.GREEN : PlusUi.MUTED);
        qwenSetup.setEnabled(true);
        qwenSetup.setText(!helper ? th("ติดตั้งและโหลดโมเดล", "Install and download model")
            : model ? th("ติดตั้งตัวช่วยซ้ำ / อัปเดต", "Reinstall / update helper")
            : th("โหลดโมเดลต่อ", "Download model"));
        boolean ready = helper && model && PlusQwen.isLlamaServerInstalled();
        qwenStart.setEnabled(ready);
        qwenStop.setEnabled(helper);
        qwenChat.setEnabled(ready);
        qwenRemove.setEnabled(helper);
        qwenDeleteModel.setEnabled(model || partial);
    }

    private void onQwenSetupClicked() {
        if (Build.VERSION.SDK_INT < 28 || !"arm64-v8a".equals(Build.SUPPORTED_ABIS[0])) {
            Toast.makeText(this, th("Qwen AI ต้องใช้เครื่อง arm64 และ Android 9 ขึ้นไป",
                "Qwen AI needs an arm64 device on Android 9 or newer"), Toast.LENGTH_LONG).show();
            return;
        }
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, th("ติดตั้ง Termux ก่อนโดยเปิด Terminal หนึ่งครั้ง",
                "Open Terminal once to finish the bootstrap install first"), Toast.LENGTH_LONG).show();
            return;
        }
        qwenSetup.setEnabled(false);
        PlusQwen.installFiles(this, (ok, message) -> {
            if (isFinishing() || isDestroyed()) return;
            renderQwen();
            if (!ok) {
                Toast.makeText(this, th("ติดตั้งตัวช่วยไม่สำเร็จ: ", "Could not install the helper: ") + message,
                    Toast.LENGTH_LONG).show();
                return;
            }
            runInTerminal(PlusQwen.setupCommand(), th("กำลังติดตั้ง Qwen AI", "Installing Qwen AI"));
        });
    }

    private void confirmQwenUninstall() {
        new AlertDialog.Builder(this)
            .setTitle(th("ถอนการติดตั้ง Qwen AI?", "Uninstall Qwen AI?"))
            .setMessage(th("ลบคำสั่ง qwenai ออก ไฟล์โมเดลยังอยู่ (ลบแยกได้)",
                "This removes the qwenai command. The model file is kept (delete it separately)."))
            .setPositiveButton(th("ถอนการติดตั้ง", "Uninstall"),
                (d, w) -> runInTerminal(PlusQwen.uninstallCommand(), th("กำลังถอน Qwen AI", "Removing Qwen AI")))
            .setNegativeButton(th("ยกเลิก", "Cancel"), null)
            .show();
    }

    private void confirmQwenDeleteModel() {
        new AlertDialog.Builder(this)
            .setTitle(th("ลบไฟล์โมเดล?", "Delete the model file?"))
            .setMessage(th("ลบไฟล์ GGUF (ราว 1 GB) ถ้าจะใช้อีกต้องดาวน์โหลดใหม่",
                "This deletes the ~1 GB GGUF file. You will need to download it again to use Qwen AI."))
            .setPositiveButton(th("ลบ", "Delete"),
                (d, w) -> runInTerminal(PlusQwen.deleteModelCommand(), th("กำลังลบโมเดล", "Deleting the model")))
            .setNegativeButton(th("ยกเลิก", "Cancel"), null)
            .show();
    }

    private void onInstallClicked() {
        if (latest == null) {
            loadLatest();
            return;
        }
        if (Build.VERSION.SDK_INT < 28) {
            Toast.makeText(this, th("OpenCode v2 ต้องใช้ Android 9 (API 28) ขึ้นไป",
                "OpenCode v2 needs Android 9 (API 28) or newer"), Toast.LENGTH_LONG).show();
            return;
        }
        runInTerminal(PlusAddons.installCommand(latest), th("กำลังติดตั้ง OpenCode v2", "Installing OpenCode v2"));
    }

    private void confirmUninstall() {
        new AlertDialog.Builder(this)
            .setTitle(th("ถอนการติดตั้ง OpenCode v2?", "Uninstall OpenCode v2?"))
            .setMessage(th("ลบโปรแกรม opencode ออกจากเครื่อง ข้อมูลแชทและการตั้งค่าจะไม่ถูกลบ",
                "This removes the opencode program. Your chats and settings are kept."))
            .setPositiveButton(th("ถอนการติดตั้ง", "Uninstall"),
                (d, w) -> runInTerminal(PlusAddons.uninstallCommand(), th("กำลังถอน OpenCode v2", "Removing OpenCode v2")))
            .setNegativeButton(th("ยกเลิก", "Cancel"), null)
            .show();
    }

    private void openReleasePage() {
        String url = latest != null ? latest.pageUrl : PlusAddons.RELEASES_PAGE;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    private void runInTerminal(String command, String label) {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, th("ติดตั้ง Termux ก่อนโดยเปิด Terminal หนึ่งครั้ง",
                "Open Terminal once to finish the bootstrap install first"), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            PlusSetup.runInTerminalSession(this, command, label);
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, th("เปิด Terminal แล้วรันคำสั่งด้วยตัวเอง: ", "Open Terminal and run: ") + command,
                Toast.LENGTH_LONG).show();
        }
    }
}
