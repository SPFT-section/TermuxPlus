# TermuxPlus

**Termux + Termux:API + Termux:Boot รวมอยู่ใน APK เดียว** พร้อมหน้า Home, Permission Center,
API Playground และ Boot Manager ที่ใช้งานง่ายขึ้น

> ⚠️ TermuxPlus ใช้ `applicationId` เดิมคือ **`com.termux`** เพราะ bootstrap และคำสั่ง `termux-api`
> ของ Termux ผูกกับ path `/data/data/com.termux/...` แบบตายตัว
> จึง **ติดตั้งคู่กับ Termux ตัวจริงไม่ได้** และข้อมูลใน Termux เดิมจะไม่ถูกย้ายมาให้อัตโนมัติ
> ควรสำรองข้อมูลก่อนถอนของเดิม

## ทำอะไรบ้าง

- รวม **Termux** (terminal + apt/pkg) เป็นฐานของแอป
- รวม **Termux:API** ทั้งฝั่งแอป (ตัวรับคำสั่ง) และฝั่ง shell (`termux-*` 57 คำสั่ง)
  - แนบ `.deb` ที่ patch แล้วไว้ใน APK
  - ติดตั้งอัตโนมัติหลัง bootstrap, `apt-mark hold` + pin และซ่อมแซมตัวเองทุกครั้งที่เปิดแอป
- รวม **Termux:Boot** (รันสคริปต์ใน `~/.termux/boot` หลังบูต)
- UI ใหม่:
  - หน้า Home แบบแดชบอร์ด + สถานะการตั้งค่า + ซ่อมแซม
  - Permission Center อธิบายว่าสิทธิ์แต่ละตัวใช้ทำอะไร
  - API Playground เรียกคำสั่ง `termux-*` แล้วดูผลลัพธ์ในแอป
  - Boot Manager สร้าง/แก้ไข/เปิด-ปิด/ทดสอบ/ลบสคริปต์ (ปิดสคริปต์ = เปลี่ยนชื่อเป็น `ชื่อ.disabled` ซึ่งตอนบูตจะถูกข้าม)
  - สลับภาษาไทย/อังกฤษได้ (ตามระบบเป็นค่าเริ่มต้น)
  - คำสั่งด่วน: อัปเดตแพ็กเกจ, ติดตั้งเครื่องมือพื้นฐาน, ตั้งค่า storage, เปิด SSH

## ดาวน์โหลด

รุ่นล่าสุด: **v1.0.2** (arm64-v8a, debug signing)

