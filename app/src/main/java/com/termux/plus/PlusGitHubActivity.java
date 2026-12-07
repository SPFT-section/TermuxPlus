package com.termux.plus;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** GitHub sign-in: paste a personal access token, check it, and wire git to use it. */
public class PlusGitHubActivity extends PlusBaseActivity {

    private static final String TOKEN_PAGE =
        "https://github.com/settings/tokens/new?scopes=repo,workflow&description=TermuxPlus";

    private TextView statusView;
    private TextView scopeView;
    private EditText tokenInput;
    private Button signInButton;
    private Button signOutButton;
    private EditText nameInput;
    private EditText emailInput;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = PlusUi.screen(this);
        LinearLayout root = PlusUi.column(this);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(PlusUi.title(this, tr("GitHub", "GitHub")));
        root.addView(PlusUi.body(this, tr(
            "ลงชื่อเข้าใช้ด้วย Personal Access Token แล้ว git push / pull / clone ใช้งานได้ในเทอร์มินัลทุกเซสชัน "
                + "โทเค็นเก็บในโฟลเดอร์ส่วนตัวของแอป (สิทธิ์ 600) ไม่ถูกใส่ในคำสั่งหรือประวัติเชลล์",
            "Sign in with a personal access token and git push / pull / clone work in every terminal session. "
                + "The token is kept in the app's private folder (mode 600), never on a command line or in shell history."),
            PlusUi.MUTED));
        root.addView(PlusUi.gap(this, 8));

        LinearLayout account = PlusUi.card(this);
        account.addView(PlusUi.heading(this, tr("บัญชี", "Account")));
        statusView = PlusUi.body(this, "", PlusUi.MUTED);
        scopeView = PlusUi.body(this, "", PlusUi.MUTED);
        account.addView(statusView);
        account.addView(scopeView);
        account.addView(PlusUi.gap(this, 8));

        tokenInput = new EditText(this);
        tokenInput.setSingleLine(true);
        tokenInput.setHint("ghp_… / github_pat_…");
        tokenInput.setHintTextColor(PlusUi.MUTED);
        tokenInput.setTextColor(PlusUi.TEXT);
        tokenInput.setTypeface(Typeface.MONOSPACE);
        tokenInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        account.addView(tokenInput);

