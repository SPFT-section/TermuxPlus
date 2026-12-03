package com.termux.plus;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.BuildConfig;

public class PlusSettingsActivity extends PlusBaseActivity {

    private TextView languageValue;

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

        root.addView(PlusUi.title(this, th("ตั้งค่า", "Settings")));

        LinearLayout language = PlusUi.card(this);
        language.addView(PlusUi.heading(this, th("ภาษา", "Language")));
        language.addView(PlusUi.body(this, th(
            "เลือกภาษาของหน้า TermuxPlus (หน้าจอ Terminal ของ Termux ใช้ภาษาตามระบบ)",
            "Language used by the TermuxPlus screens (the Termux terminal keeps the system language)."),
            PlusUi.MUTED));
        languageValue = PlusUi.body(this, languageLabel(), PlusUi.ACCENT_DARK);
        language.addView(languageValue);
        language.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_sparkle, th("เปลี่ยนภาษา", "Change language"), v -> chooseLanguage()));
        root.addView(language);

        LinearLayout setup = PlusUi.card(this);
        setup.addView(PlusUi.heading(this, th("การติดตั้ง", "Installation")));
        setup.addView(PlusUi.body(this, th(
            "คำสั่ง termux-* จะพร้อมใช้หลัง bootstrap และ TermuxPlus API ติดตั้งเสร็จ",
            "termux-* commands are available after the bootstrap and TermuxPlus API are installed."),
            PlusUi.MUTED));
        setup.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_check, th("ตรวจสอบ/ซ่อม TermuxPlus API", "Check / repair TermuxPlus API"), v -> {
            PlusSetup.ensureApiPackage(this, (ok, message) -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
            Toast.makeText(this, th("กำลังตรวจสอบ...", "Checking..."), Toast.LENGTH_SHORT).show();
        }));
        root.addView(setup);

        LinearLayout termux = PlusUi.card(this);
        termux.addView(PlusUi.heading(this, th("การตั้งค่า Termux เดิม", "Original Termux settings")));
        termux.addView(PlusUi.body(this, th(
            "หน้าจอ ธีม คีย์ลัด และพฤติกรรม Terminal ยังใช้ของ Termux ต้นฉบับทั้งหมด",
            "Terminal theme, extra keys and behaviour are still handled by upstream Termux."), PlusUi.MUTED));
        termux.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_terminal, th("เปิดตั้งค่า Terminal", "Open Terminal settings"), v -> {
            try {
                Intent intent = new Intent();
                intent.setClassName(this, "com.termux.app.activities.SettingsActivity");
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, e.toString(), Toast.LENGTH_LONG).show();
            }
        }));
        termux.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt, th("ตั้งค่า Termux:API", "Termux:API settings"), v -> {
            try {
                Intent intent = new Intent();
                intent.setClassName(this, "com.termux.api.settings.activities.TermuxAPISettingsActivity");
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, e.toString(), Toast.LENGTH_LONG).show();
            }
        }));
        root.addView(termux);

        LinearLayout system = PlusUi.card(this);
        system.addView(PlusUi.heading(this, th("ระบบ", "System")));
        system.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_grid, th("การตั้งค่าแอป", "App info"), v -> {
            Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        }));
        system.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_bolt, th("ยกเว้นการประหยัดแบตเตอรี่", "Ignore battery optimization"), v -> {
            try {
                Intent intent = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, e.toString(), Toast.LENGTH_LONG).show();
            }
        }));
        root.addView(system);

        LinearLayout about = PlusUi.card(this);
        about.addView(PlusUi.heading(this, th("เกี่ยวกับ", "About")));
        about.addView(PlusUi.body(this, "TermuxPlus " + BuildConfig.VERSION_NAME + " (" + getPackageName() + ")", PlusUi.MUTED));
        about.addView(PlusUi.body(this, th(
            "ซอร์สโค้ดอยู่ภายใต้สัญญาอนุญาต GPLv3 ตาม Termux ต้นฉบับ",
            "Source code is licensed under GPLv3, following upstream Termux."), PlusUi.MUTED));
        about.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, th("เปิดโปรเจกต์บน GitHub", "Open GitHub project"), v ->
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SPFT-section/TermuxPlus")))));
        root.addView(about);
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
