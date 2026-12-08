# qwenai — Qwen2.5-Coder 1.5B สำหรับงาน Git บนเครื่อง

## ใช้งาน
    sh install.sh
    qwenai pull          # ราว 1 GB โหลดต่อได้ถ้าหลุด
    git add <ไฟล์>
    qwenai review
    qwenai commit        # ถามยืนยันก่อน commit
    qwenai pr main
    qwenai ask "อธิบาย git rebase"
    qwenai stop          # คืน RAM

## Architecture
Layered แบบง่าย: เหมาะกับคนพัฒนาคนเดียว แลกกับการที่ UI ของแอปต้องเรียกผ่าน CLI หรือ HTTP

```mermaid
flowchart TD
  CLI[__main__] --> GIT[gitai]
  CLI --> SRV[server]
  CLI --> MOD[model]
  GIT --> SRV
  SRV --> MOD
  SRV -->|HTTP 127.0.0.1| LLAMA[llama-server]
```

- `__main__`: รับคำสั่งและยืนยันกับผู้ใช้
- `gitai`: อ่าน diff และสร้าง prompt ไม่มีการ push
- `server`: เปิด/ปิด llama-server และเรียก API
- `model`: ดาวน์โหลดและตรวจไฟล์โมเดล
- `config`: ค่าตั้ง ปรับผ่านตัวแปร QWENAI_*
