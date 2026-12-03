package com.termux.plus;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PlusApiActivity extends PlusBaseActivity {

    /** Commands that change the phone or reach other people. They ask first, whatever the user typed. */
    private static final String[] RISKY = {
        "termux-sms-send", "termux-telephony-call", "termux-wifi-enable", "termux-wallpaper",
        "termux-job-scheduler", "termux-infrared-transmit", "termux-saf-rm", "termux-keystore delete"
    };

    private static final class ApiItem {
        final String categoryTh;
        final String categoryEn;
        final String command;
        final String titleTh;
        final String titleEn;
        final String descTh;
        final String descEn;

        ApiItem(String categoryTh, String categoryEn, String command,
                String titleTh, String titleEn, String descTh, String descEn) {
            this.categoryTh = categoryTh;
            this.categoryEn = categoryEn;
            this.command = command;
            this.titleTh = titleTh;
            this.titleEn = titleEn;
            this.descTh = descTh;
            this.descEn = descEn;
        }
    }

    private final List<ApiItem> items = new ArrayList<>();
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildCatalog();

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, "Termux API"));
        root.addView(PlusUi.subtitle(this, th(
            "คำสั่ง termux-* ทั้งหมดอยู่ในแอปนี้แล้ว ไม่ต้องติดตั้ง Termux:API แยก แตะคำสั่งเพื่อรันและดูผลลัพธ์",
            "All termux-* commands are built in, no separate Termux:API app needed. Tap one to run it and see the output.")));

        final EditText search = new EditText(this);
        search.setHint(th("ค้นหาคำสั่ง", "Search commands"));
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setTextColor(PlusUi.text(this));
        search.setHintTextColor(PlusUi.muted(this));
        root.addView(search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { rebuildList(s.toString()); }
        });
        root.addView(PlusUi.gap(this, 8));

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);
        rebuildList("");
    }

    private boolean matches(ApiItem item, String query) {
        if (query.isEmpty()) return true;
        String haystack = (item.command + " " + item.titleTh + " " + item.titleEn + " "
            + item.descTh + " " + item.descEn + " " + item.categoryTh + " " + item.categoryEn)
            .toLowerCase(Locale.ROOT);
        return haystack.contains(query);
    }

    private void rebuildList(String rawQuery) {
        listContainer.removeAllViews();
        String query = rawQuery.trim().toLowerCase(Locale.ROOT);
        String lastCategory = null;
        LinearLayout panel = null;
        int shown = 0;
        for (final ApiItem item : items) {
            if (!matches(item, query)) continue;
            String category = th(item.categoryTh, item.categoryEn);
            if (!category.equals(lastCategory)) {
                listContainer.addView(PlusUi.section(this, category));
                panel = PlusUi.panel(this);
                listContainer.addView(panel);
                lastCategory = category;
            } else {
                panel.addView(PlusUi.divider(this));
            }
            panel.addView(PlusUi.listRow(this, th(item.titleTh, item.titleEn),
                item.command, v -> showRunDialog(item)));
            shown++;
        }
        if (shown == 0) {
            listContainer.addView(PlusUi.mutedText(this, th("ไม่พบคำสั่งที่ตรงกับคำค้น", "No commands match your search")));
        }
    }

    private static boolean isRisky(String command) {
        // contains(), not startsWith(): "echo hi; termux-sms-send ..." must still ask first.
        for (String risky : RISKY) {
            if (command.contains(risky)) return true;
        }
        return false;
    }

    private void showRunDialog(final ApiItem item) {
        if (!PlusSetup.isBootstrapInstalled()) {
            toast(th("เปิด Terminal หนึ่งครั้งเพื่อติดตั้ง bootstrap ก่อน",
                "Open Terminal once to install the bootstrap first"));
            return;
        }

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = PlusUi.dp(this, 20);
        content.setPadding(pad, PlusUi.dp(this, 8), pad, 0);

        content.addView(PlusUi.mutedText(this, th(item.descTh, item.descEn)));
        content.addView(PlusUi.gap(this, 8));

        final EditText input = new EditText(this);
        input.setText(item.command);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(13);
        content.addView(input);

        final TextView output = PlusUi.code(this, th("กด \"รัน\" เพื่อดูผลลัพธ์", "Tap Run to see the output"));
        ScrollView outputScroll = new ScrollView(this);
        outputScroll.setPadding(0, PlusUi.dp(this, 10), 0, 0);
        outputScroll.addView(output);
        content.addView(outputScroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, PlusUi.dp(this, 190)));

        final AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle(th(item.titleTh, item.titleEn))
            .setView(content)
            .setPositiveButton(th("รัน", "Run"), null)
            .setNegativeButton(th("ปิด", "Close"), null)
            .setNeutralButton(th("คัดลอก", "Copy"), null)
            .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                final String command = input.getText().toString().trim();
                if (command.isEmpty()) return;
                if (isRisky(command)) {
                    new AlertDialog.Builder(this)
                        .setTitle(th("รันคำสั่งนี้จริงหรือไม่?", "Run this command?"))
                        .setMessage(command + "\n\n" + th(
                            "คำสั่งนี้เปลี่ยนค่าในเครื่องหรือติดต่อผู้อื่นจริง ตรวจสอบให้แน่ใจก่อนรัน",
                            "This really changes the phone or contacts someone. Check it before you run it."))
                        .setPositiveButton(th("รัน", "Run"), (x, y) -> execute(command, output))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                } else {
                    execute(command, output);
                }
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("termux",
                        input.getText().toString()));
                    toast(th("คัดลอกแล้ว", "Copied"));
                }
            });
        });
        dialog.show();
    }

    private void execute(final String command, final TextView output) {
        output.setText(th("กำลังรัน (รอสูงสุด 45 วินาที)...", "Running (up to 45 seconds)..."));
        new Thread(() -> {
            PlusSetup.CommandResult result = PlusSetup.runCommand(this, 45,
                PlusSetup.PREFIX_BIN + "/bash", "-c", command);
            String text = result.combinedOutput();
            if (text.isEmpty()) text = th("(ไม่มีผลลัพธ์)", "(no output)");
            text += "\n\nexit code " + result.exitCode;
            String lower = text.toLowerCase(Locale.ROOT);
            if (result.exitCode != 0 && lower.contains("permission")) {
                text += "\n" + th("ดูเหมือนยังไม่ได้ให้สิทธิ์ ไปที่ \"จัดการสิทธิ์\" จากหน้าแรก",
                    "This looks like a missing permission. Open \"Permissions\" from the home screen.");
            }
            final String finalText = text;
            runOnUiThread(() -> output.setText(finalText));
        }, "TermuxPlusApiRun").start();
    }

    private void add(String catTh, String catEn, String command, String titleTh, String titleEn,
                     String descTh, String descEn) {
        items.add(new ApiItem(catTh, catEn, command, titleTh, titleEn, descTh, descEn));
    }

    private void buildCatalog() {
        String deviceTh = "อุปกรณ์และฮาร์ดแวร์";
        String deviceEn = "Device & hardware";
        add(deviceTh, deviceEn, "termux-battery-status", "แบตเตอรี่", "Battery status", "ระดับแบตและสถานะการชาร์จ", "Battery level and charging state");
        add(deviceTh, deviceEn, "termux-audio-info", "ข้อมูลเสียง", "Audio info", "ข้อมูลอุปกรณ์เสียงของเครื่อง", "Audio device information");
        add(deviceTh, deviceEn, "termux-camera-info", "ข้อมูลกล้อง", "Camera info", "รายการกล้องและความละเอียด", "Camera list and resolutions");
        add(deviceTh, deviceEn, "termux-sensor -l", "รายการเซนเซอร์", "List sensors", "แสดงเซนเซอร์ทั้งหมด", "List all available sensors");
        add(deviceTh, deviceEn, "termux-torch on", "เปิดไฟฉาย", "Torch on", "เปิด/ปิดไฟฉาย (on/off)", "Turn the torch on/off");
        add(deviceTh, deviceEn, "termux-vibrate -d 500", "สั่น", "Vibrate", "สั่นเป็นเวลาตามที่กำหนด (มิลลิวินาที)", "Vibrate for the given milliseconds");
        add(deviceTh, deviceEn, "termux-volume", "ระดับเสียง", "Volume", "ดู/ปรับระดับเสียงแต่ละสตรีม", "Show or change stream volumes");
        add(deviceTh, deviceEn, "termux-brightness 128", "ความสว่าง", "Brightness", "ปรับความสว่างหน้าจอ (0-255)", "Set screen brightness (0-255)");
        add(deviceTh, deviceEn, "termux-fingerprint", "ลายนิ้วมือ", "Fingerprint", "ขอการยืนยันด้วยลายนิ้วมือ", "Request fingerprint authentication");
        add(deviceTh, deviceEn, "termux-keystore list", "Keystore", "Keystore", "จัดการคีย์ที่เก็บใน Android Keystore", "Manage keys in the Android Keystore");
        add(deviceTh, deviceEn, "termux-infrared-frequencies", "อินฟราเรด", "Infrared", "ดูความถี่ IR ที่รองรับ", "List supported IR frequencies");

        String storageTh = "ไฟล์และพื้นที่เก็บข้อมูล";
        String storageEn = "Files & storage";
        add(storageTh, storageEn, "termux-storage-get /sdcard/Download/file.txt", "เลือกไฟล์", "Pick a file", "เปิดตัวเลือกไฟล์แล้วส่งเนื้อหาให้คำสั่ง", "Open a file picker and return the content");
        add(storageTh, storageEn, "termux-media-scan -v /sdcard/Download", "สแกนมีเดีย", "Media scan", "แจ้งระบบให้สแกนไฟล์ใหม่", "Ask Android to rescan media files");
        add(storageTh, storageEn, "termux-share -a send /sdcard/Download/file.txt", "แชร์ไฟล์", "Share file", "เปิดหน้าต่างแชร์ไฟล์ผ่านแอปอื่น", "Share a file through other apps");
        add(storageTh, storageEn, "termux-saf-ls content://com.android.externalstorage.documents/root/primary", "SAF list", "SAF list", "ดูไฟล์ผ่าน Storage Access Framework", "List files via Storage Access Framework");

        String notifyTh = "การแจ้งเตือน";
        String notifyEn = "Notifications";
        add(notifyTh, notifyEn, "termux-toast \"สวัสดีจาก TermuxPlus\"", "Toast", "Toast", "แสดงข้อความสั้นบนหน้าจอ", "Show a short message on screen");
        add(notifyTh, notifyEn, "termux-notification --title \"TermuxPlus\" --content \"งานเสร็จแล้ว\"", "สร้างการแจ้งเตือน", "Post notification", "สร้างการแจ้งเตือนพร้อมปุ่มกด", "Create a notification with actions");
        add(notifyTh, notifyEn, "termux-notification-list", "รายการแจ้งเตือน", "Notification list", "อ่านการแจ้งเตือนที่ค้างอยู่", "Read active notifications");
        add(notifyTh, notifyEn, "termux-notification-remove 1", "ลบการแจ้งเตือน", "Remove notification", "ลบการแจ้งเตือนตาม id", "Remove a notification by id");
        add(notifyTh, notifyEn, "termux-notification-channel", "ช่องแจ้งเตือน", "Notification channels", "จัดการ Notification Channel", "Manage notification channels");

        String commTh = "การสื่อสาร";
        String commEn = "Communication";
        add(commTh, commEn, "termux-sms-list -l 5", "รายการ SMS", "SMS list", "ดู SMS ล่าสุด", "List recent SMS messages");
        add(commTh, commEn, "termux-sms-inbox -l 5", "กล่องข้อความ", "SMS inbox", "อ่านกล่องข้อความขาเข้า", "Read the SMS inbox");
        add(commTh, commEn, "termux-sms-send -n 0800000000 \"สวัสดี\"", "ส่ง SMS", "Send SMS", "ส่ง SMS ไปยังหมายเลขที่กำหนด", "Send an SMS to a number");
        add(commTh, commEn, "termux-call-log -l 5", "ประวัติการโทร", "Call log", "ดูประวัติการโทรล่าสุด", "Show recent calls");
        add(commTh, commEn, "termux-contact-list", "รายชื่อผู้ติดต่อ", "Contacts", "ดูรายชื่อผู้ติดต่อทั้งหมด", "List all contacts");
        add(commTh, commEn, "termux-telephony-deviceinfo", "ข้อมูลโทรศัพท์", "Telephony info", "ข้อมูลเครือข่ายและเครื่อง", "Network and device telephony info");
        add(commTh, commEn, "termux-telephony-cellinfo", "ข้อมูลเซลล์", "Cell info", "ข้อมูลเสาสัญญาณที่เชื่อมต่อ", "Connected cell tower info");
        add(commTh, commEn, "termux-telephony-call 0800000000", "โทรออก", "Phone call", "เปิดการโทรออกไปยังหมายเลข", "Place a phone call");

        String mediaTh = "เสียง กล้อง และสื่อ";
        String mediaEn = "Audio, camera & media";
        add(mediaTh, mediaEn, "termux-camera-photo -c 0 /sdcard/Download/photo.jpg", "ถ่ายรูป", "Take photo", "ถ่ายรูปด้วยกล้องที่กำหนด", "Capture a photo with the selected camera");
        add(mediaTh, mediaEn, "termux-microphone-record -d 5 -f /sdcard/Download/rec.m4a", "อัดเสียง", "Record audio", "อัดเสียง 5 วินาที", "Record audio for 5 seconds");
        add(mediaTh, mediaEn, "termux-speech-to-text", "พูดเป็นข้อความ", "Speech to text", "แปลงเสียงพูดเป็นข้อความ", "Convert speech to text");
        add(mediaTh, mediaEn, "termux-tts-speak \"สวัสดีจาก TermuxPlus\"", "อ่านออกเสียง", "Text to speech", "อ่านข้อความด้วยเสียง", "Speak the given text");
        add(mediaTh, mediaEn, "termux-tts-engines", "เอนจินเสียง", "TTS engines", "ดูเอนจินอ่านออกเสียงที่มี", "List installed TTS engines");
        add(mediaTh, mediaEn, "termux-media-player play /sdcard/Download/song.mp3", "เล่นสื่อ", "Media player", "เล่น/หยุดไฟล์เสียง", "Play or stop media files");

        String netTh = "เครือข่ายและการเชื่อมต่อ";
        String netEn = "Network & connectivity";
        add(netTh, netEn, "termux-wifi-connectioninfo", "ข้อมูล WiFi", "WiFi info", "ข้อมูลการเชื่อมต่อ WiFi ปัจจุบัน", "Current WiFi connection details");
        add(netTh, netEn, "termux-wifi-scaninfo", "สแกน WiFi", "WiFi scan", "สแกน WiFi รอบตัว", "Scan nearby WiFi networks");
        add(netTh, netEn, "termux-wifi-enable true", "เปิด/ปิด WiFi", "WiFi toggle", "เปิดหรือปิด WiFi (ต้องมีสิทธิ์พิเศษ)", "Enable or disable WiFi (special permission)");
        add(netTh, netEn, "termux-download https://example.com/file.zip", "ดาวน์โหลด", "Download", "ดาวน์โหลดไฟล์ผ่าน DownloadManager", "Download a file via DownloadManager");

        String miscTh = "อื่น ๆ";
        String miscEn = "Miscellaneous";
        add(miscTh, miscEn, "termux-clipboard-get", "อ่านคลิปบอร์ด", "Clipboard get", "อ่านข้อความจากคลิปบอร์ด", "Read text from the clipboard");
        add(miscTh, miscEn, "termux-clipboard-set \"ข้อความ\"", "เขียนคลิปบอร์ด", "Clipboard set", "คัดลอกข้อความลงคลิปบอร์ด", "Copy text to the clipboard");
        add(miscTh, miscEn, "termux-dialog text -t \"ชื่อ\"", "กล่องโต้ตอบ", "Dialog", "เปิดกล่องกรอกข้อความ/เลือกตัวเลือก", "Show a text or list dialog");
        add(miscTh, miscEn, "termux-location -p network", "ตำแหน่ง", "Location", "ขอตำแหน่งปัจจุบัน", "Request the current location");
        add(miscTh, miscEn, "termux-wallpaper -f /sdcard/Download/photo.jpg", "วอลเปเปอร์", "Wallpaper", "ตั้งวอลเปเปอร์จากไฟล์", "Set the wallpaper from a file");
        add(miscTh, miscEn, "termux-job-scheduler --script /data/data/com.termux/files/home/job.sh --period-ms 900000", "ตั้งงานประจำ", "Job scheduler", "รันสคริปต์เป็นระยะผ่าน JobScheduler", "Schedule a script with JobScheduler");
        add(miscTh, miscEn, "termux-nfc", "NFC", "NFC", "อ่าน/เขียน NFC tag", "Read or write NFC tags");
    }
}