- [TermuxPlus-v1.0.2-arm64-v8a.apk](https://github.com/SPFT-section/TermuxPlus/releases/download/v1.0.2/TermuxPlus-v1.0.2-arm64-v8a.apk)
- SHA-256: `97c3853231d5892bcf5c4112a4a588df53b05fad3431bd11a8588774b93c7592`
- Signing certificate SHA-256: `b6da01480eefd5fbf2cd3771b8d1021ec791304bdd6c4bf41d3faabad48ee5e1`

## ติดตั้ง

1. ถอน `Termux`, `Termux:API`, `Termux:Boot` เวอร์ชันเดิมออกก่อน (ถ้ามี)
2. ติดตั้ง APK จาก [Releases](../../releases) หรือ artifact จาก GitHub Actions
3. เปิดแอป → เปิด **Terminal** หนึ่งครั้งเพื่อติดตั้ง bootstrap
4. กลับหน้า Home → ตรวจสอบสถานะ → ให้สิทธิ์ที่ต้องใช้ใน **Permission Center**
5. แนะนำให้ปิด battery optimization ให้ TermuxPlus

APK ที่ build จาก CI เป็น **debug signing** เหมาะกับการ sideload ไม่เหมาะกับ Play Store
(และ Play Store ไม่รับ targetSdk 28 + GPLv3 อยู่แล้ว)

## Build เอง

ต้องมี JDK 21, Android SDK 36, NDK 29.0.14206865 และ `dpkg-deb` (สำหรับแพ็กเกจ API)

```bash
tools/patch-termux-api-deb.sh
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/TermuxPlus_*.apk
```

หรือ push ขึ้น GitHub แล้วให้ `.github/workflows/build.yml` build ให้อัตโนมัติ

> **หมายเหตุสำหรับ build บนเครื่อง arm64 เอง** (เช่นใน Termux/proot): NDK ทางการมีแต่ toolchain
> `linux-x86_64` จึงรัน `ndk-build`/`llvm-strip` ไม่ได้ ใช้ `TERMUXPLUS_PREBUILT_NATIVE=1`
> เพื่อข้าม ndk-build แล้วแพ็ก `.so` ที่เตรียมไว้ใน `*/src/main/jniLibs/` แทน
> (ไฟล์เหล่านี้ถูก ignore ไม่ได้อยู่ใน repo — ต้อง compile เองหรือใช้ GitHub Actions)

## โครงสร้าง

```
app/            Base ของ termux-app + UI ใหม่ (com.termux.plus)
api/            Termux:API เดิม แปลงเป็น library module
boot/           Termux:Boot เดิม แปลงเป็น library module
termux-shared/  โค้ดร่วมของ Termux (แก้ให้ API ใช้ context ของแอปเอง)
tools/          สคริปต์ดาวน์โหลด+patch .deb ของ termux-api
```

### จุดที่แก้จาก upstream

| ไฟล์ | การแก้ |
|---|---|
| `app/AndroidManifest.xml` | เพิ่ม activity ของ TermuxPlus, `ApiReceiver`, เอา launcher ออกจาก `TermuxActivity` |
| `app/.../TermuxApplication.java` | เริ่ม `SocketListener` + `ResultReturner` ของ Termux:API |
| `app/.../ApiReceiver.java` | receiver ใหม่ `com.termux/.ApiReceiver` ให้ client ที่ patch แล้วยิงมาถึง |
| `api/.../TermuxAPIConstants.java` | เปลี่ยนชื่อ receiver เป็น `com.termux.ApiReceiver` |
| `termux-shared/.../TermuxAPIAppSharedPreferences.java` | ใช้ context ของแอปเองแทน `com.termux.api` |
| `tools/patch-termux-api-deb.sh` | patch component ใน `termux-api-broadcast` + `libtermux-api.so` แบบความยาวเท่าเดิม (เติม NUL) และแก้ `termux-api-start/stop` ให้ชี้ `KeepAliveService` ของแอปนี้ |

## ตรวจสอบหลังติดตั้ง

```bash
# 1) bootstrap + terminal ทำงาน
echo $PREFIX

# 2) คำสั่ง API ถูกติดตั้งและชี้ receiver มาที่แอปนี้
termux-battery-status

# 3) boot script ทำงานหลังรีบูต
ls ~/.termux/boot
```

ถ้า `termux-battery-status` ค้าง ให้เปิดแอปแล้วกด **ตรวจสอบและซ่อมแซม** ที่หน้า Home
(แอปจะติดตั้ง `.deb` ที่ patch แล้วให้ใหม่)

`termux-api-start` / `termux-api-stop` ก็ถูกแก้ให้ชี้ `KeepAliveService` ของแอปนี้แล้ว
แต่ปกติไม่ต้องเรียกเอง เพราะตัวรับคำสั่งถูกเริ่มพร้อมแอป

## หมายเหตุสำหรับนักพัฒนา

- คำสั่งด่วน/ปุ่ม "เปิดใน Terminal" เรียก `TermuxService` ของแอปโดยตรง ไม่ผ่าน `RunCommandService`
  (ซึ่งจะปฏิเสธทุกคำสั่งถ้ายังไม่ตั้ง `allow-external-apps=true`)
- API Playground และ Test run ใช้ environment เดียวกับ shell จริง (`TermuxShellEnvironment`)
  ห้ามตั้ง `LD_LIBRARY_PATH` เองบน bootstrap android-7 เพราะจะทำให้ `am` ที่คำสั่ง `termux-*` เรียกพัง
- สีของ UI อยู่ที่ `res/values/plus_colors.xml` และ `values-night/plus_colors.xml` (ตามโหมดสว่าง/มืดของระบบ)

## ข้อจำกัดที่ทราบ

- ต้องถอน Termux เดิม (package เดียวกัน คนละลายเซ็น)
- Android 12+ อาจฆ่า process ลูกที่ Termux สร้าง (phantom process killer) — Termux มีตัวจัดการใน settings
- OEM บางรุ่นจำกัดการรันตอนบูต ต้องปิดการจำกัดแบตเตอรี่/อนุญาต autostart
- ถ้า `termux-api` ถูกอัปเดตทับจาก repo ทางการ แอปจะซ่อมให้อัตโนมัติเมื่อเปิดใหม่
- ยังไม่ได้ทดสอบบนเครื่องจริงใน CI (ไม่มี emulator/KVM) — ต้องทดสอบบนอุปกรณ์ Android

## License

GPLv3 ตาม Termux ต้นฉบับ (termux-app, termux-api, termux-boot) — ดู `LICENSE.md`
