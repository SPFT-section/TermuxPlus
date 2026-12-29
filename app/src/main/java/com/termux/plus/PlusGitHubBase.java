package com.termux.plus;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.Callable;

/** Shared helpers for the GitHub screens: background tasks, prompts, output card. */
public abstract class PlusGitHubBase extends PlusBaseActivity {

    protected TextView output;

    protected String th(String th, String en) { return PlusLocale.isThai(this) ? th : en; }

    protected interface Callback { void run(String value); }
    protected interface IntCb { void run(int value); }

    protected LinearLayout outputCard() {
        LinearLayout card = PlusUi.card(this);
        card.addView(PlusUi.heading(this, th("ผลลัพธ์", "Output")));
        output = PlusUi.body(this, "—", PlusUi.TEXT);
        output.setTextIsSelectable(true);
        output.setTextSize(12);
        card.addView(output);
        card.addView(PlusUi.secondaryButton(this, th("คัดลอกผลลัพธ์", "Copy output"), v -> copy(output.getText().toString())));
        return card;
    }

    protected void copy(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("TermuxPlus", s));
        Toast.makeText(this, th("คัดลอกแล้ว", "Copied"), Toast.LENGTH_SHORT).show();
    }

    protected void show(String s) { if (output != null) output.setText(s); }

    /** Run work off the main thread, show its String result in the output card. */
    protected void task(Callable<String> work) {
        show("…");
        PlusGitHub.EXEC.execute(() -> {
            String r;
            try { r = work.call(); } catch (Exception e) { r = e.toString(); }
            final String out = r;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) show(out);
            });
        });
    }

    protected void ask(String title, String hint, String def, boolean secret, Callback cb) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(def == null ? "" : def);
        e.setSingleLine(true);
        e.setTextColor(PlusUi.TEXT);
        e.setHintTextColor(PlusUi.MUTED);
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout box = new LinearLayout(this);
        int p = PlusUi.dp(this, 18);
        box.setPadding(p, p / 2, p, 0);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
            .setTitle(title).setView(box)
            .setPositiveButton(android.R.string.ok, (d, w) -> cb.run(e.getText().toString().trim()))
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    protected void confirm(String msg, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton(android.R.string.ok, (d, w) -> yes.run())
            .setNegativeButton(android.R.string.cancel, null).show();
    }

    protected void choose(String title, String[] labels, IntCb pick) {
        new AlertDialog.Builder(this).setTitle(title)
            .setItems(labels, (d, which) -> pick.run(which)).show();
    }
}
