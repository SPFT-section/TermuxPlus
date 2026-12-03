package com.termux.plus;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Terminal background: Pixel Dark colour with a dim pixel-art "termuxplus" watermark. */
public final class PixelWatermark extends Drawable {
    private static final String[][] G = {
        {"..#..", "..#..", "#####", "..#..", "..#..", "..#..", "...##"}, // t
        {".###.", "#...#", "#...#", "#####", "#....", "#...#", ".###."}, // e
        {"####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"}, // r
        {"#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"}, // m
        {"#...#", "#...#", "#...#", "#...#", "#...#", "#..##", ".##.#"}, // u
        {"#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"}, // x
        {"####.", "#...#", "#...#", "####.", "#....", "#....", "#...."}, // p
        {".##..", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."}, // l
        {"#...#", "#...#", "#...#", "#...#", "#...#", "#..##", ".##.#"}, // u
        {".####", "#....", "#....", ".###.", "....#", "....#", "####."}, // s
    };
    private static final int BG = 0xFF0B0F1A;
    private static final int CYAN = 0x2400E5FF;
    private static final int PURPLE = 0x388A2BE2;

    private final Paint paint = new Paint();
    private final float density;

    public PixelWatermark(float density) {
        this.density = density;
        paint.setAntiAlias(false);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect r = getBounds();
        canvas.drawColor(BG);
        int cells = G.length * 5 + (G.length - 1);
        int unit = Math.max((int) (2 * density), (int) (r.width() * 0.84f / cells));
        float w = cells * unit, h = 7 * unit;
        float x0 = r.left + (r.width() - w) / 2f;
        float y0 = r.top + r.height() * 0.42f - h / 2f;
        for (int g = 0; g < G.length; g++) {
            paint.setColor(g >= 6 ? PURPLE : CYAN);
            float gx = x0 + g * 6 * unit;
            for (int y = 0; y < 7; y++)
                for (int x = 0; x < 5; x++)
                    if (G[g][y].charAt(x) == '#')
                        canvas.drawRect(gx + x * unit, y0 + y * unit, gx + (x + 1) * unit, y0 + (y + 1) * unit, paint);
        }
        // blinking-cursor style underscore under the name
        paint.setColor(CYAN);
        canvas.drawRect(x0, y0 + h + unit * 2, x0 + 6 * unit, y0 + h + unit * 3, paint);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
