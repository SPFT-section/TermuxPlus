package com.termux.plus;

import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Layout;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Code editor for TermuxPlus: line numbers, syntax colours, auto-indent, undo/redo, find/replace,
 * symbol bar. Edits either a file of a GitHub repo (saved as a commit) or a local file.
 */
public class PlusCodeEditorActivity extends PlusGitHubBase {

    private static final int MAX_BYTES = 1_500_000;

    private String repo, branch = "main", path, localPath;
    private String sha = "";
    private boolean remote, dirty, loading, fromHistory, readOnly;

    private EditText editor;
    private TextView gutter, titleView;
    private ScrollView vscroll;
    private float size = 13f;
    private int lastLines = -1;
    private String lastFind = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<String> history = new ArrayList<>();
    private int hIdx = -1;
    private final Runnable highlight = () -> PlusSyntax.apply(editor.getText(), fileName());
    private final Runnable snapshot = this::snap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        repo = in.getStringExtra("repo");
        path = in.getStringExtra("path");
        localPath = in.getStringExtra("local");
        String b = in.getStringExtra("branch");
        if (b != null && !b.isEmpty()) branch = b;
        remote = repo != null && path != null;
        if (!remote && localPath == null) { finish(); return; }
        if (remote) path = PlusGitHubFiles.clean(path);

        buildUi();
        if (in.getBooleanExtra("new", false)) {
            setContent("");
            show(th("ไฟล์ใหม่ — ยังไม่ถูกบันทึก", "New file — not saved yet"));
        } else {
            loadContent();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (dirty) confirm(th("มีการแก้ไขที่ยังไม่บันทึก ออกเลย?", "Unsaved changes. Leave anyway?"), () -> { dirty = false; finish(); });
        else super.onBackPressed();
    }

    private String fileName() { return remote ? PlusGitHubFiles.baseName(path) : new File(localPath).getName(); }

    private int dp(float v) { return PlusUi.dp(this, v); }

    // ------------------------------------------------------------------ UI
    private Button tb(String label, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextColor(color == 0 ? PlusUi.TEXT : color);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF111833);
        g.setStroke(dp(1), 0xFF3F4599);
        g.setCornerRadius(dp(3));
        b.setBackground(g);
        b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setStateListAnimator(null);
        b.setFocusable(false);               // keep the keyboard open and the cursor in the editor
        b.setFocusableInTouchMode(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
    }

    private HorizontalScrollView row(Button... buttons) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        for (Button b : buttons) l.addView(b);
        hs.addView(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        hs.setLayoutParams(lp);
        return hs;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PlusUi.BG);
        root.setPadding(dp(8), dp(8), dp(8), dp(4));

        titleView = new TextView(this);
        titleView.setTextSize(15);
        titleView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        titleView.setTextColor(PlusUi.ACCENT);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        root.addView(titleView);

        output = new TextView(this);
        output.setTextSize(11);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextColor(PlusUi.MUTED);
        output.setSingleLine(true);
        output.setEllipsize(android.text.TextUtils.TruncateAt.END);
        output.setPadding(0, 0, 0, dp(4));
        root.addView(output);

        root.addView(row(
            tb(remote ? th("คอมมิต", "Commit") : th("บันทึก", "Save"), PlusUi.GREEN, v -> save()),
            tb(th("ย้อน", "Undo"), 0, v -> undo()),
            tb(th("ทำซ้ำ", "Redo"), 0, v -> redo()),
            tb(th("หา", "Find"), 0, v -> find()),
            tb(th("ถัดไป", "Next"), 0, v -> findNext()),
            tb(th("แทนที่", "Replace"), 0, v -> replaceAll()),
            tb(th("ไปบรรทัด", "Go to"), 0, v -> gotoLine()),
            tb("A-", 0, v -> fontSize(-1)),
            tb("A+", 0, v -> fontSize(1)),
            tb("⋮", PlusUi.AMBER, v -> more())));

        String[][] keys = {
            { "Tab", "    ", "0" }, { "{}", "{}", "1" }, { "()", "()", "1" }, { "[]", "[]", "1" },
            { "\"\"", "\"\"", "1" }, { "''", "''", "1" }, { ";", ";", "0" }, { ":", ":", "0" },
            { "=", "=", "0" }, { "<", "<", "0" }, { ">", ">", "0" }, { "/", "/", "0" },
            { "\\", "\\", "0" }, { "#", "#", "0" }, { "$", "$", "0" }, { "&", "&", "0" },
            { "|", "|", "0" }, { "!", "!", "0" }, { "_", "_", "0" }, { "-", "-", "0" }, { "*", "*", "0" }
        };
        Button[] kb = new Button[keys.length];
        for (int i = 0; i < keys.length; i++) {
            final String[] k = keys[i];
            kb[i] = tb(k[0], PlusUi.PINK, v -> insert(k[1], Integer.parseInt(k[2])));
        }
        root.addView(row(kb));

