"""Git features built on the local model. Never pushes."""
import subprocess

from . import config, server


def git(*args, stdin=None):
    r = subprocess.run(["git", *args], input=stdin, capture_output=True,
                       text=True, errors="replace")
    if r.returncode:
        raise RuntimeError((r.stderr or r.stdout).strip())
    return r.stdout


def diff(*rev):
    text = git("diff", "--no-ext-diff", "--no-color", *rev)
    if not text.strip():
        raise RuntimeError("ไม่มีการเปลี่ยนแปลง (commit/review ต้อง git add ก่อน)")
    if len(text) <= config.MAX_DIFF_CHARS:
        return text, False
    stat = git("diff", "--stat", *rev)[:1500]
    return stat + "\n" + text[:config.MAX_DIFF_CHARS - len(stat)], True


def clean_message(text):
    lines = [l for l in text.splitlines() if not l.strip().startswith("```")]
    return "\n".join(lines).strip().strip('"')


def commit_message(patch):
    return clean_message(server.chat(
        "Write a git commit message for the diff. First line under 72 characters, "
        "imperative mood. Optionally a blank line and short bullets. "
        "Output only the message.", patch, 200))


def review(patch):
    return server.chat(
        "You are a code reviewer. List real bugs and risks in the diff, citing file "
        "names. Be brief. If you find none, say so.", patch, 500)


def pr_description(log, patch):
    return server.chat(
        "Write a pull request title and a short markdown description.",
        "Commits:\n%s\nDiff:\n%s" % (log[:1000], patch), 500)
