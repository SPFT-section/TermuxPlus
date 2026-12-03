package com.termux.plus;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.termux.R;

/**
 * Small programmatic UI kit for the TermuxPlus screens.
 *
 * Colors come from {@code res/values/plus_colors.xml} (and the {@code values-night} override), so the
 * whole app follows the system light/dark setting. Change the look in one place: the color resources.
 */
public final class PlusUi {

    /** Visual state of a status row / badge. */
    public enum State { OK, WARN, BAD, IDLE }

    private PlusUi() {
    }

    // ------------------------------------------------------------------------------------
    // Tokens
    // ------------------------------------------------------------------------------------

    public static int bg(Context c) { return ContextCompat.getColor(c, R.color.plus_bg); }
    public static int surface(Context c) { return ContextCompat.getColor(c, R.color.plus_surface); }
    public static int line(Context c) { return ContextCompat.getColor(c, R.color.plus_line); }
    public static int text(Context c) { return ContextCompat.getColor(c, R.color.plus_text); }
    public static int muted(Context c) { return ContextCompat.getColor(c, R.color.plus_muted); }
    public static int accent(Context c) { return ContextCompat.getColor(c, R.color.plus_accent); }
    public static int onAccent(Context c) { return ContextCompat.getColor(c, R.color.plus_on_accent); }
    public static int accentSoft(Context c) { return ContextCompat.getColor(c, R.color.plus_accent_soft); }
    public static int codeBg(Context c) { return ContextCompat.getColor(c, R.color.plus_code_bg); }

