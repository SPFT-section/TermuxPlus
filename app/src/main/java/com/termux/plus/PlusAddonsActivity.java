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
            "OpenCode ใช้พื้นที่ประมาณ 200 MB และต้องใช้ Android 9 ขึ้นไป ข้อมูลแชทและการตั้งค่าจะไม่ถูกลบเมื่อถอนการติดตั้ง",
            "OpenCode needs about 200 MB and Android 9 or newer. Chats and settings are kept when you uninstall."),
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
