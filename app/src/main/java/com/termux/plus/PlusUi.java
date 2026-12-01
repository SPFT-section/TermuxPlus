package com.termux.plus;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class PlusUi {

    public static final int BG = 0xFFF4F6FA;
    public static final int CARD = 0xFFFFFFFF;
    public static final int TEXT = 0xFF1B1B1F;
    public static final int MUTED = 0xFF5F6368;
    public static final int ACCENT = 0xFF1565C0;
    public static final int ACCENT_DARK = 0xFF0D47A1;
    public static final int GREEN = 0xFF2E7D32;
    public static final int AMBER = 0xFFB26A00;
    public static final int RED = 0xFFC62828;

    private PlusUi() {
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static ScrollView screen(Context context) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        return scroll;
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 16);
        layout.setPadding(pad, pad, pad, dp(context, 32));
        return layout;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 14);
        card.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(context, 16));
        bg.setStroke(dp(context, 1), 0x14000000);
        card.setBackground(bg);
        card.setElevation(dp(context, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 12);
        card.setLayoutParams(lp);
        return card;
    }

    public static TextView title(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(26);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(TEXT);
        return view;
    }

    public static TextView heading(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(17);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(TEXT);
        view.setPadding(0, 0, 0, dp(context, 6));
        return view;
    }

    public static TextView body(Context context, String text, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(14);
        view.setTextColor(color);
        view.setLineSpacing(dp(context, 3), 1f);
        return view;
    }

    public static TextView status(Context context, String label, String value, int color) {
        TextView view = new TextView(context);
        view.setText(label + ": " + value);
        view.setTextSize(14);
        view.setTextColor(color);
        view.setPadding(0, dp(context, 2), 0, dp(context, 2));
        return view;
    }

    public static Button button(Context context, String text, View.OnClickListener listener) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        int padH = dp(context, 16);
        int padV = dp(context, 10);
        button.setPadding(padH, padV, padH, padV);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ACCENT);
        bg.setCornerRadius(dp(context, 12));
        button.setBackground(bg);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 8);
        button.setLayoutParams(lp);
        return button;
    }

    public static Button secondaryButton(Context context, String text, View.OnClickListener listener) {
        Button button = button(context, text, listener);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFE8EEF9);
        bg.setCornerRadius(dp(context, 12));
        button.setBackground(bg);
        button.setTextColor(ACCENT_DARK);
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
        view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, heightDp)));
        return view;
    }

    public static TextView badge(Context context, String text, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(12);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(withAlpha(color, 28));
        bg.setCornerRadius(dp(context, 8));
        view.setBackground(bg);
        int padH = dp(context, 8);
        int padV = dp(context, 3);
        view.setPadding(padH, padV, padH, padV);
        return view;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