    public static int stateColor(Context c, State state) {
        switch (state) {
            case OK: return ContextCompat.getColor(c, R.color.plus_ok);
            case WARN: return ContextCompat.getColor(c, R.color.plus_warn);
            case BAD: return ContextCompat.getColor(c, R.color.plus_bad);
            default: return muted(c);
        }
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // ------------------------------------------------------------------------------------
    // Containers
    // ------------------------------------------------------------------------------------

    public static ScrollView screen(Context context) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg(context));
        return scroll;
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(context, 18), dp(context, 20), dp(context, 18), dp(context, 36));
        return layout;
    }

    /** Flat surface with a hairline border (no drop shadow). Rows are added directly to it. */
    public static LinearLayout panel(Context context) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(surface(context));
        shape.setCornerRadius(dp(context, 14));
        shape.setStroke(dp(context, 1), line(context));
        panel.setBackground(shape);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 14);
        panel.setLayoutParams(lp);
        return panel;
    }

    /** Padded variant of {@link #panel(Context)} for free-form content. */
    public static LinearLayout card(Context context) {
        LinearLayout card = panel(context);
        int pad = dp(context, 16);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    public static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(line(context));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1)));
        lp.leftMargin = dp(context, 16);
        view.setLayoutParams(lp);
        return view;
    }

    public static View gap(Context context, int heightDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, heightDp)));
        return view;
    }

    // ------------------------------------------------------------------------------------
    // Text
    // ------------------------------------------------------------------------------------

    public static TextView title(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(28);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(text(context));
        return view;
    }

    public static TextView subtitle(Context context, String text) {
        TextView view = body(context, text, muted(context));
        view.setPadding(0, dp(context, 4), 0, dp(context, 16));
        return view;
    }

    /** Section label shown above a group of rows. Sentence case, quiet. */
    public static TextView section(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(14);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(muted(context));
        view.setPadding(dp(context, 4), dp(context, 6), 0, dp(context, 8));
        return view;
    }

    public static TextView heading(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(17);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(text(context));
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

    public static TextView mutedText(Context context, String text) {
        return body(context, text, muted(context));
    }

    /** Monospace block for commands, paths and command output. */
    public static TextView code(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(12.5f);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextColor(text(context));
        view.setTextIsSelectable(true);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(codeBg(context));
        shape.setCornerRadius(dp(context, 8));
        view.setBackground(shape);
        int pad = dp(context, 10);
        view.setPadding(pad, pad, pad, pad);
        return view;
    }

    public static TextView badge(Context context, String text, State state) {
        int color = stateColor(context, state);
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(12);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(withAlpha(color, 32));
        shape.setCornerRadius(dp(context, 8));
        view.setBackground(shape);
        view.setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3));
        return view;
    }

    // ------------------------------------------------------------------------------------
    // Buttons
    // ------------------------------------------------------------------------------------

    private static RippleDrawable ripple(Context context, int fill, int stroke, float radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(context, radiusDp));
        if (stroke != 0) shape.setStroke(dp(context, 1), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(context, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(text(context), 40)), shape, mask);
    }

    private static Button baseButton(Context context, String text, int fill, int stroke, int textColor,
                                     View.OnClickListener listener) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(textColor);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setStateListAnimator(null);
        button.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        button.setBackground(ripple(context, fill, stroke, 12));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 8);
        button.setLayoutParams(lp);
        return button;
    }

    /** The one filled button on a screen. */
    public static Button button(Context context, String text, View.OnClickListener listener) {
        return baseButton(context, text, accent(context), 0, onAccent(context), listener);
    }

    public static Button secondaryButton(Context context, String text, View.OnClickListener listener) {
        return baseButton(context, text, accentSoft(context), 0, accent(context), listener);
    }

    public static Button outlineButton(Context context, String text, View.OnClickListener listener) {
        return baseButton(context, text, 0, line(context), text(context), listener);
    }

    public static LinearLayout twoButtons(Context context, Button left, Button right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams r = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l.rightMargin = dp(context, 5);
        r.leftMargin = dp(context, 5);
        left.setLayoutParams(l);
        right.setLayoutParams(r);
        row.addView(left);
        row.addView(right);
        return row;
    }

    // ------------------------------------------------------------------------------------
    // Rows
    // ------------------------------------------------------------------------------------

    /** A tappable row: title, optional subtitle, chevron. Add it to a {@link #panel(Context)}. */
    public static LinearLayout listRow(Context context, String title, String subtitle, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 16), dp(context, 13), dp(context, 12), dp(context, 13));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(context);
        t.setText(title);
        t.setTextSize(15.5f);
        t.setTextColor(text(context));
        texts.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = body(context, subtitle, muted(context));
            s.setTextSize(13);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (listener != null) {
            TextView chevron = new TextView(context);
            chevron.setText("›");
            chevron.setTextSize(22);
            chevron.setTextColor(muted(context));
            row.addView(chevron);
            row.setBackground(ripple(context, 0, 0, 0));
            row.setOnClickListener(listener);
        }
        return row;
    }

    /** Status row: colored dot, label, and a value line that can be updated later. */
    public static final class StatusRow {
        public final LinearLayout view;
        private final View dot;
        private final TextView value;
        private final Context context;

        StatusRow(Context context, String label, View.OnClickListener listener) {
            this.context = context;
            view = new LinearLayout(context);
            view.setOrientation(LinearLayout.HORIZONTAL);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(context, 16), dp(context, 12), dp(context, 12), dp(context, 12));

            dot = new View(context);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(context, 10), dp(context, 10));
            dotLp.rightMargin = dp(context, 14);
            view.addView(dot, dotLp);

            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(context);
            name.setText(label);
            name.setTextSize(15.5f);
            name.setTextColor(text(context));
            texts.addView(name);
            value = body(context, "…", muted(context));
            value.setTextSize(13);
            texts.addView(value);
            view.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (listener != null) {
                TextView chevron = new TextView(context);
                chevron.setText("›");
                chevron.setTextSize(22);
                chevron.setTextColor(muted(context));
                view.addView(chevron);
                view.setBackground(ripple(context, 0, 0, 0));
                view.setOnClickListener(listener);
            }
            set("…", State.IDLE);
        }

        public void set(String text, State state) {
            value.setText(text);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(stateColor(context, state));
            dot.setBackground(shape);
        }
    }

    public static StatusRow statusRow(Context context, String label, View.OnClickListener listener) {
        return new StatusRow(context, label, listener);
    }
}
