package com.termux.plus;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class PlusApiActivity extends PlusBaseActivity {

    private String th(String th, String en) {
        return PlusLocale.isThai(this) ? th : en;
    }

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildCatalog();

        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, th("Termux API", "Termux API")));
        root.addView(PlusUi.body(this, th(
            "คำสั่ง Termux:API ทั้งหมดถูกรวมไว้ในแอปแล้ว ไม่ต้องติดตั้ง Termux:API แยก "
                + "แตะคำสั่งเพื่อรันและดูผลลัพธ์ด้านในแอป",
            "All Termux:API commands are built into this app — no separate Termux:API APK needed. "
                + "Tap a command to run it and see the result in-app."), PlusUi.MUTED));
        root.addView(PlusUi.gap(this, 8));

        final EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(th("ค้นหาคำสั่ง เช่น battery, sms, camera", "Search commands, e.g. battery, sms, camera"));
        search.setHintTextColor(PlusUi.MUTED);
        search.setTextColor(PlusUi.TEXT);
        search.setTypeface(Typeface.MONOSPACE);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        root.addView(search);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);
        renderList("");

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                // Wait for a pause in typing before rebuilding every card.
                listContainer.removeCallbacks(pendingSearch);
                pendingSearch = () -> renderList(s.toString());
                listContainer.postDelayed(pendingSearch, 200);
            }
        });
    }

    private LinearLayout listContainer;
    private Runnable pendingSearch;

    private boolean matches(ApiItem item, String query) {
        if (query.isEmpty()) return true;
        String q = query.toLowerCase(java.util.Locale.ROOT);
        return item.command.toLowerCase(java.util.Locale.ROOT).contains(q)
            || item.titleTh.toLowerCase(java.util.Locale.ROOT).contains(q)
            || item.titleEn.toLowerCase(java.util.Locale.ROOT).contains(q)
            || item.descTh.toLowerCase(java.util.Locale.ROOT).contains(q)
            || item.descEn.toLowerCase(java.util.Locale.ROOT).contains(q);
    }

    private void renderList(String query) {
        listContainer.removeAllViews();
        String lastCategory = null;
        int shown = 0;
        for (ApiItem item : items) {
            if (!matches(item, query.trim())) continue;
            String category = th(item.categoryTh, item.categoryEn);
            if (!category.equals(lastCategory)) {
                listContainer.addView(PlusUi.gap(this, 6));
                listContainer.addView(PlusUi.heading(this, category));
                lastCategory = category;
            }
            listContainer.addView(buildItemCard(item));
            shown++;
        }
        if (shown == 0) {
            listContainer.addView(PlusUi.gap(this, 12));
            listContainer.addView(PlusUi.body(this, th("ไม่พบคำสั่งที่ตรงกัน", "No matching commands"), PlusUi.MUTED));
        }
    }

    private LinearLayout buildItemCard(ApiItem item) {
        LinearLayout card = PlusUi.card(this);
        card.addView(PlusUi.heading(this, th(item.titleTh, item.titleEn)));
        TextView command = PlusUi.body(this, "$ " + item.command, PlusUi.ACCENT_DARK);
        command.setTypeface(Typeface.MONOSPACE);
        card.addView(command);
        card.addView(PlusUi.body(this, th(item.descTh, item.descEn), PlusUi.MUTED));
        card.setBackground(PlusUi.pressable(card.getBackground()));
        card.setOnClickListener(v -> showRunDialog(item));
        return card;
    }

    private void showRunDialog(ApiItem item) {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, th("เปิด Terminal หนึ่งครั้งเพื่อติดตั้ง bootstrap ก่อน",
                "Open Terminal once to install the bootstrap first"), Toast.LENGTH_LONG).show();
            return;
        }

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = PlusUi.dp(this, 16);
        content.setPadding(pad, pad, pad, 0);

        final EditText input = new EditText(this);
        input.setText(item.command);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setTypeface(Typeface.MONOSPACE);
        content.addView(input);

        final TextView output = new TextView(this);
        output.setTextSize(12);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextColor(PlusUi.TEXT);
        output.setTextIsSelectable(true);
        output.setText(th("กด \"รัน\" เพื่อดูผลลัพธ์", "Tap Run to see the output"));
        ScrollView outputScroll = new ScrollView(this);
        outputScroll.setPadding(0, PlusUi.dp(this, 8), 0, 0);
        outputScroll.addView(output);
        LinearLayout.LayoutParams outputLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, PlusUi.dp(this, 180));
        content.addView(outputScroll, outputLp);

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
                if (command.contains("NUMBER")) {
                    Toast.makeText(this, th("แก้คำว่า NUMBER เป็นเบอร์จริงก่อนรัน", "Replace NUMBER with a real phone number first"),
                        Toast.LENGTH_LONG).show();
                    return;
                }
                final View runButton = v;
                if (isSensitive(command)) {
                    new AlertDialog.Builder(this)
                        .setTitle(th("ยืนยันการรัน", "Confirm"))
                        .setMessage(th("คำสั่งนี้ส่งข้อความหรือโทรออกจริง รันเลยไหม?\n\n", "This really sends a message or places a call. Run it?\n\n") + command)
                        .setPositiveButton(th("รัน", "Run"), (d2, w2) -> execute(command, runButton, output))
                        .setNegativeButton(th("ยกเลิก", "Cancel"), null)
                        .show();
                    return;
                }
                execute(command, runButton, output);
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("termux",
                        input.getText().toString()));
                    Toast.makeText(this, th("คัดลอกแล้ว", "Copied"), Toast.LENGTH_SHORT).show();
                }
            });
        });

        dialog.show();
    }

    private static boolean isSensitive(String command) {
        return command.contains("termux-sms-send") || command.contains("termux-telephony-call");
    }

    private void execute(String command, final View runButton, final TextView output) {
        runButton.setEnabled(false);
        runButton.setAlpha(0.5f);
        output.setText(th("กำลังรัน...", "Running..."));
        new Thread(() -> {
            PlusSetup.CommandResult result = PlusSetup.runCommand(45,
                PlusSetup.PREFIX_BIN + "/bash", "-c", command);
            String text = result.combinedOutput();
            if (text.isEmpty()) text = th("(ไม่มีผลลัพธ์) exit code ", "(no output) exit code ") + result.exitCode;
            final String finalText = text;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                output.setText(finalText);
                runButton.setAlpha(1f);
                runButton.setEnabled(true);
            });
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
        add(deviceTh, deviceEn, "termux-torch on", "เปิดไฟฉาย", "Torch on", "เปิดไฟฉาย", "Turn the torch on");
        add(deviceTh, deviceEn, "termux-torch off", "ปิดไฟฉาย", "Torch off", "ปิดไฟฉาย", "Turn the torch off");
        add(deviceTh, deviceEn, "termux-vibrate -d 500", "สั่น", "Vibrate", "สั่นเป็นเวลาตามที่กำหนด (มิลลิวินาที)", "Vibrate for the given milliseconds");
        add(deviceTh, deviceEn, "termux-volume", "ระดับเสียง", "Volume", "ดู/ปรับระดับเสียงแต่ละสตรีม", "Show or change stream volumes");
        add(deviceTh, deviceEn, "termux-brightness 128", "ความสว่าง", "Brightness", "ปรับความสว่างหน้าจอ (0-255)", "Set screen brightness (0-255)");
        add(deviceTh, deviceEn, "termux-fingerprint", "ลายนิ้วมือ", "Fingerprint", "ขอการยืนยันด้วยลายนิ้วมือ", "Request fingerprint authentication");
        add(deviceTh, deviceEn, "termux-keystore list", "Keystore", "Keystore", "จัดการคีย์ที่เก็บใน Android Keystore", "Manage keys in the Android Keystore");
        add(deviceTh, deviceEn, "termux-infrared-frequencies", "อินฟราเรด", "Infrared", "ดูความถี่ IR ที่รองรับ", "List supported IR frequencies");

        String storageTh = "ไฟล์และพื้นที่เก็บข้อมูล";
        String storageEn = "Files & storage";
        add(storageTh, storageEn, "termux-storage-get ~/picked-file", "เลือกไฟล์", "Pick a file", "เปิดตัวเลือกไฟล์ แล้วบันทึกไฟล์ที่เลือกเป็น ~/picked-file", "Open a file picker and save the chosen file to ~/picked-file");
        add(storageTh, storageEn, "termux-media-scan -v /sdcard/Download", "สแกนมีเดีย", "Media scan", "แจ้งระบบให้สแกนไฟล์ใหม่", "Ask Android to rescan media files");
        add(storageTh, storageEn, "echo \"สวัสดีจาก TermuxPlus\" | termux-share -a send", "แชร์ข้อความ", "Share text", "เปิดหน้าต่างแชร์ข้อความผ่านแอปอื่น (ใช้ termux-share -a send ไฟล์ เพื่อแชร์ไฟล์)", "Share text through other apps (use termux-share -a send FILE to share a file)");
        add(storageTh, storageEn, "termux-saf-dirs", "โฟลเดอร์ SAF", "SAF folders", "เลือกโฟลเดอร์ที่ให้ Termux เข้าถึงผ่าน Storage Access Framework", "Pick folders Termux may access via the Storage Access Framework");

        String notifyTh = "การแจ้งเตือน";
        String notifyEn = "Notifications";
        add(notifyTh, notifyEn, "termux-toast \"สวัสดีจาก TermuxPlus\"", "Toast", "Toast", "แสดงข้อความสั้นบนหน้าจอ", "Show a short message on screen");
        add(notifyTh, notifyEn, "termux-notification --title \"TermuxPlus\" --content \"งานเสร็จแล้ว\"", "สร้างการแจ้งเตือน", "Post notification", "สร้างการแจ้งเตือนพร้อมปุ่มกด", "Create a notification with actions");
        add(notifyTh, notifyEn, "termux-notification-list", "รายการแจ้งเตือน", "Notification list", "อ่านการแจ้งเตือนที่ค้างอยู่", "Read active notifications");
        add(notifyTh, notifyEn, "termux-notification-remove 1", "ลบการแจ้งเตือน", "Remove notification", "ลบการแจ้งเตือนตาม id", "Remove a notification by id");

        String commTh = "การสื่อสาร";
        String commEn = "Communication";
        add(commTh, commEn, "termux-sms-list -l 5", "รายการ SMS", "SMS list", "ดู SMS ล่าสุด", "List recent SMS messages");
        add(commTh, commEn, "termux-sms-inbox -l 5", "กล่องข้อความ", "SMS inbox", "อ่านกล่องข้อความขาเข้า", "Read the SMS inbox");
        add(commTh, commEn, "termux-sms-send -n NUMBER \"สวัสดี\"", "ส่ง SMS", "Send SMS", "ส่ง SMS จริง — แก้ NUMBER เป็นเบอร์ปลายทางก่อน", "Sends a real SMS — replace NUMBER with the destination first");
        add(commTh, commEn, "termux-call-log -l 5", "ประวัติการโทร", "Call log", "ดูประวัติการโทรล่าสุด", "Show recent calls");
        add(commTh, commEn, "termux-contact-list", "รายชื่อผู้ติดต่อ", "Contacts", "ดูรายชื่อผู้ติดต่อทั้งหมด", "List all contacts");
        add(commTh, commEn, "termux-telephony-deviceinfo", "ข้อมูลโทรศัพท์", "Telephony info", "ข้อมูลเครือข่ายและเครื่อง", "Network and device telephony info");
        add(commTh, commEn, "termux-telephony-cellinfo", "ข้อมูลเซลล์", "Cell info", "ข้อมูลเสาสัญญาณที่เชื่อมต่อ", "Connected cell tower info");
        add(commTh, commEn, "termux-telephony-call NUMBER", "โทรออก", "Phone call", "โทรออกจริง — แก้ NUMBER เป็นเบอร์ปลายทางก่อน", "Places a real call — replace NUMBER with the number first");

        String mediaTh = "เสียง กล้อง และสื่อ";
        String mediaEn = "Audio, camera & media";
        add(mediaTh, mediaEn, "termux-camera-photo -c 0 /sdcard/Download/photo.jpg", "ถ่ายรูป", "Take photo", "ถ่ายรูปด้วยกล้องที่กำหนด", "Capture a photo with the selected camera");
        add(mediaTh, mediaEn, "termux-microphone-record -d 5 -f /sdcard/Download/rec.m4a", "อัดเสียง", "Record audio", "อัดเสียง 5 วินาที", "Record audio for 5 seconds");
        add(mediaTh, mediaEn, "termux-speech-to-text", "พูดเป็นข้อความ", "Speech to text", "แปลงเสียงพูดเป็นข้อความ", "Convert speech to text");
        add(mediaTh, mediaEn, "termux-tts-speak \"สวัสดีจาก TermuxPlus\"", "อ่านออกเสียง", "Text to speech", "อ่านข้อความด้วยเสียง", "Speak the given text");
        add(mediaTh, mediaEn, "termux-tts-engines", "เอนจินเสียง", "TTS engines", "ดูเอนจินอ่านออกเสียงที่มี", "List installed TTS engines");
        add(mediaTh, mediaEn, "termux-media-player info", "สถานะเครื่องเล่น", "Media player", "ดูสถานะเครื่องเล่น (เล่นไฟล์: termux-media-player play ไฟล์)", "Show player status (play a file: termux-media-player play FILE)");

        String netTh = "เครือข่ายและการเชื่อมต่อ";
        String netEn = "Network & connectivity";
        add(netTh, netEn, "termux-wifi-connectioninfo", "ข้อมูล WiFi", "WiFi info", "ข้อมูลการเชื่อมต่อ WiFi ปัจจุบัน", "Current WiFi connection details");
        add(netTh, netEn, "termux-wifi-scaninfo", "สแกน WiFi", "WiFi scan", "สแกน WiFi รอบตัว", "Scan nearby WiFi networks");
        add(netTh, netEn, "termux-download -t README https://raw.githubusercontent.com/SPFT-section/TermuxPlus/main/README.md", "ดาวน์โหลด", "Download", "ดาวน์โหลดไฟล์ผ่าน DownloadManager (เปลี่ยน URL ตามต้องการ)", "Download a file via DownloadManager (change the URL as needed)");

        String miscTh = "อื่น ๆ";
        String miscEn = "Miscellaneous";
        add(miscTh, miscEn, "termux-clipboard-get", "อ่านคลิปบอร์ด", "Clipboard get", "อ่านข้อความจากคลิปบอร์ด", "Read text from the clipboard");
        add(miscTh, miscEn, "termux-clipboard-set \"ข้อความ\"", "เขียนคลิปบอร์ด", "Clipboard set", "คัดลอกข้อความลงคลิปบอร์ด", "Copy text to the clipboard");
        add(miscTh, miscEn, "termux-dialog text -t \"ชื่อ\"", "กล่องโต้ตอบ", "Dialog", "เปิดกล่องกรอกข้อความ/เลือกตัวเลือก", "Show a text or list dialog");
        add(miscTh, miscEn, "termux-location -p network", "ตำแหน่ง", "Location", "ขอตำแหน่งปัจจุบัน", "Request the current location");
        add(miscTh, miscEn, "termux-job-scheduler --pending", "งานที่ตั้งไว้", "Scheduled jobs", "ดูงานที่ตั้งไว้ใน JobScheduler", "List jobs scheduled with JobScheduler");
    }
}