        editor = new EditText(this);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        editor.setTextColor(PlusUi.TEXT);
        editor.setBackground(null);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setIncludeFontPadding(false);
        editor.setHorizontallyScrolling(true);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        editor.setHighlightColor(0x5500E5FF);
        editor.setPadding(dp(6), 0, dp(40), dp(160));
        editor.setMinLines(25);
        editor.setMinWidth(getResources().getDisplayMetrics().widthPixels - dp(60));
        editor.setFilters(new InputFilter[] { this::autoIndent });
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { changed(); }
        });

        gutter = new TextView(this);
        gutter.setTypeface(Typeface.MONOSPACE);
        gutter.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        gutter.setTextColor(PlusUi.MUTED);
        gutter.setGravity(Gravity.END | Gravity.TOP);
        gutter.setIncludeFontPadding(false);
        gutter.setPadding(dp(4), 0, dp(8), 0);
        gutter.setMinWidth(dp(32));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        hs.addView(editor, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.addView(gutter, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        h.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        vscroll = new ScrollView(this);
        vscroll.setFillViewport(true);
        vscroll.addView(h);
        root.addView(vscroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        updateTitle();
    }

    private void updateTitle() {
        String where = remote ? repo + "@" + branch + "/" : "";
        String shown = remote ? path : localPath;
        titleView.setText(shown + (dirty ? "  ●" : "") + "   [" + PlusSyntax.languageName(fileName()) + "]");
        titleView.setContentDescription(where + shown);
    }

    // ------------------------------------------------------------------ editing core
    private CharSequence autoIndent(CharSequence src, int start, int end, android.text.Spanned dest, int ds, int de) {
        if (end - start != 1 || src.charAt(start) != '\n') return null;
        int ls = ds;
        while (ls > 0 && dest.charAt(ls - 1) != '\n') ls--;
        int i = ls;
        while (i < ds && (dest.charAt(i) == ' ' || dest.charAt(i) == '\t')) i++;
        StringBuilder indent = new StringBuilder(dest.subSequence(ls, i));
        char prev = ds > 0 ? dest.charAt(ds - 1) : 0;
        if (prev == '{' || prev == ':' || prev == '(' || prev == '[') indent.append("    ");
        return "\n" + indent;
    }

    private void changed() {
        if (loading) return;
        if (!dirty) { dirty = true; updateTitle(); }
        updateGutter();
        handler.removeCallbacks(highlight);
        handler.postDelayed(highlight, 350);
        if (!fromHistory) {
            handler.removeCallbacks(snapshot);
            handler.postDelayed(snapshot, 600);
        }
    }

    private void updateGutter() {
        CharSequence t = editor.getText();
        int n = 1;
        for (int i = 0, l = t.length(); i < l; i++) if (t.charAt(i) == '\n') n++;
        if (n == lastLines) return;
        lastLines = n;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= n; i++) {
            if (i > 1) sb.append('\n');
            sb.append(i);
        }
        gutter.setText(sb);
    }

    private void setContent(String text) {
        loading = true;
        editor.setText(text);
        loading = false;
        dirty = false;
        lastLines = -1;
        updateGutter();
        highlight.run();
        history.clear();
        hIdx = -1;
        snap();
        updateTitle();
    }

    private void snap() {
        String t = editor.getText().toString();
        if (t.length() > 300_000) return;
        if (hIdx >= 0 && hIdx < history.size() && history.get(hIdx).equals(t)) return;
        while (history.size() > hIdx + 1) history.remove(history.size() - 1);
        history.add(t);
        if (history.size() > 40) history.remove(0);
        hIdx = history.size() - 1;
    }

    private void restore(String t) {
        int sel = Math.min(editor.getSelectionStart(), t.length());
        fromHistory = true;
        editor.setText(t);
        editor.setSelection(Math.max(0, sel));
        fromHistory = false;
    }

    private void undo() {
        handler.removeCallbacks(snapshot);
        snap();
        if (hIdx > 0) { hIdx--; restore(history.get(hIdx)); } else show(th("ไม่มีอะไรให้ย้อน", "Nothing to undo"));
    }

    private void redo() {
        if (hIdx >= 0 && hIdx < history.size() - 1) { hIdx++; restore(history.get(hIdx)); } else show(th("ไม่มีอะไรให้ทำซ้ำ", "Nothing to redo"));
    }

    private void insert(String s, int back) {
        if (readOnly) return;
        int a = Math.max(0, editor.getSelectionStart());
        int b = Math.max(0, editor.getSelectionEnd());
        int lo = Math.min(a, b), hi = Math.max(a, b);
        editor.getText().replace(lo, hi, s);
        editor.setSelection(Math.max(0, lo + s.length() - back));
    }

    private void fontSize(int d) {
        size = Math.max(8f, Math.min(28f, size + d));
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        gutter.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        show("font " + (int) size + "sp");
    }

    // ------------------------------------------------------------------ find / replace / goto
    private void find() {
        ask(th("ค้นหา", "Find"), "text", lastFind, false, q -> {
            if (q.isEmpty()) return;
            lastFind = q;
            findNext();
        });
    }

    private void findNext() {
        if (lastFind.isEmpty()) { find(); return; }
        String t = editor.getText().toString();
        int i = t.indexOf(lastFind, Math.max(0, editor.getSelectionEnd()));
        boolean wrapped = false;
        if (i < 0) { i = t.indexOf(lastFind); wrapped = true; }
        if (i < 0) { show(th("ไม่พบ: ", "Not found: ") + lastFind); return; }
        editor.requestFocus();
        editor.setSelection(i, i + lastFind.length());
        scrollToOffset(i);
        show("'" + lastFind + "' @ line " + lineOf(t, i) + (wrapped ? " (wrapped)" : ""));
    }

    private void replaceAll() {
        if (readOnly) return;
        ask(th("แทนที่", "Replace"), "find", lastFind, false, f -> {
            if (f.isEmpty()) return;
            lastFind = f;
            ask(th("ด้วย", "With"), "replacement", "", false, r -> {
                String t = editor.getText().toString();
                int count = 0;
                for (int i = t.indexOf(f); i >= 0; i = t.indexOf(f, i + f.length())) count++;
                if (count == 0) { show(th("ไม่พบ: ", "Not found: ") + f); return; }
                handler.removeCallbacks(snapshot);
                snap();
                int sel = editor.getSelectionStart();
                editor.setText(t.replace(f, r));
                editor.setSelection(Math.max(0, Math.min(sel, editor.getText().length())));
                show(count + " " + th("จุดถูกแทนที่", "replaced"));
            });
        });
    }

    private void gotoLine() {
        ask(th("ไปบรรทัดที่", "Go to line"), "1", "", false, s -> {
            int n;
            try { n = Integer.parseInt(s.trim()); } catch (Exception e) { return; }
            String t = editor.getText().toString();
            int off = 0, line = 1;
            while (line < n) {
                int nl = t.indexOf('\n', off);
                if (nl < 0) break;
                off = nl + 1;
                line++;
            }
            editor.requestFocus();
            editor.setSelection(off);
            scrollToOffset(off);
            show("line " + line);
        });
    }

    private static int lineOf(String t, int off) {
        int n = 1;
        for (int i = 0; i < off && i < t.length(); i++) if (t.charAt(i) == '\n') n++;
        return n;
    }

    private void scrollToOffset(int off) {
        editor.post(() -> {
            Layout lay = editor.getLayout();
            if (lay == null) return;
            int top = lay.getLineTop(lay.getLineForOffset(Math.min(off, editor.length())));
            vscroll.smoothScrollTo(0, Math.max(0, top - dp(120)));
        });
    }

    // ------------------------------------------------------------------ load / save
    private void loadContent() {
        show("…");
        PlusGitHub.EXEC.execute(() -> {
            String text = null, err = null;
            String newSha = "";
            boolean ro = false;
            try {
                byte[] data;
                if (remote) {
                    PlusGitHubFiles.FileData f = PlusGitHubFiles.read(this, repo, branch, path);
                    data = f.bytes;
                    newSha = f.sha;
                } else {
                    File f = new File(localPath);
                    if (f.exists()) {
                        try (FileInputStream in = new FileInputStream(f)) { data = PlusGitHub.readAll(in); }
                    } else data = new byte[0];
                }
                if (data.length > MAX_BYTES) { err = th("ไฟล์ใหญ่เกิน 1.5 MB", "File larger than 1.5 MB"); ro = true; }
                else if (!PlusGitHubFiles.isText(data)) { err = th("ไฟล์ไบนารี แก้ไม่ได้", "Binary file, cannot edit"); ro = true; }
                else text = new String(data, StandardCharsets.UTF_8);
            } catch (Exception e) { err = String.valueOf(e.getMessage()); ro = true; }
            final String ft = text, fe = err, fs = newSha;
            final boolean fro = ro;
            runOnUiThread(() -> {
                sha = fs;
                if (fro) {
                    readOnly = true;
                    editor.setEnabled(false);
                    show(fe);
                    return;
                }
                setContent(ft);
                show(th("โหลดแล้ว ", "Loaded ") + ft.length() + " chars");
            });
        });
    }

    private void save() {
        if (readOnly) return;
        if (remote) {
            ask(th("ข้อความคอมมิต", "Commit message"), "message", (sha.isEmpty() ? "Add " : "Update ") + path, false, msg ->
                commitNow(msg.isEmpty() ? "Update " + path : msg, false));
        } else {
            final byte[] data = editor.getText().toString().getBytes(StandardCharsets.UTF_8);
            PlusGitHub.EXEC.execute(() -> {
                String r;
                try {
                    File f = new File(localPath);
                    if (f.getParentFile() != null) f.getParentFile().mkdirs();
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
                    r = "saved " + f;
                } catch (Exception e) { r = String.valueOf(e); }
                final String out = r;
                runOnUiThread(() -> { if (out.startsWith("saved")) { dirty = false; updateTitle(); } show(out); });
            });
        }
    }

    private void commitNow(String msg, boolean force) {
        final byte[] data = editor.getText().toString().getBytes(StandardCharsets.UTF_8);
        final String curSha = sha;
        show("…");
        PlusGitHub.EXEC.execute(() -> {
            try {
                String useSha = curSha;
                if (useSha.isEmpty()) {
                    String existing = PlusGitHubFiles.sha(this, repo, branch, path);
                    if (!existing.isEmpty()) {
                        if (!force) {
                            runOnUiThread(() -> confirm(th("มีไฟล์นี้ใน repo อยู่แล้ว เขียนทับ?", "File already exists in repo. Overwrite?"),
                                () -> commitNow(msg, true)));
                            return;
                        }
                        useSha = existing;
                    }
                }
                String newSha = PlusGitHubFiles.write(this, repo, branch, path, data, msg, useSha);
                runOnUiThread(() -> {
                    sha = newSha;
                    dirty = false;
                    updateTitle();
                    show(th("คอมมิตแล้ว: ", "Committed: ") + path + " @" + branch);
                });
            } catch (Exception e) {
                final String m = String.valueOf(e.getMessage());
                runOnUiThread(() -> show(m));
            }
        });
    }

    private void more() {
        String[] labels = remote
            ? new String[] { th("โหลดใหม่จาก GitHub", "Reload from GitHub"), th("บันทึกสำเนาในเครื่อง", "Save local copy"), th("คัดลอกทั้งหมด", "Copy all"), th("เลือกทั้งหมด", "Select all") }
            : new String[] { th("โหลดไฟล์ใหม่", "Reload file"), th("คัดลอกทั้งหมด", "Copy all"), th("เลือกทั้งหมด", "Select all") };
        choose(th("เพิ่มเติม", "More"), labels, i -> {
            String l = labels[i];
            if (l.equals(labels[0])) {
                if (dirty) confirm(th("ทิ้งการแก้ไขแล้วโหลดใหม่?", "Discard edits and reload?"), this::loadContent);
                else loadContent();
            } else if (remote && i == 1) saveLocalCopy();
            else if (l.equals(th("คัดลอกทั้งหมด", "Copy all"))) copy(editor.getText().toString());
            else { editor.requestFocus(); editor.selectAll(); }
        });
    }

    private void saveLocalCopy() {
        final byte[] data = editor.getText().toString().getBytes(StandardCharsets.UTF_8);
        PlusGitHub.EXEC.execute(() -> {
            String r;
            try {
                String name = repo.substring(repo.indexOf('/') + 1);
                File out = new File(PlusGitHub.workDir(name), path);
                out.getParentFile().mkdirs();
                try (FileOutputStream o = new FileOutputStream(out)) { o.write(data); }
                r = "saved " + out;
            } catch (Exception e) { r = String.valueOf(e); }
            final String res = r;
            runOnUiThread(() -> show(res));
        });
    }

    /** Resolve a user typed local path (~/x, relative to $HOME, or absolute). */
    public static String resolveLocal(String p) {
        if (p.startsWith("/")) return p;
        return new File(TermuxConstants.TERMUX_HOME_DIR_PATH, p.startsWith("~/") ? p.substring(2) : p).getPath();
    }
}
