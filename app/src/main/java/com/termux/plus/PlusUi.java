package com.termux.plus;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Presentation-only styling shared by TermuxPlus companion screens.
 * No command execution, terminal, API, permission or boot behaviour lives here.
 */
public final class PlusUi {

    public static final int BG = 0xFF0B0F1A;
    public static final int CARD = 0xFF0E1324;
    public static final int TEXT = 0xFFE6E9FF;
    public static final int MUTED = 0xFF8B93B3;
    public static final int ACCENT = 0xFF00E5FF;
    public static final int ACCENT_DARK = 0xFF00B8D4;
    public static final int PURPLE = 0xFF8A2BE2;
    public static final int GREEN = 0xFF55D6A4;
    public static final int GRAY = 0xFF6B7280;
    public static final int PINK = 0xFFE879F9;
    public static final int AMBER = 0xFFFFC56B;
    public static final int RED = 0xFFFF718A;
    private static final int BORDER = 0xFF3F4599;
    private static final Typeface PIXEL = Typeface.create("monospace", Typeface.NORMAL);
    private static final Typeface PIXEL_BOLD = Typeface.create("monospace", Typeface.BOLD);

    private PlusUi() { }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable shape(int fill, int stroke, int radius, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, Math.min(radius, 3)));
        if (stroke != 0) drawable.setStroke(dp(context, 2), stroke);
        return drawable;
    }

    public static ScrollView screen(Context context) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);
        return scroll;
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int horizontal = dp(context, 18);
        layout.setPadding(horizontal, dp(context, 22), horizontal, dp(context, 36));
        return layout;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 14);
        card.setPadding(pad, dp(context, 10), pad, pad);
        card.setBackground(shape(CARD, BORDER, 3, context));
        card.setElevation(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 13);
        card.setLayoutParams(lp);
        card.addView(windowBar(context));
        return card;
    }

    /** Terminal-window title bar: three dots, app name and window controls. */
    private static View windowBar(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, dp(context, 8));

        SpannableStringBuilder dots = new SpannableStringBuilder("● ● ●");
        dots.setSpan(new ForegroundColorSpan(ACCENT), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        dots.setSpan(new ForegroundColorSpan(PINK), 2, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        dots.setSpan(new ForegroundColorSpan(GRAY), 4, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView dotsView = new TextView(context);
        dotsView.setText(dots);
        dotsView.setTextSize(11);
        bar.addView(dotsView);

        TextView name = new TextView(context);
        name.setText("termuxplus");
        name.setTextSize(11);
        name.setTypeface(PIXEL);
        name.setTextColor(MUTED);
        name.setPadding(dp(context, 12), 0, 0, 0);
        name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(name);

        TextView controls = new TextView(context);
        controls.setText("_  □  ✕");
        controls.setTextSize(11);
        controls.setTypeface(PIXEL);
        controls.setTextColor(GRAY);
        bar.addView(controls);

        // Divider line under the title bar
        LinearLayout wrap = new LinearLayout(context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(bar);
        View line = new View(context);
        line.setBackgroundColor(BORDER);
        line.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1)));
        wrap.addView(line);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(context, 10);
        wrap.setLayoutParams(wlp);
        return wrap;
    }

    public static TextView title(Context context, String text) {
        TextView view = new TextView(context);
        SpannableStringBuilder sb = new SpannableStringBuilder(text + " ▌");
        sb.setSpan(new ForegroundColorSpan(ACCENT), text.length() + 1, sb.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(sb);
        view.setTextSize(27);
        view.setTypeface(PIXEL_BOLD);
        view.setLetterSpacing(0.015f);
        view.setTextColor(TEXT);
        view.setPadding(0, 0, 0, dp(context, 5));
        return view;
    }

    public static TextView heading(Context context, String text) {
        TextView view = new TextView(context);
        SpannableStringBuilder sb = new SpannableStringBuilder("■  " + text);
        sb.setSpan(new ForegroundColorSpan(PURPLE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(sb);
        view.setTextSize(15);
        view.setTypeface(PIXEL_BOLD);
        view.setTextColor(TEXT);
        view.setPadding(0, 0, 0, dp(context, 9));
        return view;
    }

    public static TextView body(Context context, String text, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(13);
        view.setTypeface(PIXEL);
        view.setTextColor(color);
        view.setLineSpacing(dp(context, 4), 1f);
        return view;
    }

    public static TextView status(Context context, String label, String value, int color) {
        TextView view = new TextView(context);
        view.setText("› " + label + ": " + value);
        view.setTextSize(12);
        view.setTypeface(PIXEL);
        view.setTextColor(color);
        view.setPadding(0, dp(context, 4), 0, dp(context, 4));
        return view;
    }

    public static Button button(Context context, String text, View.OnClickListener listener) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setTypeface(PIXEL_BOLD);
        button.setTextColor(BG);
        int padH = dp(context, 14);
        int padV = dp(context, 9);
        button.setPadding(padH, padV, padH, padV);
        button.setBackground(shape(ACCENT, ACCENT, 3, context));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setStateListAnimator(null);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 8);
        button.setLayoutParams(lp);
        return button;
    }

    public static Button secondaryButton(Context context, String text, View.OnClickListener listener) {
        Button button = button(context, text, listener);
        button.setBackground(shape(0xFF111833, BORDER, 3, context));
        button.setTextColor(TEXT);
        return button;
    }

    public static LinearLayout twoButtons(Context context, Button left, Button right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ((LinearLayout.LayoutParams) left.getLayoutParams()).rightMargin = dp(context, 5);
        ((LinearLayout.LayoutParams) right.getLayoutParams()).leftMargin = dp(context, 5);
        row.addView(left);
        row.addView(right);
        return row;
    }

    public static View gap(Context context, int heightDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(context, heightDp)));
        return view;
    }

    public static TextView badge(Context context, String text, int color) {
        TextView view = new TextView(context);
        view.setText("◆ " + text);
        view.setTextSize(11);
        view.setTypeface(PIXEL_BOLD);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setBackground(shape(withAlpha(color, 24), withAlpha(color, 100), 3, context));
        int padH = dp(context, 9);
        int padV = dp(context, 5);
        view.setPadding(padH, padV, padH, padV);
        return view;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
