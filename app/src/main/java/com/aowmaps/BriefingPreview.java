package com.aowmaps;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Layar briefing game digambar ulang untuk pratinjau editor, memakai aset asli yang sudah ada di APK:
 * latar globe {@code /bg_menu.png} (cover, jangkar atas, sama seperti Image.replacementBg di game),
 * panel {@code /rmbg.png} dengan klip sudut yang sama seperti rmn.panel di game, dan lembar glyph
 * font game 123x36 ({@code hud/unit_font.png} di assets, identik dengan entri 70 paket {@code /i0}).
 *
 * Geometri mengikuti layar asli 1600x720: pratinjau berasio 20:9, panel di x 560-1040, y 160-565.
 * Di dalam panel dipakai koordinat logis game 240x320 (panel di (46,100) ukuran 149x123, judul di
 * y 106, isi mulai area y 124 tinggi 89, pitch baris 14, glyph tinggi 7, panah gulir di y 218),
 * persis rmn.ccBox. Bingkai sci-fi di sekeliling panel digambar prosedural meniru screenshot;
 * ornamen bingkai aslinya bukan aset terpisah di resources, jadi detailnya pendekatan.
 *
 * Tabel glyph (batas x tiap band, y, tinggi) adalah tabel font game sendiri; peta karakter ->
 * (band, indeks) untuk A-Z 0-9 spasi .,!?:-'/() sesuai tabel karakter game. Lebar maju tiap
 * huruf = lebar glyph + 1, sama seperti penggambar teks game.
 */
final class BriefingPreview extends View {
    // ---- tabel font game: band 0 = A-P, 1 = Q-Z + spasi, 2 = 0-9 + tanda baca, 3 = ( )
    private static final int[][] BAND_X = {
            {0, 8, 16, 24, 32, 39, 46, 54, 62, 68, 75, 83, 90, 99, 107, 115, 123},
            {0, 9, 17, 25, 33, 41, 49, 59, 67, 75, 83, 90, 98, 106, 114, 122},
            {0, 7, 11, 18, 25, 32, 39, 46, 52, 59, 66, 71, 77, 79, 82, 84, 87, 89, 96, 104, 107},
            {0, 7, 11, 18, 25, 32, 39, 46, 52, 59, 66, 72, 80, 89, 98, 106, 110, 114},
    };
    private static final int[] BAND_Y = {0, 7, 16, 24};
    private static final int[] BAND_H = {7, 9, 8, 7};
    private static final int[] BAND_DY = {0, -1, 0, 0};

    /** {band, indeks} glyph untuk satu karakter layar (sudah huruf besar hasil sanitize), null = spasi. */
    static int[] glyphOf(char c) {
        if (c >= 'A' && c <= 'P') return new int[]{0, c - 'A'};
        if (c >= 'Q' && c <= 'Z') return new int[]{1, c - 'Q'};
        if (c >= '0' && c <= '9') return new int[]{2, c - '0'};
        switch (c) {
            case '-': return new int[]{2, 10};
            case '.': return new int[]{2, 12};
            case ',': return new int[]{2, 13};
            case ':': return new int[]{2, 14};
            case '!': return new int[]{2, 16};
            case '?': return new int[]{2, 17};
            case '/': return new int[]{2, 18};
            case '\'': return new int[]{2, 19};
            case '(': return new int[]{3, 15};
            case ')': return new int[]{3, 16};
            default: return new int[]{1, 10};   // spasi (dan karakter lain yang lolos sanitize)
        }
    }

    static int glyphWidth(char c) {
        int[] g = glyphOf(c);
        return BAND_X[g[0]][g[1] + 1] - BAND_X[g[0]][g[1]];
    }

    /** Lebar baris dalam piksel logis game: jumlah lebar glyph + 1 antar huruf. */
    static int textWidth(String s) {
        if (s == null || s.length() == 0) return 0;
        int w = s.length() - 1;
        for (int i = 0; i < s.length(); i++) w += glyphWidth(s.charAt(i));
        return w;
    }

    // ---- aset (dimuat sekali, dipakai semua pratinjau)
    private static boolean assetsTried;
    private static Bitmap bgBmp, panelBmp, fontBmp;

