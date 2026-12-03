package com.termux.plus;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.termux.BuildConfig;

public class PlusSettingsActivity extends PlusBaseActivity {

    private TextView languageValue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, th("ตั้งค่า", "Settings")));
        root.addView(PlusUi.gap(this, 12));

        // ---- language
        root.addView(PlusUi.section(this, th("ภาษา", "Language")));
        LinearLayout language = PlusUi.card(this);
        language.addView(PlusUi.mutedText(this, th(
            "ภาษาของหน้า TermuxPlus (หน้าจอ Terminal ใช้ภาษาตามระบบ)",
            "Language of the TermuxPlus screens (the terminal keeps the system language).")));
        languageValue = PlusUi.body(this, languageLabel(), PlusUi.accent(this));
        languageValue.setPadding(0, PlusUi.dp(this, 8), 0, PlusUi.dp(this, 10));
        language.addView(languageValue);
        language.addView(PlusUi.secondaryButton(this, th("เปลี่ยนภาษา", "Change language"), v -> chooseLanguage()));
        root.addView(language);

        // ---- repair
        root.addView(PlusUi.section(this, th("การติดตั้ง", "Installation")));
        LinearLayout setup = PlusUi.card(this);
        setup.addView(PlusUi.mutedText(this, th(
            "คำสั่ง termux-* พร้อมใช้หลัง bootstrap และ Termux API ติดตั้งเสร็จ ถ้าคำสั่งค้างหรือไม่พบ ให้ซ่อมแซมที่นี่",
            "The termux-* commands are available once the bootstrap and Termux API are installed. "
                + "If they hang or are missing, repair here.")));
        setup.addView(PlusUi.gap(this, 10));
        setup.addView(PlusUi.button(this, th("ซ่อมแซม Termux API", "Repair Termux API"), v -> repairApi()));
        root.addView(setup);

        // ---- original Termux settings
        root.addView(PlusUi.section(this, th("Termux เดิม", "Original Termux")));
        LinearLayout termux = PlusUi.panel(this);
        termux.addView(PlusUi.listRow(this, th("ตั้งค่า Terminal", "Terminal settings"),
            th("ธีม ปุ่มลัด และพฤติกรรมของ Terminal", "Theme, extra keys and terminal behaviour"),
            v -> openComponent("com.termux.app.activities.SettingsActivity")));
        termux.addView(PlusUi.divider(this));
        termux.addView(PlusUi.listRow(this, th("ตั้งค่า Termux API", "Termux API settings"),
            th("ระดับ log และตัวเลือกของ API", "Log level and API options"),
            v -> openComponent("com.termux.api.settings.activities.TermuxAPISettingsActivity")));
        root.addView(termux);

        // ---- system
        root.addView(PlusUi.section(this, th("ระบบ", "System")));
        LinearLayout system = PlusUi.panel(this);
        system.addView(PlusUi.listRow(this, th("ข้อมูลแอป", "App info"),
            th("สิทธิ์ พื้นที่ใช้งาน และการบังคับหยุด", "Permissions, storage and force stop"),
            v -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())))));
        system.addView(PlusUi.divider(this));
        system.addView(PlusUi.listRow(this, th("ยกเว้นการประหยัดแบตเตอรี่", "Ignore battery optimization"),
            th("ช่วยให้เซสชันและสคริปต์ Boot ไม่ถูกปิด", "Keeps sessions and boot scripts alive"),
            v -> {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    toast(e.toString());
                }
            }));
        root.addView(system);

        // ---- about
        root.addView(PlusUi.section(this, th("เกี่ยวกับ", "About")));
        LinearLayout about = PlusUi.card(this);
        about.addView(PlusUi.heading(this, "TermuxPlus " + BuildConfig.VERSION_NAME));
        about.addView(PlusUi.mutedText(this, getPackageName() + "\n" + th(
            "ซอร์สโค้ดอยู่ภายใต้สัญญาอนุญาต GPLv3 ตาม Termux ต้นฉบับ",
            "Source code is licensed under GPLv3, following upstream Termux.")));
        about.addView(PlusUi.gap(this, 10));
        about.addView(PlusUi.outlineButton(this, th("เปิดโปรเจกต์บน GitHub", "Open GitHub project"), v ->
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SPFT-section/TermuxPlus")))));
        root.addView(about);
    }

    private void openComponent(String className) {
        try {
            Intent intent = new Intent();
            intent.setClassName(this, className);
            startActivity(intent);
        } catch (Exception e) {
            toast(e.toString());
        }
    }

    private void repairApi() {
        if (!PlusSetup.isBootstrapInstalled()) {
            toast(th("ยังไม่ได้ติดตั้ง bootstrap เปิด Terminal หนึ่งครั้งก่อน",
                "The bootstrap is not installed yet. Open Terminal once first."));
            return;
        }
        toast(th("กำลังตรวจสอบ...", "Checking..."));
        PlusSetup.ensureApiPackage(this, true, (ok, message) -> {
            if (isFinishing() || isDestroyed()) return;
            switch (message) {
                case "OK":
                    toast(th("Termux API พร้อมใช้งานอยู่แล้ว", "Termux API is already in place"));
                    break;
                case "INSTALLED":
                    toast(th("ซ่อมแซม Termux API สำเร็จ", "Termux API repaired"));
                    break;
                case "BUSY":
                    toast(th("กำลังติดตั้งอยู่ รอสักครู่", "An install is already running"));
                    break;
                case "DPKG_BUSY":
                    toast(th("ตัวจัดการแพ็กเกจกำลังทำงานอยู่ใน Terminal ลองใหม่หลังเสร็จ",
                        "The package manager is busy in a Terminal session. Try again when it finishes."));
                    break;
                default:
                    new AlertDialog.Builder(this)
                        .setTitle(th("ซ่อมแซมไม่สำเร็จ", "Repair failed"))
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }
        });
    }

    private String languageLabel() {
        String language = PlusLocale.getLanguage(this);
        if (PlusLocale.THAI.equals(language)) return th("ไทย", "Thai");
        if (PlusLocale.ENGLISH.equals(language)) return th("อังกฤษ", "English");
        return th("ตามระบบ", "System default");
    }

    private void chooseLanguage() {
        final String[] labels = new String[]{
            th("ตามระบบ", "System default"),
            "ไทย (Thai)",
            "English"
        };
        final String[] values = new String[]{PlusLocale.SYSTEM, PlusLocale.THAI, PlusLocale.ENGLISH};
        String current = PlusLocale.getLanguage(this);
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) checked = i;
        }
        new AlertDialog.Builder(this)
            .setTitle(th("เลือกภาษา", "Choose language"))
            .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                PlusLocale.setLanguage(this, values[which]);
                dialog.dismiss();
                recreate();
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }
}
