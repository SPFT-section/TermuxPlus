package com.termux.plus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;

import com.termux.R;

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
    private static Typeface sPixel;
    private static Typeface sPixelBold;

    /** VT323 pixel font; Thai and other missing glyphs fall back to the system font. */
    private static Typeface pixel(Context context) {
        if (sPixel == null) {
            Typeface t = null;
            try { t = ResourcesCompat.getFont(context.getApplicationContext(), R.font.vt323); }
            catch (Exception ignored) { }
            sPixel = t != null ? t : Typeface.create("monospace", Typeface.NORMAL);
        }
        return sPixel;
    }

    private static Typeface pixelBold(Context context) {
        if (sPixelBold == null) sPixelBold = Typeface.create(pixel(context), Typeface.BOLD);
        return sPixelBold;
    }

    private PlusUi() { }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Pixel-art box: 2dp "pixels", stepped corners, no anti-aliasing. */
    private static Drawable shape(int fill, int stroke, int radius, Context context) {
        return new PixelBox(fill, stroke, dp(context, 2));
    }

    /** Adds touch feedback to a flat background. */
    public static Drawable pressable(Drawable background) {
        return new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x5500E5FF), background, null);
    }

    private static final class PixelBox extends Drawable {
        private final Paint fillPaint = new Paint();
        private final Paint borderPaint = new Paint();
        private final int unit;
        private final boolean hasBorder;
        private final Path outer = new Path();
        private final Path inner = new Path();

        PixelBox(int fill, int stroke, int unit) {
            this.unit = Math.max(1, unit);
            this.hasBorder = stroke != 0;
            fillPaint.setAntiAlias(false);
            fillPaint.setColor(fill);
            borderPaint.setAntiAlias(false);
            borderPaint.setColor(stroke);
        }

        private static void notched(Path p, float l, float t, float r, float b, float n) {
            p.reset();
            p.moveTo(l + n, t);
            p.lineTo(r - n, t);
            p.lineTo(r - n, t + n);
            p.lineTo(r, t + n);
            p.lineTo(r, b - n);
            p.lineTo(r - n, b - n);
            p.lineTo(r - n, b);
            p.lineTo(l + n, b);
            p.lineTo(l + n, b - n);
            p.lineTo(l, b - n);
            p.lineTo(l, t + n);
            p.lineTo(l + n, t + n);
            p.close();
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect r = getBounds();
            if (r.width() <= 2 * unit || r.height() <= 2 * unit) {
                canvas.drawRect(r, fillPaint);
                return;
            }
            if (hasBorder) {
                notched(outer, r.left, r.top, r.right, r.bottom, unit);
                canvas.drawPath(outer, borderPaint);
                notched(inner, r.left + unit, r.top + unit, r.right - unit, r.bottom - unit, unit);
                canvas.drawPath(inner, fillPaint);
            } else {
                notched(outer, r.left, r.top, r.right, r.bottom, unit);
                canvas.drawPath(outer, fillPaint);
            }
        }

        @Override public void setAlpha(int alpha) { fillPaint.setAlpha(alpha); borderPaint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter cf) { fillPaint.setColorFilter(cf); borderPaint.setColorFilter(cf); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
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

        SpannableStringBuilder dots = new SpannableStringBuilder("■ ■ ■");
        dots.setSpan(new ForegroundColorSpan(ACCENT), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        dots.setSpan(new ForegroundColorSpan(PINK), 2, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        dots.setSpan(new ForegroundColorSpan(GRAY), 4, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView dotsView = new TextView(context);
        dotsView.setText(dots);
        dotsView.setTextSize(15);
        bar.addView(dotsView);

        TextView name = new TextView(context);
        name.setText("termuxplus");
        name.setTextSize(15);
        name.setTypeface(pixel(context));
        name.setTextColor(MUTED);
        name.setPadding(dp(context, 12), 0, 0, 0);
        name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(name);

        TextView controls = new TextView(context);
        controls.setText("_  □  ✕");
        controls.setTextSize(15);
        controls.setTypeface(pixel(context));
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
        view.setTextSize(36);
        view.setTypeface(pixelBold(context));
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
        view.setTextSize(21);
        view.setTypeface(pixelBold(context));
        view.setTextColor(TEXT);
        view.setPadding(0, 0, 0, dp(context, 9));
        return view;
    }

    public static TextView body(Context context, String text, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(18);
        view.setTypeface(pixel(context));
        view.setTextColor(color);
        view.setLineSpacing(dp(context, 4), 1f);
        return view;
    }

    public static TextView status(Context context, String label, String value, int color) {
        TextView view = new TextView(context);
        view.setText("› " + label + ": " + value);
        view.setTextSize(17);
        view.setTypeface(pixel(context));
        view.setTextColor(color);
        view.setPadding(0, dp(context, 4), 0, dp(context, 4));
        return view;
    }

    public static Button button(Context context, String text, View.OnClickListener listener) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(18);
        button.setTypeface(pixelBold(context));
        button.setTextColor(BG);
        int padH = dp(context, 14);
        int padV = dp(context, 9);
        button.setPadding(padH, padV, padH, padV);
        button.setBackground(pressable(shape(ACCENT, ACCENT, 3, context)));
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
        button.setBackground(pressable(shape(0xFF111833, BORDER, 3, context)));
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

    // ------------------------------------------------------------------ pixel icons

    /** Pixel-art icon from res/drawable, tinted. Icons are 12x12 "pixels" at 2dp each (24dp). */
    public static Drawable icon(Context context, int resId, int tint) {
        Drawable d = ResourcesCompat.getDrawable(context.getResources(), resId, context.getTheme());
        if (d == null) return null;
        d = d.mutate();
        d.setTint(tint);
        int size = dp(context, 24);
        d.setBounds(0, 0, size, size);
        return d;
    }

    /** Puts a pixel icon to the left of a button's label. */
    public static Button withIcon(Button button, int resId) {
        Context context = button.getContext();
        int tint = button.getCurrentTextColor();
        button.setCompoundDrawables(icon(context, resId, tint), null, null, null);
        button.setCompoundDrawablePadding(dp(context, 10));
        return button;
    }

    public static Button button(Context context, int iconRes, String text, View.OnClickListener listener) {
        return withIcon(button(context, text, listener), iconRes);
    }

    public static Button secondaryButton(Context context, int iconRes, String text, View.OnClickListener listener) {
        Button b = secondaryButton(context, text, listener);
        b.setCompoundDrawables(icon(context, iconRes, ACCENT), null, null, null);
        b.setCompoundDrawablePadding(dp(context, 10));
        return b;
    }

    /** Header row: pixel logo + title with cursor. */
    public static LinearLayout logoTitle(Context context, String text) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.ic_pixel_logo);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 72), dp(context, 60)));
        row.addView(logo);
        TextView t = title(context, text);
        t.setPadding(dp(context, 14), 0, 0, 0);
        row.addView(t);
        return row;
    }

    /** Mascot card: the pixel terminal cat with a caption, like the brand board. */
    public static LinearLayout mascotCard(Context context, String caption, int sizeDp) {
        LinearLayout card = card(context);
        ImageView cat = new ImageView(context);
        cat.setImageResource(R.drawable.ic_mascot);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        cat.setLayoutParams(lp);
        card.addView(cat);
        TextView text = body(context, "— " + caption + " —", MUTED);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, dp(context, 6), 0, 0);
        card.addView(text);
        return card;
    }

    /** Segmented pixel progress bar like the brand board. */
    public static View progress(Context context, int done, int total) {
        View bar = new PixelBar(context, done, total);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 14));
        lp.topMargin = dp(context, 4);
        bar.setLayoutParams(lp);
        return bar;
    }

    private static final class PixelBar extends View {
        private final Paint paint = new Paint();
        private final int done, total, unit;

        PixelBar(Context context, int done, int total) {
            super(context);
            this.done = done;
            this.total = Math.max(1, total);
            this.unit = dp(context, 2);
            paint.setAntiAlias(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            paint.setColor(BORDER);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setColor(0xFF0E1324);
            canvas.drawRect(unit, unit, w - unit, h - unit, paint);
            int segments = 20;
            int innerW = w - 4 * unit;
            int segW = Math.max(unit, (innerW - (segments - 1) * unit) / segments);
            int filled = Math.round(segments * (done / (float) total));
            for (int i = 0; i < segments; i++) {
                int x = 2 * unit + i * (segW + unit);
                paint.setColor(i < filled ? (done >= total ? GREEN : ACCENT) : 0xFF1A2140);
                canvas.drawRect(x, 2 * unit, x + segW, h - 2 * unit, paint);
            }
        }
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
        view.setTextSize(15);
        view.setTypeface(pixelBold(context));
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
