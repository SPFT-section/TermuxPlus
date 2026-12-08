import argparse
import sys

from . import gitai, model, server


def main():
    ap = argparse.ArgumentParser(prog="qwenai", description="Qwen2.5-Coder 1.5B บนเครื่อง")
    sub = ap.add_subparsers(dest="cmd", required=True)
    for name, text in [("pull", "ดาวน์โหลดโมเดล"), ("start", "เปิดโมเดล"),
                       ("stop", "ปิดโมเดล"), ("status", "ดูสถานะ"),
                       ("commit", "สร้าง commit message จากไฟล์ที่ git add"),
                       ("review", "รีวิวโค้ดที่ git add"),
                       ("chat", "คุยกับโมเดลต่อเนื่อง (พิมพ์ exit เพื่อออก)")]:
        sub.add_parser(name, help=text)
    sub.add_parser("pr", help="ร่าง PR").add_argument("base", nargs="?", default="main")
    sub.add_parser("ask", help="ถามเรื่องโค้ด").add_argument("question")
    a = ap.parse_args()

    if a.cmd == "pull":
        model.download()
    elif a.cmd == "start":
        server.start()
        print("พร้อมใช้งาน: " + server.BASE)
    elif a.cmd == "stop":
        print("ปิดแล้ว" if server.stop() else "ไม่ได้เปิดอยู่")
    elif a.cmd == "status":
        print("โมเดล:", "มีแล้ว" if model.is_installed() else "ยังไม่มี")
        print("เซิร์ฟเวอร์:", "ทำงาน" if server.healthy() else "ปิด")
    elif a.cmd == "chat":
        server.start()
        history = []
        print("พิมพ์ข้อความแล้วกด Enter | exit = ออก")
        while True:
            q = input("\n> ").strip()
            if q.lower() in ("exit", "quit"):
                break
            if q:
                history.append({"role": "user", "content": q})
                reply = server.chat_history("You are a concise coding assistant.", history[-8:], 700)
                history.append({"role": "assistant", "content": reply})
                print(reply)
    elif a.cmd == "ask":
        server.start()
        print(server.chat("You are a concise coding assistant.", a.question, 700))
    else:
        rev = ["%s...HEAD" % a.base] if a.cmd == "pr" else ["--cached"]
        patch, cut = gitai.diff(*rev)
        if cut:
            print("⚠ diff ยาว โมเดลเห็นแค่บางส่วน", file=sys.stderr)
        server.start()
        if a.cmd == "review":
            print(gitai.review(patch))
        elif a.cmd == "pr":
            print(gitai.pr_description(gitai.git("log", "--oneline", "%s..HEAD" % a.base), patch))
        else:
            msg = gitai.commit_message(patch)
            print("\n%s\n" % msg)
            choice = input("commit ด้วยข้อความนี้? [y]ใช่ / [e]แก้ / [N]ยกเลิก: ").strip().lower()
            if choice == "e":
                msg = input("ข้อความใหม่: ").strip()
            if choice in ("y", "e") and msg:
                print(gitai.git("commit", "-F", "-", stdin=msg))
            else:
                print("ยกเลิก")


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError) as e:
        sys.exit("ผิดพลาด: %s" % e)
    except (KeyboardInterrupt, EOFError):
        sys.exit(130)
