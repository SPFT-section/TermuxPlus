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
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.core.app.NotificationManagerCompat;

import java.util.ArrayList;
import java.util.List;

public class PlusPermissionsActivity extends PlusBaseActivity {

    private static final int REQ_PERMISSION = 4001;
    private static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";

    private LinearLayout content;

    private static final class Item {
        final String titleTh;
        final String titleEn;
        final String reasonTh;
        final String reasonEn;
        final String permission;

        Item(String titleTh, String titleEn, String reasonTh, String reasonEn, String permission) {
            this.titleTh = titleTh;
            this.titleEn = titleEn;
            this.reasonTh = reasonTh;
            this.reasonEn = reasonEn;
            this.permission = permission;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = PlusUi.screen(this);
        content = PlusUi.column(this);
        scroll.addView(content);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildList();
    }

    private List<Item> runtimeItems() {
        List<Item> runtime = new ArrayList<>();
        runtime.add(new Item("ที่เก็บข้อมูล", "Storage", "termux-storage-get และการเข้าถึงไฟล์", "termux-storage-get and file access", Manifest.permission.READ_EXTERNAL_STORAGE));
        runtime.add(new Item("กล้อง", "Camera", "termux-camera-photo และ termux-camera-info", "termux-camera-photo and termux-camera-info", Manifest.permission.CAMERA));
        runtime.add(new Item("ไมโครโฟน", "Microphone", "termux-microphone-record และ termux-speech-to-text", "termux-microphone-record and termux-speech-to-text", Manifest.permission.RECORD_AUDIO));
        runtime.add(new Item("ตำแหน่ง", "Location", "termux-location และ termux-wifi-scaninfo", "termux-location and termux-wifi-scaninfo", Manifest.permission.ACCESS_FINE_LOCATION));
        runtime.add(new Item("รายชื่อผู้ติดต่อ", "Contacts", "termux-contact-list", "termux-contact-list", Manifest.permission.READ_CONTACTS));
        runtime.add(new Item("อ่าน SMS", "Read SMS", "termux-sms-list และ termux-sms-inbox", "termux-sms-list and termux-sms-inbox", Manifest.permission.READ_SMS));
        runtime.add(new Item("ส่ง SMS", "Send SMS", "termux-sms-send", "termux-sms-send", Manifest.permission.SEND_SMS));
        runtime.add(new Item("บันทึกการโทร", "Call log", "termux-call-log", "termux-call-log", Manifest.permission.READ_CALL_LOG));
        runtime.add(new Item("โทรออก", "Phone calls", "termux-telephony-call", "termux-telephony-call", Manifest.permission.CALL_PHONE));
        runtime.add(new Item("สถานะโทรศัพท์", "Phone state", "termux-telephony-deviceinfo และ termux-telephony-cellinfo", "termux-telephony-deviceinfo and termux-telephony-cellinfo", Manifest.permission.READ_PHONE_STATE));
        runtime.add(new Item("เซนเซอร์ร่างกาย", "Body sensors", "termux-sensor บางตัว", "some termux-sensor sensors", Manifest.permission.BODY_SENSORS));
        runtime.add(new Item("การแจ้งเตือน", "Notifications", "แสดงผลลัพธ์ของงานเบื้องหลัง (Android 13+)", "Show results of background jobs (Android 13+)", POST_NOTIFICATIONS));
        return runtime;
    }

