package com.termux.plus;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.shared.termux.TermuxConstants;

public class PlusHomeActivity extends PlusBaseActivity {

    private TextView bootstrapStatus;
    private TextView apiStatus;
    private TextView bootStatus;
    private TextView permissionStatus;
    private TextView batteryStatus;
    private LinearLayout progressHolder;

    private String th(String th, String en) {
        return PlusLocale.isThai(this) ? th : en;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);

        root.addView(PlusUi.logoTitle(this, "TermuxPlus"));
        root.addView(PlusUi.body(this, th(
            "Terminal • API • Boot รวมอยู่ในแอปเดียว",
            "Terminal • API • Boot in a single app"), PlusUi.MUTED));
        root.addView(PlusUi.gap(this, 10));
        root.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_terminal,
            th("เปิด Terminal", "Open Terminal"), v -> openTerminal()));
        root.addView(PlusUi.gap(this, 6));

        // ------------------------------------------------------------------ mascot
        root.addView(PlusUi.mascotCard(this, "TermuxPlus · " + th("เพื่อนคู่ Terminal ของคุณ", "Your Terminal Buddy"), 144));

        // ------------------------------------------------------------------ status card
        LinearLayout statusCard = PlusUi.card(this);
        statusCard.addView(PlusUi.heading(this, th("สถานะการตั้งค่า", "Setup status")));
        bootstrapStatus = PlusUi.body(this, "", PlusUi.MUTED);
        apiStatus = PlusUi.body(this, "", PlusUi.MUTED);
        bootStatus = PlusUi.body(this, "", PlusUi.MUTED);
        permissionStatus = PlusUi.body(this, "", PlusUi.MUTED);
        batteryStatus = PlusUi.body(this, "", PlusUi.MUTED);
        statusCard.addView(bootstrapStatus);
        statusCard.addView(apiStatus);
        statusCard.addView(bootStatus);
        statusCard.addView(permissionStatus);
        statusCard.addView(batteryStatus);
        progressHolder = new LinearLayout(this);
        progressHolder.setOrientation(LinearLayout.VERTICAL);
        statusCard.addView(progressHolder);
        statusCard.addView(PlusUi.gap(this, 8));
        Button refresh = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_check, th("ตรวจสอบและซ่อมแซม", "Check & repair"), v -> refreshStatus(true));
        statusCard.addView(refresh);
        root.addView(statusCard);

        // ------------------------------------------------------------------ main actions
        LinearLayout actions = PlusUi.card(this);
        actions.addView(PlusUi.heading(this, th("เมนูหลัก", "Main menu")));
        actions.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt, th("API ทั้งหมด", "API playground"), v -> startActivity(new Intent(this, PlusApiActivity.class))),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_play, th("สคริปต์ Boot", "Boot scripts"), v -> startActivity(new Intent(this, PlusBootActivity.class)))));
        actions.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_lock, th("จัดการสิทธิ์", "Permissions"), v -> startActivity(new Intent(this, PlusPermissionsActivity.class))),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_gear, th("ตั้งค่า", "Settings"), v -> startActivity(new Intent(this, PlusSettingsActivity.class)))));
        actions.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, th("โปรเจกต์ / GitHub", "Projects / GitHub"), v -> startActivity(new Intent(this, PlusProjectsActivity.class))),
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_plus, th("ส่วนเสริม", "Add-ons"), v -> startActivity(new Intent(this, PlusAddonsActivity.class)))));
        root.addView(actions);

        // ------------------------------------------------------------------ in-place updater
        LinearLayout updateCard = PlusUi.card(this);
        updateCard.addView(PlusUi.heading(this, th("อัปเดต TermuxPlus", "TermuxPlus updater")));
        TextView updateStatus = PlusUi.body(this,
            th("ตรวจสอบรุ่นใหม่และติดตั้งทับรุ่นเดิม โดยเก็บข้อมูลผู้ใช้ไว้",
               "Check for a new release and install over the current app while preserving user data"),
            PlusUi.MUTED);
        updateCard.addView(updateStatus);
        updateCard.addView(PlusUi.gap(this, 6));
        Button updateButton = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_check,
            th("ตรวจสอบและอัปเดต", "Check for updates"), v -> {
                if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                    Intent permissionIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                    startActivity(permissionIntent);
                    updateStatus.setText(th("อนุญาตติดตั้งแอปจากแหล่งนี้ แล้วกดอัปเดตอีกครั้ง",
                        "Allow installs from this source, then tap Check for updates again."));
                    return;
                }
                updateButtonSafeDisable(v);
                PlusUpdater.checkAndDownload(this, new PlusUpdater.Listener() {
                    private boolean alive() { return !isFinishing() && !isDestroyed(); }
                    @Override public void onStatus(String message, int percent) {
                        if (alive()) updateStatus.setText(message);
                    }
                    @Override public void onUpToDate(String message) {
                        if (!alive()) return;
                        updateStatus.setText(message);
                        v.setEnabled(true);
                    }
                    @Override public void onError(String message) {
                        if (!alive()) return;
                        updateStatus.setText(th("อัปเดตไม่สำเร็จ: ", "Update failed: ") + message);
                        v.setEnabled(true);
                    }
                    @Override public void onReadyToInstall() {
                        if (!alive()) return;
                        updateStatus.setText(th("ส่งคำขอติดตั้งแล้ว โปรดยืนยันในหน้าต่าง Android",
                            "Installer opened. Confirm the Android installation prompt."));
                        v.setEnabled(true);
                    }
                });
            });
        updateCard.addView(updateButton);
        root.addView(updateCard);

        // ------------------------------------------------------------------ quick actions
        LinearLayout quick = PlusUi.card(this);
        quick.addView(PlusUi.heading(this, th("คำสั่งด่วน", "Quick actions")));
        quick.addView(PlusUi.body(this, th(
            "คำสั่งจะรันในเซสชัน Terminal ของคุณ",
            "Commands run inside your Termux terminal session"), PlusUi.MUTED));
        quick.addView(PlusUi.gap(this, 6));
        addQuickAction(quick, th("อัปเดตแพ็กเกจทั้งหมด", "Update all packages"),
            "pkg update -y && pkg upgrade -y", th("กำลังอัปเดตแพ็กเกจ", "Updating packages"));
        addQuickAction(quick, th("ติดตั้งเครื่องมือพื้นฐาน", "Install essential tools"),
            "pkg install -y git curl wget nano openssh", th("กำลังติดตั้งเครื่องมือพื้นฐาน", "Installing essential tools"));
        addQuickAction(quick, th("ตั้งค่าพื้นที่เก็บข้อมูล", "Set up shared storage"),
            "termux-setup-storage", th("กำลังตั้งค่าพื้นที่เก็บข้อมูล", "Setting up storage"));
        addQuickAction(quick, th("เปิด SSH server", "Start SSH server"),
            "pkg install -y openssh && { [ -s ~/.ssh/authorized_keys ] || passwd; } && sshd && "
                + "echo \"SSH พร้อมแล้ว / ready: ssh -p 8022 $(whoami)@<IP>\"",
            th("กำลังเปิด SSH", "Starting SSH"));
        root.addView(quick);

        // ------------------------------------------------------------------ about
        LinearLayout about = PlusUi.card(this);
        about.addView(PlusUi.heading(this, th("เกี่ยวกับ TermuxPlus", "About TermuxPlus")));
        about.addView(PlusUi.body(this, th(
            "TermuxPlus รวม Termux, Termux:API และ Termux:Boot ไว้ใน APK เดียว ปรับ UI ให้ใช้งานง่ายขึ้น "
                + "และต้องติดตั้งแทน Termux เดิม (package com.termux)",
            "TermuxPlus bundles Termux, Termux:API and Termux:Boot into one APK with a friendlier UI. "
                + "It replaces the official Termux package (com.termux)."), PlusUi.MUTED));
        about.addView(PlusUi.gap(this, 6));
        Button project = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, th("เปิดหน้าโปรเจกต์", "Open project page"),
            v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SPFT-section/TermuxPlus")));
                } catch (Exception e) {
                    Toast.makeText(this, "https://github.com/SPFT-section/TermuxPlus", Toast.LENGTH_LONG).show();
                }
            });
        about.addView(project);
        root.addView(about);

        setContentView(scroll);

        showFirstRunNotice();
        refreshStatus(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus(false);
    }

    private void updateButtonSafeDisable(View view) {
        view.setEnabled(false);
    }

    private void addQuickAction(LinearLayout parent, String label, String command, String toast) {
        Button button = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_sparkle, label, v -> runInTerminal(command, toast));
        parent.addView(button);
    }

    private void openTerminal() {
        try {
            Intent intent = new Intent();
            intent.setClassName(this, "com.termux.app.TermuxActivity");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, e.toString(), Toast.LENGTH_LONG).show();
        }
    }

    private void runInTerminal(String command, String toast) {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, th("ติดตั้ง Termux ก่อนโดยเปิด Terminal หนึ่งครั้ง",
                "Open Terminal once to finish the bootstrap install first"), Toast.LENGTH_LONG).show();
            openTerminal();
            return;
        }
        try {
            PlusSetup.runInTerminalSession(this, command, toast);
            Toast.makeText(this, toast, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, th("เปิด Terminal แล้วรันคำสั่งด้วยตัวเอง: ", "Open Terminal and run: ") + command,
                Toast.LENGTH_LONG).show();
            openTerminal();
        }
    }

    private boolean apiRepairRunning = false;

    private void refreshStatus(final boolean repair) {
        // The checks read up to 8 MB of files, so they run on the background executor.
        PlusSetup.loadStatus(status -> {
            if (isFinishing() || isDestroyed()) return;
            applyStatus(status, repair);
        });
    }

    private void applyStatus(PlusSetup.Status status, boolean repair) {
        boolean bootstrap = status.bootstrap;
        bootstrapStatus.setText(th("Bootstrap: ", "Bootstrap: ")
            + (bootstrap ? th("ติดตั้งแล้ว", "installed") : th("ยังไม่ได้ติดตั้ง — เปิด Terminal", "not installed — open Terminal")));
        bootstrapStatus.setTextColor(bootstrap ? PlusUi.GREEN : PlusUi.RED);

        boolean api = status.apiInstalled;
        boolean patched = status.apiPatched;
        if (!bootstrap) {
            apiStatus.setText(th("TermuxPlus API: รอ bootstrap", "TermuxPlus API: waiting for bootstrap"));
            apiStatus.setTextColor(PlusUi.MUTED);
        } else if (patched) {
            apiStatus.setText(th("TermuxPlus API: พร้อมใช้งาน (57 คำสั่ง)", "TermuxPlus API: ready (57 commands)"));
            apiStatus.setTextColor(PlusUi.GREEN);
        } else if (api) {
            apiStatus.setText(th("TermuxPlus API: ต้องซ่อมแซม (พบแพ็กเกจเวอร์ชันอื่น)", "TermuxPlus API: needs repair (different package found)"));
            apiStatus.setTextColor(PlusUi.AMBER);
        } else {
            apiStatus.setText(th("TermuxPlus API: กำลังติดตั้ง...", "TermuxPlus API: installing..."));
            apiStatus.setTextColor(PlusUi.AMBER);
        }

        int bootCount = status.bootScripts;
        bootStatus.setText(th("สคริปต์ตอนเปิดเครื่อง: ", "Boot scripts: ") + bootCount);
        bootStatus.setTextColor(bootCount > 0 ? PlusUi.GREEN : PlusUi.MUTED);

        int granted = countGrantedCorePermissions();
        permissionStatus.setText(th("สิทธิ์หลักที่ให้แล้ว: ", "Core permissions granted: ") + granted + "/6");
        permissionStatus.setTextColor(granted >= 4 ? PlusUi.GREEN : PlusUi.AMBER);

        boolean ignoring = false;
        if (Build.VERSION.SDK_INT >= 23) {
            PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
            ignoring = powerManager != null && powerManager.isIgnoringBatteryOptimizations(getPackageName());
        }
        batteryStatus.setText(th("ประหยัดแบตเตอรี่: ", "Battery optimization: ")
            + (ignoring ? th("ปิดให้แล้ว (แนะนำ)", "disabled (recommended)") : th("ยังเปิดอยู่ — อาจทำให้เซสชันถูกฆ่า", "still enabled — sessions may be killed")));
        batteryStatus.setTextColor(ignoring ? PlusUi.GREEN : PlusUi.AMBER);

        int okCount = (bootstrap ? 1 : 0) + (patched ? 1 : 0) + (bootCount > 0 ? 1 : 0)
            + (granted >= 4 ? 1 : 0) + (ignoring ? 1 : 0);
        progressHolder.removeAllViews();
        progressHolder.addView(PlusUi.progress(this, okCount, 5));

        // Only install/repair when something is actually missing, and never twice at once.
        // (Before, every onResume re-ran the installer check.)
        if (bootstrap && !patched && !apiRepairRunning) {
            apiRepairRunning = true;
            PlusSetup.ensureApiPackage(this, (ok, message) -> {
                apiRepairRunning = false;
                if (isFinishing() || isDestroyed()) return;
                apiStatus.setText("TermuxPlus API: " + message);
                apiStatus.setTextColor(ok ? PlusUi.GREEN : PlusUi.RED);
            });
        } else if (repair && bootstrap && patched) {
            Toast.makeText(this, th("ทุกอย่างปกติ ไม่ต้องซ่อมแซม", "Everything looks fine, nothing to repair"),
                Toast.LENGTH_SHORT).show();
        }

        if (repair && !bootstrap) {
            openTerminal();
        }
    }

    private int countGrantedCorePermissions() {
        if (Build.VERSION.SDK_INT < 23) return 6;
        String[] permissions = new String[]{
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_SMS
        };
        int granted = 0;
        for (String permission : permissions) {
            if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) granted++;
        }
        return granted;
    }

    private void showFirstRunNotice() {
        if (PlusLocale.prefs(this).getBoolean("first_run_notice", false)) return;
        PlusLocale.prefs(this).edit().putBoolean("first_run_notice", true).apply();
        new AlertDialog.Builder(this)
            .setTitle(th("ยินดีต้อนรับสู่ TermuxPlus", "Welcome to TermuxPlus"))
            .setMessage(th(
                "แอปนี้รวม Terminal, Termux:API และ Termux:Boot ไว้ในตัวเดียว\n\n"
                    + "สำคัญ: TermuxPlus ใช้ package com.termux จึงติดตั้งคู่กับ Termux เดิมไม่ได้ "
                    + "และข้อมูลใน Termux เดิมจะไม่ถูกย้ายมาโดยอัตโนมัติ\n\n"
                    + "เริ่มต้นด้วยการเปิด Terminal หนึ่งครั้งเพื่อติดตั้ง bootstrap แล้วกลับมาที่หน้านี้",
                "This app bundles Terminal, Termux:API and Termux:Boot.\n\n"
                    + "Important: TermuxPlus uses the com.termux package, so it cannot be installed next to "
                    + "the official Termux app and existing Termux data is not migrated automatically.\n\n"
                    + "Start by opening Terminal once to install the bootstrap, then come back here."))
            .setPositiveButton(th("เปิด Terminal", "Open Terminal"), (d, w) -> openTerminal())
            .setNegativeButton(th("ไว้ก่อน", "Later"), null)
            .show();
    }
}
