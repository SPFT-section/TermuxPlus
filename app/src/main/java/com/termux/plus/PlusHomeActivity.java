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
import android.widget.LinearLayout;
import android.widget.ScrollView;

public class PlusHomeActivity extends PlusBaseActivity {

    private PlusUi.StatusRow bootstrapRow;
    private PlusUi.StatusRow apiRow;
    private PlusUi.StatusRow bootRow;
    private PlusUi.StatusRow permissionRow;
    private PlusUi.StatusRow batteryRow;

    /** Packages still missing for termux-api, filled by the last status check. */
    private volatile String missingDependencies = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);

        root.addView(PlusUi.title(this, "TermuxPlus"));
        root.addView(PlusUi.subtitle(this, th(
            "Terminal, API และ Boot ในแอปเดียว",
            "Terminal, API and Boot in one app")));

        root.addView(PlusUi.button(this, th("เปิด Terminal", "Open Terminal"), v -> openTerminal()));
        root.addView(PlusUi.gap(this, 10));

        // ---- status: every row opens the screen that fixes it
        root.addView(PlusUi.section(this, th("สถานะ", "Status")));
        LinearLayout status = PlusUi.panel(this);
        bootstrapRow = PlusUi.statusRow(this, "Bootstrap", v -> openTerminal());
        apiRow = PlusUi.statusRow(this, "Termux API", v -> onApiRowTapped());
        bootRow = PlusUi.statusRow(this, th("สคริปต์ตอนเปิดเครื่อง", "Boot scripts"),
            v -> startActivity(new Intent(this, PlusBootActivity.class)));
        permissionRow = PlusUi.statusRow(this, th("สิทธิ์", "Permissions"),
            v -> startActivity(new Intent(this, PlusPermissionsActivity.class)));
        batteryRow = PlusUi.statusRow(this, th("ประหยัดแบตเตอรี่", "Battery optimization"),
            v -> openBatterySettings());
        status.addView(bootstrapRow.view);
        status.addView(PlusUi.divider(this));
        status.addView(apiRow.view);
        status.addView(PlusUi.divider(this));
        status.addView(bootRow.view);
        status.addView(PlusUi.divider(this));
        status.addView(permissionRow.view);
        status.addView(PlusUi.divider(this));
        status.addView(batteryRow.view);
        root.addView(status);
        root.addView(PlusUi.outlineButton(this, th("ตรวจสอบและซ่อมแซม", "Check and repair"),
            v -> refreshStatus(true)));
        root.addView(PlusUi.gap(this, 10));

        // ---- tools
        root.addView(PlusUi.section(this, th("เครื่องมือ", "Tools")));
        LinearLayout tools = PlusUi.panel(this);
        tools.addView(PlusUi.listRow(this, th("ทดลองคำสั่ง API", "API playground"),
            th("รันคำสั่ง termux-* และดูผลลัพธ์ในแอป", "Run termux-* commands and read the output here"),
            v -> startActivity(new Intent(this, PlusApiActivity.class))));
        tools.addView(PlusUi.divider(this));
        tools.addView(PlusUi.listRow(this, th("สคริปต์ Boot", "Boot scripts"),
            th("สร้าง แก้ไข เปิด/ปิดสคริปต์ที่รันหลังบูต", "Create, edit and switch scripts that run after boot"),
            v -> startActivity(new Intent(this, PlusBootActivity.class))));
        tools.addView(PlusUi.divider(this));
        tools.addView(PlusUi.listRow(this, th("จัดการสิทธิ์", "Permissions"),
            th("ให้สิทธิ์ที่คำสั่ง API ต้องใช้", "Grant what the API commands need"),
            v -> startActivity(new Intent(this, PlusPermissionsActivity.class))));
        tools.addView(PlusUi.divider(this));
        tools.addView(PlusUi.listRow(this, th("ตั้งค่า", "Settings"),
            th("ภาษา ซ่อมแซม และตั้งค่า Terminal", "Language, repair and Terminal settings"),
            v -> startActivity(new Intent(this, PlusSettingsActivity.class))));
        root.addView(tools);

        // ---- quick actions (run in a visible terminal session)
        root.addView(PlusUi.section(this, th("คำสั่งด่วน", "Quick actions")));
        LinearLayout quick = PlusUi.panel(this);
        addQuick(quick, th("อัปเดตแพ็กเกจทั้งหมด", "Update all packages"),
            "pkg update -y && pkg upgrade -y");
        quick.addView(PlusUi.divider(this));
        addQuick(quick, th("ติดตั้งเครื่องมือพื้นฐาน", "Install essential tools"),
            "pkg install -y git curl wget nano openssh");
        quick.addView(PlusUi.divider(this));
        addQuick(quick, th("ตั้งค่าพื้นที่เก็บข้อมูลร่วม", "Set up shared storage"),
            "termux-setup-storage");
        quick.addView(PlusUi.divider(this));
        addQuick(quick, th("เปิด SSH server", "Start SSH server"),
            "pkg install -y openssh && sshd && echo \"sshd: port 8022, user: $(whoami)\"");
        root.addView(quick);
        root.addView(PlusUi.mutedText(this, th(
            "คำสั่งด่วนจะเปิดเซสชันใหม่ใน Terminal ให้เห็นผลลัพธ์",
            "Quick actions open a new Terminal session so you can see the output")));
        root.addView(PlusUi.gap(this, 18));

        // ---- about
        root.addView(PlusUi.mutedText(this, th(
            "TermuxPlus รวม Termux, Termux:API และ Termux:Boot ไว้ใน APK เดียว ใช้ package com.termux "
                + "จึงติดตั้งคู่กับ Termux ตัวจริงไม่ได้",
            "TermuxPlus bundles Termux, Termux:API and Termux:Boot in one APK. It uses the com.termux "
                + "package, so it cannot be installed next to the official Termux.")));
        root.addView(PlusUi.gap(this, 6));
        root.addView(PlusUi.outlineButton(this, th("เปิดหน้าโปรเจกต์", "Open project page"),
            v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/SPFT-section/TermuxPlus")))));

        setContentView(scroll);
        showFirstRunNotice();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus(false);
    }

    private void addQuick(LinearLayout parent, String label, String command) {
        parent.addView(PlusUi.listRow(this, label, null, v -> runInTerminal(label, command)));
    }

    private void openTerminal() {
        try {
            Intent intent = new Intent();
            intent.setClassName(this, "com.termux.app.TermuxActivity");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            toast(e.toString());
        }
    }

    private void runInTerminal(String label, String command) {
        if (!PlusSetup.isBootstrapInstalled()) {
            toast(th("เปิด Terminal หนึ่งครั้งเพื่อติดตั้ง bootstrap ก่อน",
                "Open Terminal once to finish the bootstrap install first"));
            openTerminal();
            return;
        }
        if (!PlusSetup.runInTerminal(this, label, command)) {
            toast(th("เริ่มคำสั่งไม่สำเร็จ ลองเปิด Terminal แล้วพิมพ์เอง: ", "Could not start it. Open Terminal and run: ")
                + command);
            openTerminal();
        }
    }

    private void onApiRowTapped() {
        if (!missingDependencies.isEmpty()) {
            final String deps = missingDependencies;
            new AlertDialog.Builder(this)
                .setTitle(th("ติดตั้งแพ็กเกจที่ขาด", "Install missing packages"))
                .setMessage(th("คำสั่ง termux-* ต้องใช้: ", "The termux-* commands need: ") + deps)
                .setPositiveButton(th("ติดตั้ง", "Install"), (d, w) ->
                    runInTerminal(th("ติดตั้งแพ็กเกจที่ขาด", "Install missing packages"), "pkg install -y " + deps))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        } else {
            refreshStatus(true);
        }
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                toast(e.toString());
            }
        }
    }

    private void refreshStatus(final boolean repair) {
        // Cheap, main-thread safe checks first.
        int granted = countGrantedCorePermissions();
        permissionRow.set(th("ให้สิทธิ์หลักแล้ว ", "Core permissions granted ") + granted + "/6",
            granted >= 4 ? PlusUi.State.OK : PlusUi.State.WARN);

        boolean ignoring = false;
        if (Build.VERSION.SDK_INT >= 23) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        }
        batteryRow.set(ignoring
                ? th("ปิดให้แล้ว (แนะนำ)", "Disabled (recommended)")
                : th("ยังเปิดอยู่ เซสชันอาจถูกระบบปิด แตะเพื่อแก้", "Still on, sessions may be killed. Tap to fix"),
            ignoring ? PlusUi.State.OK : PlusUi.State.WARN);

        // File checks run off the main thread.
        PlusSetup.loadStatus(status -> {
            if (isFinishing() || isDestroyed()) return;
            applyStatus(status);

            if (status.bootstrap && !status.apiPatched && !status.installing) {
                apiRow.set(th("กำลังติดตั้ง...", "Installing..."), PlusUi.State.WARN);
                PlusSetup.ensureApiPackage(this, repair, (ok, message) -> {
                    if (isFinishing() || isDestroyed()) return;
                    handleInstallResult(ok, message, repair);
                });
            } else if (repair && !status.bootstrap) {
                openTerminal();
            }
        });
    }

    private void applyStatus(PlusSetup.Status s) {
        if (s.bootstrap) {
            bootstrapRow.set(th("ติดตั้งแล้ว", "Installed"), PlusUi.State.OK);
        } else {
            bootstrapRow.set(th("ยังไม่ได้ติดตั้ง แตะเพื่อเปิด Terminal", "Not installed. Tap to open Terminal"),
                PlusUi.State.BAD);
        }

        if (!s.bootstrap) {
            apiRow.set(th("รอ bootstrap", "Waiting for bootstrap"), PlusUi.State.IDLE);
        } else if (s.apiPatched) {
            missingDependencies = join(s.missingDependencies);
            if (s.missingDependencies.isEmpty()) {
                apiRow.set(th("พร้อมใช้งาน", "Ready"), PlusUi.State.OK);
            } else {
                apiRow.set(th("ขาดแพ็กเกจ: ", "Missing packages: ") + missingDependencies
                    + th(" แตะเพื่อติดตั้ง", ". Tap to install"), PlusUi.State.WARN);
            }
        } else if (s.installing) {
            apiRow.set(th("กำลังติดตั้ง...", "Installing..."), PlusUi.State.WARN);
        } else if (s.apiInstalled) {
            apiRow.set(th("พบแพ็กเกจเวอร์ชันอื่น กำลังซ่อมแซม", "A different package was found, repairing"),
                PlusUi.State.WARN);
        } else {
            apiRow.set(th("ยังไม่ได้ติดตั้ง", "Not installed"), PlusUi.State.WARN);
        }

        if (s.bootScripts == 0) {
            bootRow.set(th("ยังไม่มีสคริปต์", "No scripts yet"), PlusUi.State.IDLE);
        } else {
            bootRow.set(th("เปิดใช้งาน ", "Enabled ") + s.bootScriptsEnabled + "/" + s.bootScripts,
                s.bootScriptsEnabled > 0 ? PlusUi.State.OK : PlusUi.State.IDLE);
        }
    }

    private void handleInstallResult(boolean ok, String message, boolean userInitiated) {
        switch (message) {
            case "BOOTSTRAP_MISSING":
                return;
            case "COOLDOWN":
            case "BUSY":
                // Another attempt is running or just failed; keep whatever the status check showed.
                PlusSetup.loadStatus(this::applyStatus);
                return;
            case "DPKG_BUSY":
                apiRow.set(th("ตัวจัดการแพ็กเกจกำลังทำงานอยู่ จะลองใหม่เมื่อกลับมาหน้านี้",
                    "The package manager is busy. Will retry when you come back"), PlusUi.State.WARN);
                return;
            default:
                break;
        }
        if (ok) {
            PlusSetup.loadStatus(this::applyStatus);
            if (userInitiated) toast(th("ติดตั้ง Termux API สำเร็จ", "Termux API installed"));
        } else {
            apiRow.set(th("ติดตั้งไม่สำเร็จ แตะเพื่อลองใหม่", "Install failed. Tap to retry"), PlusUi.State.BAD);
            new AlertDialog.Builder(this)
                .setTitle(th("ติดตั้ง Termux API ไม่สำเร็จ", "Termux API install failed"))
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
        }
    }

    private static String join(java.util.List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(item);
        }
        return sb.toString();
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
