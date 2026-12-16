package com.aowmod.gl.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** On-screen keypad: D-pad, OK, two soft keys and the number keys the game uses. */
final class VirtualPad {
    static final int NONE = Integer.MIN_VALUE;
    static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5, SOFT_L = -6, SOFT_R = -7;

    private static final class Btn {
        final RectF r = new RectF();
        final String label;
        final int code;
        final boolean round;
        Btn(String label, int code, boolean round) { this.label = label; this.code = code; this.round = round; }
    }

    private final Btn[] btns = {
            new Btn("1", 49, false), new Btn("3", 51, false), new Btn("7", 55, false), new Btn("9", 57, false),
            new Btn("0", 48, false), new Btn("*", 42, false), new Btn("#", 35, false),
            new Btn("Soft L", SOFT_L, false), new Btn("Soft R", SOFT_R, false),
            new Btn("OK", FIRE, true)
    };

    private final int[] pressCount = new int[128];
    private volatile boolean dirty = true;
    private final RectF panel = new RectF();
    private boolean overlay;
    private volatile boolean shown = true;   // false: pad disembunyikan (tidak ada ruang, viewport penuh)
    private float dcx, dcy, ds;       // d-pad centre and cell size
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    boolean takeDirty() { if (!dirty) return false; dirty = false; return true; }

    synchronized void setPressed(int code, boolean on) {
        int i = code + 10;
        if (i < 0 || i >= pressCount.length) return;
        pressCount[i] = Math.max(0, pressCount[i] + (on ? 1 : -1));
        dirty = true;
    }

    private synchronized boolean isPressed(int code) {
        int i = code + 10;
        return i >= 0 && i < pressCount.length && pressCount[i] > 0;
    }

    synchronized void releaseAll() {
        java.util.Arrays.fill(pressCount, 0);
        dirty = true;
    }

    boolean contains(float x, float y) { return shown && panel.contains(x, y); }

    void setShown(boolean v) { if (shown != v) { shown = v; dirty = true; } }

    void layout(float l, float t, float r, float b, boolean overlayMode) {
        overlay = overlayMode;
        panel.set(l, t, r, b);
        float w = r - l, h = b - t;
        float gap = w * 0.012f;
        float bw = (w - gap * 8f) / 7f;
        float rowH = Math.min(h * 0.15f, bw * 1.05f);
        float rowTop = t + h * 0.02f;
        for (int i = 0; i < 7; i++) {
            float x = l + gap + i * (bw + gap);
            btns[i].r.set(x, rowTop, x + bw, rowTop + rowH);
        }
        float skH = Math.min(h * 0.17f, w * 0.15f);
        float skTop = b - skH - h * 0.03f;
        btns[7].r.set(l + w * 0.03f, skTop, l + w * 0.47f, skTop + skH);
        btns[8].r.set(l + w * 0.53f, skTop, l + w * 0.97f, skTop + skH);

        float midTop = rowTop + rowH + h * 0.03f;
        float midBot = skTop - h * 0.03f;
        float midH = midBot - midTop;
        ds = Math.min(midH / 3f, w * 0.17f);
        dcx = l + w * 0.28f;
        dcy = midTop + midH / 2f;
        float fr = Math.min(midH / 2f, w * 0.17f);
        float fx = l + w * 0.76f;
        btns[9].r.set(fx - fr, dcy - fr, fx + fr, dcy + fr);
    }

    int hit(float x, float y) {
        if (!shown) return NONE;
        float dx = x - dcx, dy = y - dcy;
        float lim = ds * 1.65f;
        if (Math.abs(dx) <= lim && Math.abs(dy) <= lim) {
            float ax = Math.abs(dx), ay = Math.abs(dy);
            if (Math.max(ax, ay) < ds * 0.4f) return NONE;
            if (ax > ay) return dx < 0 ? LEFT : RIGHT;
            return dy < 0 ? UP : DOWN;
        }
        for (Btn b : btns) {
            RectF r = b.r;
            float m = Math.min(r.width(), r.height()) * 0.08f;
            if (x >= r.left - m && x <= r.right + m && y >= r.top - m && y <= r.bottom + m) return b.code;
        }
        return NONE;
    }

    private int col(int rgb) { return ((overlay ? 130 : 255) << 24) | rgb; }

    void draw(Canvas c) {
        if (!shown) return;
        if (!overlay) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF14181D);
            c.drawRect(panel, p);
        }
        for (Btn b : btns) {
            boolean on = isPressed(b.code);
            p.setStyle(Paint.Style.FILL);
            p.setColor(col(on ? 0x4D78B8 : 0x2B323B));
            if (b.round) c.drawOval(b.r, p);
            else c.drawRoundRect(b.r, b.r.height() * 0.2f, b.r.height() * 0.2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, ds * 0.04f));
            p.setColor(col(0x55616E));
            if (b.round) c.drawOval(b.r, p);
            else c.drawRoundRect(b.r, b.r.height() * 0.2f, b.r.height() * 0.2f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(col(0xE8EEF4));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Math.min(b.r.height() * 0.5f, b.r.width() * (b.label.length() > 2 ? 0.2f : 0.5f)));
            float ty = b.r.centerY() - (p.descent() + p.ascent()) / 2f;
            c.drawText(b.label, b.r.centerX(), ty, p);
        }
        cell(c, 0, -1, UP);
        cell(c, 0, 1, DOWN);
        cell(c, -1, 0, LEFT);
        cell(c, 1, 0, RIGHT);
    }

    private void cell(Canvas c, int ox, int oy, int code) {
        float cx = dcx + ox * ds, cy = dcy + oy * ds, h = ds * 0.47f;
        boolean on = isPressed(code);
        RectF r = new RectF(cx - h, cy - h, cx + h, cy + h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col(on ? 0x4D78B8 : 0x2B323B));
        c.drawRoundRect(r, h * 0.3f, h * 0.3f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, ds * 0.04f));
        p.setColor(col(0x55616E));
        c.drawRoundRect(r, h * 0.3f, h * 0.3f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col(0xE8EEF4));
        float a = h * 0.5f;
        path.reset();
        if (code == UP) { path.moveTo(cx, cy - a); path.lineTo(cx - a, cy + a * 0.7f); path.lineTo(cx + a, cy + a * 0.7f); }
        else if (code == DOWN) { path.moveTo(cx, cy + a); path.lineTo(cx - a, cy - a * 0.7f); path.lineTo(cx + a, cy - a * 0.7f); }
        else if (code == LEFT) { path.moveTo(cx - a, cy); path.lineTo(cx + a * 0.7f, cy - a); path.lineTo(cx + a * 0.7f, cy + a); }
        else { path.moveTo(cx + a, cy); path.lineTo(cx - a * 0.7f, cy - a); path.lineTo(cx - a * 0.7f, cy + a); }
        path.close();
        c.drawPath(path, p);
    }
}
