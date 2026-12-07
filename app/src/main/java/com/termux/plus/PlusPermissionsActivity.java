package com.termux.plus;

import android.Manifest;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class PlusPermissionsActivity extends PlusBaseActivity {

    private static final int REQ_PERMISSION = 4001;

    private LinearLayout content;

    private String th(String th, String en) {
        return PlusLocale.isThai(this) ? th : en;
    }

    private static final class Item {
        final String titleTh;
        final String titleEn;
        final String reasonTh;
        final String reasonEn;
        final String permission;
        final String action;

        Item(String titleTh, String titleEn, String reasonTh, String reasonEn, String permission, String action) {
            this.titleTh = titleTh;
            this.titleEn = titleEn;
            this.reasonTh = reasonTh;
            this.reasonEn = reasonEn;
            this.permission = permission;
            this.action = action;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = PlusUi.screen(this);
        content = PlusUi.column(this);
        scroll.addView(content);
        setContentView(scroll);

        buildList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null) buildList();
    }

    private void buildList() {
        content.removeAllViews();
        content.addView(PlusUi.title(this, th("สิทธิ์การใช้งาน", "Permissions")));
        content.addView(PlusUi.body(this, th(
            "แตะปุ่มเพื่อขอสิทธิ์ทีละรายการ สิทธิ์แบบพิเศษจะพาไปหน้าตั้งค่าของระบบ",
            "Tap a button to request each permission. Special permissions open the system settings."),
            PlusUi.MUTED));
        content.addView(PlusUi.gap(this, 12));

        List<Item> runtime = new ArrayList<>();
        runtime.add(new Item("ที่เก็บข้อมูล", "Storage", "สำหรับ termux-storage-get และการเข้าถึงไฟล์", "For termux-storage-get and file access", Manifest.permission.READ_EXTERNAL_STORAGE, null));
        runtime.add(new Item("กล้อง", "Camera", "สำหรับ termux-camera-photo และ termux-camera-info", "For termux-camera-photo and termux-camera-info", Manifest.permission.CAMERA, null));
        runtime.add(new Item("ไมโครโฟน", "Microphone", "สำหรับ termux-microphone-record และ termux-speech-to-text", "For termux-microphone-record and termux-speech-to-text", Manifest.permission.RECORD_AUDIO, null));
        runtime.add(new Item("ตำแหน่ง", "Location", "สำหรับ termux-location", "For termux-location", Manifest.permission.ACCESS_FINE_LOCATION, null));
        runtime.add(new Item("รายชื่อผู้ติดต่อ", "Contacts", "สำหรับ termux-contact-list", "For termux-contact-list", Manifest.permission.READ_CONTACTS, null));
        runtime.add(new Item("SMS", "SMS", "สำหรับ termux-sms-list, termux-sms-inbox, termux-sms-send", "For termux-sms-list, termux-sms-inbox and termux-sms-send", Manifest.permission.READ_SMS, null));
        runtime.add(new Item("ส่ง SMS", "Send SMS", "สำหรับ termux-sms-send", "For termux-sms-send", Manifest.permission.SEND_SMS, null));
        runtime.add(new Item("สถานะโทรศัพท์", "Phone state", "สำหรับ termux-telephony-deviceinfo และ termux-telephony-cellinfo", "For termux-telephony-deviceinfo and termux-telephony-cellinfo", Manifest.permission.READ_PHONE_STATE, null));
        runtime.add(new Item("บันทึกการโทร", "Call log", "สำหรับ termux-call-log", "For termux-call-log", Manifest.permission.READ_CALL_LOG, null));
        runtime.add(new Item("โทรออก", "Phone calls", "สำหรับ termux-telephony-call", "For termux-telephony-call", Manifest.permission.CALL_PHONE, null));
        runtime.add(new Item("เซนเซอร์", "Body sensors", "สำหรับ termux-sensor", "For termux-sensor", Manifest.permission.BODY_SENSORS, null));
        runtime.add(new Item("การแจ้งเตือน", "Notifications", "เพื่อให้เห็นผลลัพธ์ของคำสั่งที่รันเบื้องหลัง (Android 13+)", "To show results of background commands (Android 13+)", "android.permission.POST_NOTIFICATIONS", null));

        final List<String> missing = new ArrayList<>();
        for (Item item : runtime) {
            if (!isRuntimeGranted(item.permission)) missing.add(item.permission);
        }
        content.addView(PlusUi.heading(this, th("สิทธิ์ทั่วไป", "Runtime permissions")));
        content.addView(PlusUi.body(this, th("อนุญาตแล้ว ", "Granted ") + (runtime.size() - missing.size()) + "/" + runtime.size(),
            missing.isEmpty() ? PlusUi.GREEN : PlusUi.AMBER));
        if (!missing.isEmpty()) {
            content.addView(PlusUi.gap(this, 6));
            content.addView(PlusUi.button(this, com.termux.R.drawable.ic_px_check,
                th("ขอสิทธิ์ที่ยังไม่ให้ทั้งหมด (" + missing.size() + ")", "Grant all missing (" + missing.size() + ")"),
                v -> requestPermissions(missing.toArray(new String[0]), REQ_PERMISSION)));
            content.addView(PlusUi.gap(this, 6));
        }
        for (Item item : runtime) {
            addRuntimeCard(item);
        }

        content.addView(PlusUi.gap(this, 8));
        content.addView(PlusUi.heading(this, th("สิทธิ์แบบพิเศษ", "Special access")));

        addSpecialCard("ตั้งค่าระบบ (ความสว่าง/เสียง)", "Modify system settings",
            "termux-brightness ต้องใช้สิทธิ์นี้", "termux-brightness needs this", "write_settings");
        addSpecialCard("แสดงทับแอปอื่น", "Display over other apps",
            "ให้คำสั่งเบื้องหลังเปิดหน้าต่างขึ้นมาได้ (Android 10+)", "Lets background commands open windows (Android 10+)", "overlay");
        addSpecialCard("เข้าถึงไฟล์ทั้งหมด", "All files access",
            "อ่าน/เขียนไฟล์ในที่เก็บข้อมูลร่วม (/sdcard)", "Read and write files in shared storage (/sdcard)", "all_files");
        addSpecialCard("เข้าถึงการแจ้งเตือน", "Notification access",
            "termux-notification-list ต้องเปิดในหน้านี้", "termux-notification-list requires this", "notification_listener");
        addSpecialCard("ยกเว้นการประหยัดแบตเตอรี่", "Ignore battery optimizations",
            "ช่วยไม่ให้ Android ปิดเซสชัน Terminal", "Stops Android from killing Terminal sessions", "battery");
    }

    private void addRuntimeCard(Item item) {
        LinearLayout card = PlusUi.card(this);
        card.addView(PlusUi.heading(this, th(item.titleTh, item.titleEn)));
        card.addView(PlusUi.body(this, th(item.reasonTh, item.reasonEn), PlusUi.MUTED));

        boolean granted = isRuntimeGranted(item.permission);
        TextView state = PlusUi.badge(this, granted ? th("อนุญาตแล้ว", "granted") : th("ยังไม่อนุญาต", "not granted"),
            granted ? PlusUi.GREEN : PlusUi.AMBER);
        LinearLayout.LayoutParams stateLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stateLp.topMargin = PlusUi.dp(this, 6);
        card.addView(state, stateLp);

        if (!granted) {
            card.addView(PlusUi.gap(this, 6));
            card.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_check, th("ขอสิทธิ์", "Grant"),
                v -> requestPermissions(new String[]{item.permission}, REQ_PERMISSION)));
        }
        content.addView(card);
    }

    private void addSpecialCard(String titleTh, String titleEn, String reasonTh, String reasonEn, String key) {
        LinearLayout card = PlusUi.card(this);
        card.addView(PlusUi.heading(this, th(titleTh, titleEn)));
        card.addView(PlusUi.body(this, th(reasonTh, reasonEn), PlusUi.MUTED));

        boolean granted = isSpecialGranted(key);
        card.addView(PlusUi.badge(this, granted ? th("เปิดแล้ว", "enabled") : th("ยังไม่เปิด", "disabled"),
            granted ? PlusUi.GREEN : PlusUi.AMBER));
        if (!granted) {
            card.addView(PlusUi.gap(this, 6));
            card.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_gear, th("เปิดในตั้งค่า", "Open settings"), v -> openSpecial(key)));
        }
        content.addView(card);
    }

    private boolean isRuntimeGranted(String permission) {
        if (Build.VERSION.SDK_INT < 23) return true;
        if ("android.permission.POST_NOTIFICATIONS".equals(permission) && Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isSpecialGranted(String key) {
        switch (key) {
            case "write_settings":
                return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this);
            case "overlay":
                return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
            case "all_files":
                if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
                return isRuntimeGranted(Manifest.permission.READ_EXTERNAL_STORAGE);
            case "usage": {
                AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
                if (appOps == null) return false;
                int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
                return mode == AppOpsManager.MODE_ALLOWED;
            }
            case "notification_listener": {
                String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
                return enabled != null && enabled.contains(getPackageName());
            }
            case "battery": {
                if (Build.VERSION.SDK_INT < 23) return true;
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            }
        }
        return false;
    }

    private void openSpecial(String key) {
        Intent intent;
        try {
            switch (key) {
                case "write_settings":
                    intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()));
                    break;
                case "overlay":
                    intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                    break;
                case "all_files":
                    if (Build.VERSION.SDK_INT >= 30) {
                        intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    } else {
                        requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERMISSION);
                        return;
                    }
                    break;
                case "usage":
                    intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                    break;
                case "notification_listener":
                    intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                    break;
                case "battery":
                    intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()));
                    break;
                default:
                    return;
            }
            startActivity(intent);
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                .setTitle(th("เปิดหน้าตั้งค่าไม่ได้", "Cannot open settings"))
                .setMessage(e.toString() + "\n\n" + th("เปิดการตั้งค่าของระบบแล้วค้นหาชื่อแอป TermuxPlus",
                    "Open your device settings and search for TermuxPlus"))
                .setPositiveButton(android.R.string.ok, null)
                .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        buildList();
        // After "Don't ask again" Android shows no dialog and the Grant button looks dead.
        // Send the user to app settings instead.
        boolean blocked = false;
        for (int i = 0; i < permissions.length && i < grantResults.length; i++) {
            if (grantResults[i] != PackageManager.PERMISSION_GRANTED
                && !"android.permission.POST_NOTIFICATIONS".equals(permissions[i])
                && !shouldShowRequestPermissionRationale(permissions[i])) {
                blocked = true;
            }
        }
        if (blocked && Build.VERSION.SDK_INT >= 23) {
            new AlertDialog.Builder(this)
                .setTitle(th("ต้องเปิดสิทธิ์ในตั้งค่าระบบ", "Enable it in system settings"))
                .setMessage(th("Android จะไม่ถามสิทธิ์นี้อีก เปิดหน้าตั้งค่าแอป > สิทธิ์ แล้วอนุญาตด้วยตัวเอง",
                    "Android will not ask again. Open App info > Permissions and allow it manually."))
                .setPositiveButton(th("เปิดตั้งค่าแอป", "Open app info"), (d, w) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) { }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        }
    }
}