    private static InputStream openRes(String name) {
        try {
            InputStream in = com.aowmod.gl.android.Res.open(BriefingPreview.class, name);
            if (in != null) return in;
        } catch (Throwable ignored) { }
        return BriefingPreview.class.getResourceAsStream(name);
    }

    private static Bitmap decode(InputStream in, int sample) {
        if (in == null) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeStream(in, null, o);
        } catch (Throwable t) {
            return null;
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
        }
    }

    /** Lembar font dari paket /i0 entri 70 (cadangan bila assets hud/unit_font.png tidak terbaca). */
    private static Bitmap fontFromI0() {
        InputStream in = openRes("/i0");
        if (in == null) return null;
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            byte[] d = bos.toByteArray();
            int p = 0;
            for (int e = 0; e <= 70 && p + 3 <= d.length; e++) {
                int len = ((d[p] & 255) << 16) | ((d[p + 1] & 255) << 8) | (d[p + 2] & 255);
                p += 3;
                if (len < 0 || p + len > d.length) return null;
                if (e == 70) return decode(new ByteArrayInputStream(d, p, len), 1);
                p += len;
            }
            return null;
        } catch (Throwable t) {
            return null;
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
        }
    }

    private static synchronized void loadAssets(Context c) {
        if (assetsTried) return;
        assetsTried = true;
        bgBmp = decode(openRes("/bg_menu.png"), 2);          // 768x360 cukup untuk pratinjau
        panelBmp = decode(openRes("/rmbg.png"), 1);
        try {
            fontBmp = decode(c.getAssets().open("hud/unit_font.png"), 1);
        } catch (Throwable t) {
            fontBmp = null;
        }
        if (fontBmp != null && (fontBmp.getWidth() != 123 || fontBmp.getHeight() != 36)) fontBmp = null;
        if (fontBmp == null) fontBmp = fontFromI0();
    }

    // ---- isi
    private String title = "";
    private List<String> head = new ArrayList<String>();
    private List<String> lines = new ArrayList<String>();
    private int top, rows = 6;

    private final Paint bmpPaint = new Paint();
    private final Paint fill = new Paint();
    private final Paint stroke = new Paint();
    private final Paint textPaint = new Paint();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private final Path path = new Path();

    BriefingPreview(Context c) {
        super(c);
        loadAssets(c);
        bmpPaint.setFilterBitmap(true);   // glyph kecil tetap terbaca; nearest membuang piksel garis
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setAntiAlias(true);
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setColor(0xFFD7C3FF);
        textPaint.setAntiAlias(true);
    }

    /** Judul di atas garis (nama campaign / "MISSION n"), head = judul misi kartu (kosong untuk Intro). */
    void setContent(String title, List<String> head, List<String> lines, int top, int rows) {
        this.title = title == null ? "" : title;
        this.head = head == null ? new ArrayList<String>() : head;
        this.lines = lines == null ? new ArrayList<String>() : lines;
        this.top = top;
        this.rows = rows;
        StringBuilder cd = new StringBuilder(this.title);
        for (String h : this.head) cd.append('\n').append(h);
        for (int i = 0; i < rows && top + i < this.lines.size(); i++)
            cd.append('\n').append(this.lines.get(top + i));
        setContentDescription(cd.toString());
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        float d = getResources().getDisplayMetrics().density;
        int avail = MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED
                ? (int) (460 * d) : MeasureSpec.getSize(wSpec);
        int w = Math.min(avail, (int) (460 * d + 0.5f));
        if (w <= 0) w = (int) (320 * d + 0.5f);
        int h = w * 9 / 20;                       // rasio layar game 1600x720
        int maxH = (int) (300 * d + 0.5f);
        if (h > maxH) { h = maxH; w = h * 20 / 9; }
        setMeasuredDimension(w, h);
    }

    // koordinat logis game -> piksel pratinjau (panel logis (46,100) 149x123 di x 560-1040/1600, y 160/720)
    private float px, py, sx, sy;
    private float X(float lx) { return px + (lx - 46f) * sx; }
    private float Y(float ly) { return py + (ly - 100f) * sy; }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        // latar globe: cover, jangkar atas (judul GLOBAL LIBERATION utuh), tengah horizontal
        if (bgBmp != null) {
            float sc = Math.max(w / (float) bgBmp.getWidth(), h / (float) bgBmp.getHeight());
            float bw = bgBmp.getWidth() * sc, bh = bgBmp.getHeight() * sc;
            dst.set((w - bw) / 2f, 0, (w + bw) / 2f, bh);
            c.drawBitmap(bgBmp, null, dst, bmpPaint);
        } else {
            c.drawColor(0xFF1D1030);
        }

        float pw = w * 480f / 1600f;
        px = (w - pw) / 2f;
        py = h * 160f / 720f;
        sx = pw / 149f;
        sy = sx;   // panel 149x123 dipertahankan rasionya

        drawPanel(c);
        drawFrame(c);
        drawCaps(c);

        drawLine(c, title, 106f);
        int n17 = head.isEmpty() ? 0 : head.size() + 1;
        int n18 = Math.min(lines.size(), rows);
        int n19 = Math.max(1, n17 + n18);
        float y0 = 124f + (89f - ((n19 - 1) * 14f + 7f)) / 2f;
        for (int i = 0; i < head.size(); i++) drawLine(c, head.get(i), y0 + i * 14f);
        y0 += n17 * 14f;
        for (int i = 0; i < rows && top + i < lines.size(); i++)
            drawLine(c, lines.get(top + i), y0 + i * 14f);

        // panah gulir game: bawah terang bila masih ada halaman, atas terang bila sudah digulir
        fill.setColor(top + rows < lines.size() ? 0xFFD9BBFF : 0xFF4B2488);
        path.reset();
        path.moveTo(X(108), Y(218)); path.lineTo(X(116), Y(218)); path.lineTo(X(112), Y(222));
        path.close();
        c.drawPath(path, fill);
        fill.setColor(top > 0 ? 0xFFD9BBFF : 0xFF4B2488);
        path.reset();
        path.moveTo(X(124), Y(222)); path.lineTo(X(132), Y(222)); path.lineTo(X(128), Y(218));
        path.close();
        c.drawPath(path, fill);
    }

    /** Panel rmbg dengan tiga klip sudut yang sama seperti game. */
    private void drawPanel(Canvas c) {
        float[][] clips = {{56, 100, 129, 121}, {46, 108, 149, 106}, {108, 216, 9, 7}};
        dst.set(px, py, px + 149f * sx, py + 123f * sy);
        for (float[] cl : clips) {
            c.save();
            c.clipRect(X(cl[0]), Y(cl[1]), X(cl[0] + cl[2]), Y(cl[1] + cl[3]));
            if (panelBmp != null) c.drawBitmap(panelBmp, null, dst, bmpPaint);
            else { fill.setColor(0xFF2D0043); c.drawRect(dst, fill); }
            c.restore();
        }
        if (panelBmp == null) {   // garis pemisah judul bila aset panel hilang (posisi fallback game)
            fill.setColor(0xFF7A3FC4);
            c.drawRect(X(78), Y(121), X(170), Y(124), fill);
        }
    }

    /** Bingkai ungu berbingkai meniru screenshot: garis luar sudut potong, garis dalam, siku sudut, ornamen atas-kiri/bawah-kanan. */
    private void drawFrame(Canvas c) {
        // ornamen bertangga atas-kiri dan bawah-kanan
        stroke.setColor(0xFFB26BFF);
        stroke.setStrokeWidth(Math.max(1f, 1.1f * sx));
        path.reset();
        path.moveTo(X(43), Y(104)); path.lineTo(X(43), Y(98)); path.lineTo(X(49), Y(92));
        path.lineTo(X(112), Y(92));
        c.drawPath(path, stroke);
        path.reset();
        path.moveTo(X(197), Y(219)); path.lineTo(X(197), Y(225)); path.lineTo(X(191), Y(231));
        path.lineTo(X(128), Y(231));
        c.drawPath(path, stroke);
        // garis luar
        stroke.setColor(0xFF9D4EDD);
        stroke.setStrokeWidth(Math.max(1f, 1.4f * sx));
        cutRect(43, 97, 197, 226, 7);
        c.drawPath(path, stroke);
        // garis dalam tipis
        stroke.setColor(0x99C9A8E8);
        stroke.setStrokeWidth(Math.max(1f, 0.7f * sx));
        cutRect(47.5f, 101.5f, 192.5f, 221.5f, 5);
        c.drawPath(path, stroke);
        // siku sudut dalam
        stroke.setColor(0xFF7A3FC4);
        stroke.setStrokeWidth(Math.max(1f, 1.8f * sx));
        bracket(c, 53, 107, 1, 1); bracket(c, 187, 107, -1, 1);
        bracket(c, 53, 216, 1, -1); bracket(c, 187, 216, -1, -1);
        // batang ornamen sisi kiri/kanan
        fill.setColor(0xFF3A1470);
        c.drawRect(X(39.5f), Y(138), X(43.5f), Y(196), fill);
        c.drawRect(X(196.5f), Y(148), X(200.5f), Y(206), fill);
        stroke.setColor(0xFF9D4EDD);
        stroke.setStrokeWidth(Math.max(1f, 0.9f * sx));
        c.drawRect(X(39.5f), Y(138), X(43.5f), Y(196), stroke);
        c.drawRect(X(196.5f), Y(148), X(200.5f), Y(206), stroke);
    }

    private void cutRect(float l, float t, float r, float b, float cut) {
        path.reset();
        path.moveTo(X(l + cut), Y(t));
        path.lineTo(X(r - cut), Y(t)); path.lineTo(X(r), Y(t + cut));
        path.lineTo(X(r), Y(b - cut)); path.lineTo(X(r - cut), Y(b));
        path.lineTo(X(l + cut), Y(b)); path.lineTo(X(l), Y(b - cut));
        path.lineTo(X(l), Y(t + cut));
        path.close();
    }

    private void bracket(Canvas c, float x, float y, int dx, int dy) {
        path.reset();
        path.moveTo(X(x + dx * 13), Y(y));
        path.lineTo(X(x), Y(y));
        path.lineTo(X(x), Y(y + dy * 13));
        c.drawPath(path, stroke);
    }

    /** Strip warna sisi panel (caps game di (40,167) 6x21 dan (195,167) 5x21, warna berganti tiap baris). */
    private void drawCaps(Canvas c) {
        int[][] capL = {{7099005, 4860252, 3280197, 2555962, 2555962, 2555962},
                        {7361155, 5122404, 3607888, 2883654, 2883654, 2883654}};
        int[][] capR = {{2818112, 2818112, 3542346, 5122402, 7361155},
                        {3211341, 3211341, 3870038, 5450092, 7623306}};
        drawCap(c, capL, 40);
        drawCap(c, capR, 195);
    }

    private void drawCap(Canvas c, int[][] cols, int lx) {
        for (int r = 0; r < 21; r++) {
            int[] row = cols[(167 + r) % 2 == 0 ? 0 : 1];
            for (int i = 0; i < row.length; i++) {
                fill.setColor(0xFF000000 | row[i]);
                c.drawRect(X(lx + i), Y(167 + r), X(lx + i + 1), Y(168 + r), fill);
            }
        }
    }

    /** Satu baris teks tengah di x logis 120, y logis = atas glyph. */
    private void drawLine(Canvas c, String s, float ly) {
        if (s == null || s.length() == 0) return;
        if (fontBmp == null) {   // cadangan: monospace lavender, ukuran setara glyph 7 logis
            textPaint.setTextSize(8.5f * sy);
            float tw = textPaint.measureText(s);
            c.drawText(s, X(120) - tw / 2f, Y(ly + 7), textPaint);
            return;
        }
        float x = 120f - textWidth(s) / 2f;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int[] g = glyphOf(ch);
            int gw = BAND_X[g[0]][g[1] + 1] - BAND_X[g[0]][g[1]];
            src.set(BAND_X[g[0]][g[1]], BAND_Y[g[0]], BAND_X[g[0]][g[1] + 1], BAND_Y[g[0]] + BAND_H[g[0]]);
            dst.set(X(x), Y(ly + BAND_DY[g[0]]), X(x + gw), Y(ly + BAND_DY[g[0]] + BAND_H[g[0]]));
            c.drawBitmap(fontBmp, src, dst, bmpPaint);
            x += gw + 1;
        }
    }
}