    private void buildList() {
        content.removeAllViews();
        content.addView(PlusUi.title(this, th("สิทธิ์", "Permissions")));
        content.addView(PlusUi.subtitle(this, th(
            "Android ไม่ให้สิทธิ์อัตโนมัติ เปิดเฉพาะที่คุณจะใช้ แต่ละข้อบอกว่าคำสั่งไหนต้องใช้",
            "Android never grants these for you. Turn on only what you use; each line says which commands need it.")));

        List<Item> runtime = runtimeItems();
        final List<String> missing = new ArrayList<>();
        for (Item item : runtime) {
            if (!isRuntimeGranted(item.permission)) missing.add(item.permission);
        }
        if (!missing.isEmpty() && Build.VERSION.SDK_INT >= 23) {
            content.addView(PlusUi.button(this,
                th("ให้ทุกสิทธิ์ที่ยังขาด (" + missing.size() + ")", "Grant all missing (" + missing.size() + ")"),
                v -> requestPermissions(missing.toArray(new String[0]), REQ_PERMISSION)));
            content.addView(PlusUi.gap(this, 8));
        }

        content.addView(PlusUi.section(this, th("สิทธิ์ทั่วไป", "Runtime permissions")));
        LinearLayout runtimePanel = PlusUi.panel(this);
        boolean first = true;
        for (final Item item : runtime) {
            if (!first) runtimePanel.addView(PlusUi.divider(this));
            first = false;
            boolean granted = isRuntimeGranted(item.permission);
            android.view.View.OnClickListener onGrant = null;
            if (!granted) onGrant = v -> requestPermissions(new String[]{item.permission}, REQ_PERMISSION);
            PlusUi.StatusRow row = PlusUi.statusRow(this, th(item.titleTh, item.titleEn), onGrant);
            row.set(th(item.reasonTh, item.reasonEn) + (granted ? "" : th(" แตะเพื่อขอสิทธิ์", ". Tap to grant")),
                granted ? PlusUi.State.OK : PlusUi.State.WARN);
            runtimePanel.addView(row.view);
        }
        content.addView(runtimePanel);

        content.addView(PlusUi.section(this, th("สิทธิ์พิเศษ", "Special access")));
        LinearLayout specialPanel = PlusUi.panel(this);
        addSpecial(specialPanel, "ตั้งค่าระบบ", "Modify system settings",
            "termux-brightness", "termux-brightness", "write_settings", true);
        addSpecial(specialPanel, "แสดงทับแอปอื่น", "Display over other apps",
            "termux-toast และกล่องโต้ตอบบางรุ่น", "termux-toast and dialogs on some devices", "overlay", false);
        addSpecial(specialPanel, "เข้าถึงไฟล์ทั้งหมด", "All files access",
            "อ่านเขียนไฟล์นอกโฟลเดอร์ home เช่น /sdcard", "Read and write files outside home, such as /sdcard", "all_files", false);
        addSpecial(specialPanel, "เข้าถึงการแจ้งเตือน", "Notification access",
            "termux-notification-list", "termux-notification-list", "notification_listener", false);
        addSpecial(specialPanel, "สถิติการใช้งาน", "Usage access",
            "คำสั่งที่อ่านสถิติการใช้งานแอป", "Commands that read app usage statistics", "usage", false);
        addSpecial(specialPanel, "ยกเว้นการประหยัดแบตเตอรี่", "Ignore battery optimizations",
            "ไม่ให้ Android ปิดเซสชัน Terminal และสคริปต์ Boot", "Keeps Android from killing Terminal sessions and boot scripts", "battery", false);
        content.addView(specialPanel);
    }

    private void addSpecial(LinearLayout panel, String titleTh, String titleEn, String reasonTh, String reasonEn,
                            final String key, boolean first) {
        if (!first) panel.addView(PlusUi.divider(this));
        boolean granted = isSpecialGranted(key);
        android.view.View.OnClickListener onOpen = null;
        if (!granted) onOpen = v -> openSpecial(key);
        PlusUi.StatusRow row = PlusUi.statusRow(this, th(titleTh, titleEn), onOpen);
        row.set(th(reasonTh, reasonEn) + (granted ? "" : th(" แตะเพื่อเปิดในตั้งค่า", ". Tap to open settings")),
            granted ? PlusUi.State.OK : PlusUi.State.WARN);
        panel.addView(row.view);
    }

    private boolean isRuntimeGranted(String permission) {
        if (Build.VERSION.SDK_INT < 23) return true;
        if (POST_NOTIFICATIONS.equals(permission) && Build.VERSION.SDK_INT < 33) return true;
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
            case "notification_listener":
                // Exact package match; a substring check would also match other com.termux.* apps.
                return NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
            case "battery": {
                if (Build.VERSION.SDK_INT < 23) return true;
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            }
            default:
                return false;
        }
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
                .setMessage(e + "\n\n" + th("เปิดการตั้งค่าของระบบแล้วค้นหาชื่อแอป TermuxPlus",
                    "Open your device settings and search for TermuxPlus"))
                .setPositiveButton(android.R.string.ok, null)
                .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        buildList();
    }
}
