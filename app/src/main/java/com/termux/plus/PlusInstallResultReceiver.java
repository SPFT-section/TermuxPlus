package com.termux.plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

public class PlusInstallResultReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        boolean thai = PlusLocale.isThai(context);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirm);
                } catch (Exception e) {
                    Toast.makeText(context, thai
                        ? "เปิดหน้าต่างยืนยันการติดตั้งไม่ได้ ลองกดอัปเดตอีกครั้ง"
                        : "Could not open the install prompt. Tap update again.", Toast.LENGTH_LONG).show();
                }
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, thai ? "TermuxPlus อัปเดตสำเร็จ" : "TermuxPlus updated", Toast.LENGTH_LONG).show();
        } else if (status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
            // Different signing key or downgrade: Android refuses to replace the app and keeps user data.
            Toast.makeText(context, thai
                ? "อัปเดตไม่ได้: ลายเซ็นหรือเวอร์ชันของ APK ไม่ตรงกับแอปที่ติดตั้งอยู่ (ข้อมูลเดิมไม่ถูกลบ)"
                : "Update refused: the APK signature or version does not match the installed app (your data was not touched).",
                Toast.LENGTH_LONG).show();
        } else if (status == PackageInstaller.STATUS_FAILURE_STORAGE) {
            Toast.makeText(context, thai ? "อัปเดตไม่ได้: พื้นที่เก็บข้อมูลไม่พอ" : "Update failed: not enough storage",
                Toast.LENGTH_LONG).show();
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            Toast.makeText(context, thai ? "ยกเลิกการอัปเดตแล้ว" : "Update cancelled", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(context, (thai ? "อัปเดตไม่สำเร็จ: " : "Update failed: ") + message, Toast.LENGTH_LONG).show();
        }
    }
}