        signInButton = PlusUi.button(this, com.termux.R.drawable.ic_px_lock, tr("ลงชื่อเข้าใช้", "Sign in"), v -> signIn());
        account.addView(signInButton);
        account.addView(PlusUi.twoButtons(this,
            PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_sparkle, tr("สร้างโทเค็น", "Create a token"), v -> openTokenPage()),
            signOutButton = PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, tr("ออกจากระบบ", "Sign out"), v -> signOut())));
        root.addView(account);

        root.addView(PlusUi.body(this, tr(
            "เมื่อสร้างโทเค็น ให้เลือกสิทธิ์ repo (และ workflow ถ้าจะ push ไฟล์ GitHub Actions) "
                + "ควรตั้งวันหมดอายุ และถ้าเผลอเปิดเผยโทเค็นที่ไหนให้ลบแล้วสร้างใหม่ทันที",
            "When creating the token pick the repo scope (plus workflow if you push GitHub Actions files). "
                + "Set an expiry, and if a token is ever exposed, delete it and make a new one right away."),
            PlusUi.MUTED));

        root.addView(PlusUi.gap(this, 8));
        LinearLayout identity = PlusUi.card(this);
        identity.addView(PlusUi.heading(this, tr("ชื่อที่ใช้ใน commit", "Commit identity")));
        nameInput = field(identity, tr("ชื่อ (user.name)", "Name (user.name)"), InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        emailInput = field(identity, "user.email", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        identity.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_check, tr("บันทึก", "Save"), v -> saveIdentity()));
        root.addView(identity);

        root.addView(PlusUi.gap(this, 8));
        root.addView(PlusUi.secondaryButton(this, com.termux.R.drawable.ic_px_folder, tr("โปรเจกต์ของฉัน", "My projects"),
            v -> startActivity(new Intent(this, PlusProjectsActivity.class))));

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private EditText field(LinearLayout parent, String hint, int variation) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setHintTextColor(PlusUi.MUTED);
        e.setTextColor(PlusUi.TEXT);
        e.setTypeface(Typeface.MONOSPACE);
        e.setInputType(InputType.TYPE_CLASS_TEXT | variation | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(e);
        return e;
    }

    private void render() {
        boolean in = PlusGit.isSignedIn();
        String login = in ? PlusGit.savedLogin() : null;
        if (in && login != null) {
            statusView.setText(tr("สถานะ: ลงชื่อเข้าใช้แล้วเป็น @", "Status: signed in as @") + login);
            statusView.setTextColor(PlusUi.GREEN);
        } else {
            statusView.setText(tr("สถานะ: ยังไม่ได้ลงชื่อเข้าใช้", "Status: not signed in"));
            statusView.setTextColor(PlusUi.MUTED);
        }
        if (!PlusGit.gitInstalled()) {
            scopeView.setText(tr("ยังไม่ได้ติดตั้ง git — จะติดตั้งให้เมื่อใช้งานครั้งแรก", "git is not installed yet — it is installed on first use"));
            scopeView.setTextColor(PlusUi.AMBER);
        }
        signOutButton.setEnabled(in);
        signInButton.setText(in ? tr("เปลี่ยนโทเค็น", "Replace token") : tr("ลงชื่อเข้าใช้", "Sign in"));
        signInButton.setEnabled(!busy);
        if (PlusGit.gitInstalled()) {
            nameInput.setText(PlusGit.gitConfig("user.name"));
            emailInput.setText(PlusGit.gitConfig("user.email"));
        }
    }

    private void signIn() {
        final String token = tokenInput.getText().toString().trim();
        if (token.isEmpty()) {
            Toast.makeText(this, tr("วางโทเค็นก่อน", "Paste a token first"), Toast.LENGTH_SHORT).show();
            return;
        }
        busy = true;
        signInButton.setEnabled(false);
        statusView.setText(tr("กำลังตรวจสอบกับ GitHub...", "Checking with GitHub..."));
        statusView.setTextColor(PlusUi.MUTED);
        PlusGit.async(() -> {
            PlusGit.Account account = PlusGit.validate(token);
            PlusGit.signIn(token, account);
            return account;
        }, (account, error) -> {
            busy = false;
            if (isFinishing() || isDestroyed()) return;
            if (error != null) {
                statusView.setText(tr("ลงชื่อเข้าใช้ไม่สำเร็จ: ", "Sign-in failed: ") + error);
                statusView.setTextColor(PlusUi.RED);
                signInButton.setEnabled(true);
                return;
            }
            tokenInput.setText("");
            boolean classic = !account.scopes.isEmpty();
            if (classic && !account.scopes.contains("repo")) {
                scopeView.setText(tr("คำเตือน: โทเค็นนี้ไม่มีสิทธิ์ repo จึง push ไม่ได้", "Warning: this token has no repo scope, so push will fail"));
                scopeView.setTextColor(PlusUi.AMBER);
            } else {
                scopeView.setText(classic ? tr("สิทธิ์: ", "Scopes: ") + account.scopes
                    : tr("โทเค็นแบบละเอียด (fine-grained) — ตรวจว่าเลือกสิทธิ์ Contents: Read and write ให้ repo ที่ต้องการ",
                        "Fine-grained token — make sure it has Contents: Read and write on the repos you need"));
                scopeView.setTextColor(PlusUi.MUTED);
            }
            render();
            Toast.makeText(this, tr("ลงชื่อเข้าใช้แล้ว", "Signed in"), Toast.LENGTH_SHORT).show();
        });
    }

    private void signOut() {
        PlusGit.async(() -> {
            PlusGit.signOut();
            return true;
        }, (ok, error) -> {
            if (isFinishing() || isDestroyed()) return;
            scopeView.setText("");
            render();
        });
    }

    private void saveIdentity() {
        final String name = nameInput.getText().toString().trim();
        final String email = emailInput.getText().toString().trim();
        if (name.isEmpty() || email.isEmpty()) return;
        if (!PlusGit.gitInstalled()) {
            Toast.makeText(this, tr("ติดตั้ง git ก่อน (เปิดโปรเจกต์แล้วกดปุ่มใดก็ได้)", "Install git first (open a project and use any action)"), Toast.LENGTH_LONG).show();
            return;
        }
        PlusGit.async(() -> {
            PlusGit.setGitConfig("user.name", name);
            PlusGit.setGitConfig("user.email", email);
            return true;
        }, (ok, error) -> Toast.makeText(this, error == null ? tr("บันทึกแล้ว", "Saved") : error, Toast.LENGTH_SHORT).show());
    }

    private void openTokenPage() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TOKEN_PAGE)));
        } catch (Exception e) {
            Toast.makeText(this, TOKEN_PAGE, Toast.LENGTH_LONG).show();
        }
    }
}
