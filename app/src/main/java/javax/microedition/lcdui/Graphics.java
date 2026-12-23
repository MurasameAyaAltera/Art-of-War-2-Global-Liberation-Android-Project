package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

/** MIDP Graphics on top of an Android Canvas. Clip and translate are tracked here (Android cannot enlarge a clip). */
public class Graphics {
    public static final int HCENTER = 1, VCENTER = 2, LEFT = 4, RIGHT = 8, TOP = 16, BOTTOM = 32, BASELINE = 64;
    public static final int SOLID = 0, DOTTED = 1;

    /** Gambar tujuan (diisi Image.getGraphics). */
    Image owner;

    private final android.graphics.Canvas base;
    private android.graphics.Canvas cv;   // tujuan gambar saat ini: base, atau lapisan popup selama begin()..end()
    private final int sw, sh;
    private int tx, ty;
    private int cx, cy, cw, ch;     // clip in absolute (device) coordinates
    private int color;              // 0xRRGGBB
    private Font font;
    private int stroke;
    private final Paint fillPaint = new Paint();
    private final Paint linePaint = new Paint();
    private final Paint bmpPaint = new Paint();
    private final Matrix matrix = new Matrix();
    private final float[] mv = new float[9];
    private final Rect srcR = new Rect(), dstR = new Rect();
    private final RectF rectF = new RectF();
    private final Path path = new Path();

    Graphics(android.graphics.Canvas c, int w, int h) {
        base = c; cv = c; sw = w; sh = h;
        fillPaint.setAntiAlias(false);
        fillPaint.setStyle(Paint.Style.FILL);
        linePaint.setAntiAlias(false);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(1f);
        bmpPaint.setAntiAlias(false);
        bmpPaint.setFilterBitmap(false);
        bmpPaint.setDither(false);
        reset();
    }

    void reset() {
        tx = 0; ty = 0; cx = 0; cy = 0; cw = sw; ch = sh;
        font = Font.getDefaultFont();
        stroke = SOLID;
        setColor(0);
    }

    /** true selama drawRegion dari lembar font game (123x36): teks di lapisan HUD atas/popup masuk lapisan teks terpisah (selalu tajam). */
    private boolean textOp;
    private static boolean isFont(Image i) { return i != null && i.getWidth() == 123 && i.getHeight() == 36; }

    private boolean begin() {
        if (cw <= 0 || ch <= 0) return false;
        cv = isBuffer(owner) ? (Bridge.hudTopOn ? (textOp ? hudTextCanvas() : hudCanvas()) : Bridge.popupOn ? (textOp ? popupTextCanvas() : layerCanvas()) : base) : base;
        cv.save();
        cv.clipRect(cx, cy, cx + cw, cy + ch);
        return true;
    }

    private void end() { cv.restore(); cv = base; textOp = false; }

    // ---- lapisan popup (Bridge.popupOn): seukuran buffer dunia, transparan selain popup ----
    private static Bitmap layer, layerShown;
    private static android.graphics.Canvas layerCv;
    private static boolean layerUsed, shownUsed;
    private static int blitX, blitY;            // posisi buffer dunia di layar pada blit terakhir (a.paint)
    private static int shownX, shownY;

    private static boolean isBuffer(Image i) { return i != null && i.getWidth() == Bridge.bufW && i.getHeight() == Bridge.bufH; }
    private static android.graphics.Canvas layerCanvas() {
        synchronized (Graphics.class) {
            if (layer == null || layer.getWidth() != Bridge.bufW || layer.getHeight() != Bridge.bufH) {
                layer = Bitmap.createBitmap(Bridge.bufW, Bridge.bufH, Bitmap.Config.ARGB_8888);
                layerCv = new android.graphics.Canvas(layer);
            }
            layerUsed = true;
            return layerCv;
        }
    }
    // lapisan teks popup (tajam), seukuran lapisan popup; dihapus dan disalin bersama lapisan popup
    private static Bitmap tLayer, tLayerShown;
    private static android.graphics.Canvas tLayerCv;
    private static android.graphics.Canvas popupTextCanvas() {
        synchronized (Graphics.class) {
            layerCanvas();   // pastikan lapisan utama ada dan ditandai terpakai
            if (tLayer == null || tLayer.getWidth() != Bridge.bufW || tLayer.getHeight() != Bridge.bufH) {
                tLayer = Bitmap.createBitmap(Bridge.bufW, Bridge.bufH, Bitmap.Config.ARGB_8888);
                tLayerCv = new android.graphics.Canvas(tLayer);
            }
            return tLayerCv;
        }
    }
    /** Buffer dunia disusun ulang dari awal: popup lama tidak berlaku lagi. */
    private static synchronized void clearLayer() {
        if (layerUsed) { layer.eraseColor(0); if (tLayer != null) tLayer.eraseColor(0); layerUsed = false; }
    }

    // ---- lapisan HUD atas (Bridge.hudTopOn): sama dengan lapisan popup, tetapi terpisah supaya diperbesar terhadap pojok kiri-atas ----
    private static Bitmap hLayer, hLayerShown;
    private static android.graphics.Canvas hLayerCv;
    private static boolean hLayerUsed, hShownUsed, hClearPending, hDirty;
    private static int hShownX, hShownY;
    /** Geser salinan 2 (snapshot -> layar, +Q/+R) pada HUD yang digambar bersama snapshot; lapisan HUD tidak ikut digeser, jadi posisinya dikoreksi saat ditampilkan. */
    private static volatile int hShiftX, hShiftY;
    private static android.graphics.Canvas hudCanvas() {
        synchronized (Graphics.class) {
            if (hLayer == null || hLayer.getWidth() != Bridge.bufW || hLayer.getHeight() != Bridge.bufH) {
                hLayer = Bitmap.createBitmap(Bridge.bufW, Bridge.bufH, Bitmap.Config.ARGB_8888);
                hLayerCv = new android.graphics.Canvas(hLayer);
            }
            if (hClearPending) { hLayer.eraseColor(0); if (tH != null) tH.eraseColor(0); hClearPending = false; }
            hLayerUsed = true; hDirty = true;
            return hLayerCv;
        }
    }
    // lapisan teks HUD atas (tajam), seukuran lapisan HUD atas
    private static Bitmap tH, tHShown;
    private static android.graphics.Canvas tHCv;
    private static android.graphics.Canvas hudTextCanvas() {
        synchronized (Graphics.class) {
            if (tH == null || tH.getWidth() != Bridge.bufW || tH.getHeight() != Bridge.bufH) {
                tH = Bitmap.createBitmap(Bridge.bufW, Bridge.bufH, Bitmap.Config.ARGB_8888);
                tHCv = new android.graphics.Canvas(tH);
            }
            hudCanvas();   // memicu penghapusan tertunda kedua lapisan, lalu menandai terpakai
            return tHCv;
        }
    }
    /** HUD atas akan digambar ulang (Bridge.hudTopBegin): isi lama dihapus saat gambar pertama. Di Pause/Peta Besar game tidak menggambar ulang HUD, jadi lapisan bertahan. */
    static synchronized void hudFresh() { hClearPending = true; hShiftX = 0; hShiftY = 0; }
    public static Bitmap hudTopBitmap() { return hShownUsed ? hLayerShown : null; }
    /** Naik tiap kali salinan HUD atas / popup berganti isi (GameView memakainya untuk membuat ulang versi 2x). */
    private static volatile int hVer, pVer;
    public static int hudTopVersion() { return hVer; }
    public static int popupVersion() { return pVer; }
    /** Teks HUD atas (selalu tajam); null bila tidak ada. Posisi sama dengan hudTopBitmap. */
    public static Bitmap hudTopTextBitmap() { return hShownUsed && tHShown != null ? tHShown : null; }
    public static int hudTopX() { return hShownX; }
    public static int hudTopY() { return hShownY; }
    /** Dipanggil thread render sesudah paint: salin lapisan + posisinya supaya present() tidak membaca yang sedang ditulis. */
    public static synchronized void snapshotPopup() {
        zoomShown = new java.util.ArrayList<ZoomOp>(zoomCur);   // glyph CHEAT frame ini siap digambar GameView; kosong = panel tertutup
        hShownUsed = hLayerUsed;
        if (hLayerUsed && hDirty) {   // salin hanya bila HUD baru digambar; posisi blit disimpan bersama salinan (HUD sudah dikompensasi Q/R pada saat itu)
            if (hLayerShown == null || hLayerShown.getWidth() != hLayer.getWidth() || hLayerShown.getHeight() != hLayer.getHeight())
                hLayerShown = Bitmap.createBitmap(hLayer.getWidth(), hLayer.getHeight(), Bitmap.Config.ARGB_8888);
            hLayerShown.eraseColor(0);
            new android.graphics.Canvas(hLayerShown).drawBitmap(hLayer, 0, 0, null);
            if (tH != null) {
                if (tHShown == null || tHShown.getWidth() != tH.getWidth() || tHShown.getHeight() != tH.getHeight())
                    tHShown = Bitmap.createBitmap(tH.getWidth(), tH.getHeight(), Bitmap.Config.ARGB_8888);
                tHShown.eraseColor(0);
                new android.graphics.Canvas(tHShown).drawBitmap(tH, 0, 0, null);
            }
            hVer++;
            hShownX = blitX + hShiftX; hShownY = blitY + hShiftY;   // Pause/Peta Besar: HUD digambar dengan -Q/-R, salinan 2 menggeser dunia +Q/+R, lapisan HUD tidak
            hDirty = false;
        }
        shownUsed = layerUsed;
        if (!layerUsed) return;
        if (layerShown == null || layerShown.getWidth() != layer.getWidth() || layerShown.getHeight() != layer.getHeight())
            layerShown = Bitmap.createBitmap(layer.getWidth(), layer.getHeight(), Bitmap.Config.ARGB_8888);
        layerShown.eraseColor(0);
        new android.graphics.Canvas(layerShown).drawBitmap(layer, 0, 0, null);
        if (tLayer != null) {
            if (tLayerShown == null || tLayerShown.getWidth() != tLayer.getWidth() || tLayerShown.getHeight() != tLayer.getHeight())
                tLayerShown = Bitmap.createBitmap(tLayer.getWidth(), tLayer.getHeight(), Bitmap.Config.ARGB_8888);
            tLayerShown.eraseColor(0);
            new android.graphics.Canvas(tLayerShown).drawBitmap(tLayer, 0, 0, null);
        }
        pVer++;
        shownX = blitX; shownY = blitY;
    }
    // ---- Teks glyph diperbesar (panel CHEAT, Bridge.textZoom): glyph TIDAK digambar ke buffer
    // (bilinear 1,5x di buffer lalu diperbesar lagi ke layar = buram/pecah). Operasinya dicatat
    // di sini (sumber glyph + kotak tujuan koordinat buffer), lalu GameView menggambarnya
    // langsung di resolusi layar dari glyph asli yang diperbesar nearest 4x (cache), jadi
    // huruf utuh dan jelas. Ukuran/posisi persis sama dengan jalur lama.
    private static final class ZoomOp {
        Bitmap bmp; int sx, sy, sw, sh; float dx, dy, dw, dh; int cx, cy, cw, ch;
    }
    private static final java.util.ArrayList<ZoomOp> zoomCur = new java.util.ArrayList<ZoomOp>();
    private static java.util.ArrayList<ZoomOp> zoomShown = new java.util.ArrayList<ZoomOp>();
    private static final java.util.HashMap<Long, Bitmap> zoomCache = new java.util.HashMap<Long, Bitmap>();
    private static final int ZOOM_UP = 4;   // glyph asli -> nearest 4x dulu, baru ke ukuran layar

    /** Awal paint frame: kosongkan catatan glyph frame ini (GameView, sebelum paint). */
    public static void beginZoomTextFrame() { synchronized (Graphics.class) { zoomCur.clear(); } }
    /** Jumlah glyph diperbesar yang siap ditampilkan (uji/diagnostik). */
    public static int zoomTextCount() { synchronized (Graphics.class) { return zoomShown.size(); } }

    private void recordZoomText(Bitmap b, int xs, int ys, int w, int h, float fx, float fy, float fw, float fh) {
        ZoomOp o = new ZoomOp();
        o.bmp = b; o.sx = xs; o.sy = ys; o.sw = w; o.sh = h;
        o.dx = fx; o.dy = fy; o.dw = fw; o.dh = fh;
        o.cx = cx; o.cy = cy; o.cw = cw; o.ch = ch;
        synchronized (Graphics.class) { zoomCur.add(o); }
    }

    /** Gambar glyph diperbesar frame terakhir di resolusi layar. dst = kotak layar bitmap game,
     *  srcX0/srcW = potongan sumber yang dipetakan ke dst (letterbox). paint menentukan halus/tajam. */
    public static void drawZoomText(android.graphics.Canvas c, Rect dst, int srcX0, int srcW, Paint paint) {
        java.util.ArrayList<ZoomOp> ops;
        synchronized (Graphics.class) { if (zoomShown.isEmpty()) return; ops = zoomShown; }
        float s = dst.width() / (float) Math.max(1, srcW);
        Rect src = new Rect();
        RectF d = new RectF();
        Paint up = new Paint();
        up.setFilterBitmap(false);
        up.setAntiAlias(false);
        for (ZoomOp o : ops) {
            long key = ((long) System.identityHashCode(o.bmp) << 32)
                    | ((long) (o.sx & 255) << 24) | ((long) (o.sy & 255) << 16)
                    | ((long) (o.sw & 255) << 8) | (o.sh & 255);
            Bitmap g;
            synchronized (Graphics.class) { g = zoomCache.get(key); }
            if (g == null) {
                g = Bitmap.createBitmap(Math.max(1, o.sw * ZOOM_UP), Math.max(1, o.sh * ZOOM_UP), Bitmap.Config.ARGB_8888);
                src.set(o.sx, o.sy, o.sx + o.sw, o.sy + o.sh);
                new android.graphics.Canvas(g).drawBitmap(o.bmp, src,
                        new Rect(0, 0, o.sw * ZOOM_UP, o.sh * ZOOM_UP), up);
                synchronized (Graphics.class) {
                    if (zoomCache.size() > 512) zoomCache.clear();   // lembar font terbatas; jaga-jaga saja
                    zoomCache.put(key, g);
                }
            }
            c.save();
            c.clipRect(dst.left + (o.cx - srcX0) * s, dst.top + o.cy * s,
                    dst.left + (o.cx + o.cw - srcX0) * s, dst.top + (o.cy + o.ch) * s);
            d.set(dst.left + (o.dx - srcX0) * s, dst.top + o.dy * s,
                    dst.left + (o.dx + o.dw - srcX0) * s, dst.top + (o.dy + o.dh) * s);
            c.drawBitmap(g, null, d, paint);
            c.restore();
        }
    }

    public static Bitmap popupBitmap() { return shownUsed ? layerShown : null; }
    /** Teks popup (selalu tajam); null bila tidak ada. Posisi sama dengan popupBitmap. */
    public static Bitmap popupTextBitmap() { return shownUsed && tLayerShown != null ? tLayerShown : null; }
    public static int popupX() { return shownX; }
    public static int popupY() { return shownY; }

    private static int ax(int x, int w, int a) {
        if ((a & HCENTER) != 0) return x - w / 2;
        if ((a & RIGHT) != 0) return x - w;
        return x;
    }

    private static int ay(int y, int h, int a) {
        if ((a & VCENTER) != 0) return y - h / 2;
        if ((a & BOTTOM) != 0) return y - h;
        return y;
    }

    // ---- state ----
    public void setColor(int rgb) {
        color = rgb & 0xFFFFFF;
        int argb = 0xFF000000 | color;
        fillPaint.setColor(argb);
        linePaint.setColor(argb);
    }
    public void setColor(int r, int g, int b) { setColor(((r & 255) << 16) | ((g & 255) << 8) | (b & 255)); }
    public void setGrayScale(int v) { setColor(v, v, v); }
    public int getColor() { return color; }
    public int getRedComponent() { return (color >> 16) & 255; }
    public int getGreenComponent() { return (color >> 8) & 255; }
    public int getBlueComponent() { return color & 255; }
    public int getGrayScale() { return (getRedComponent() + getGreenComponent() + getBlueComponent()) / 3; }
    public int getDisplayColor(int c) { return c & 0xFFFFFF; }
    public void setStrokeStyle(int s) { stroke = s; }
    public int getStrokeStyle() { return stroke; }
    public Font getFont() { return font; }
    public void setFont(Font f) { font = f == null ? Font.getDefaultFont() : f; }

    public void translate(int x, int y) { tx += x; ty += y; }
    public int getTranslateX() { return tx; }
    public int getTranslateY() { return ty; }

    public void setClip(int x, int y, int w, int h) {
        int l = Math.max(0, x + tx), t = Math.max(0, y + ty);
        int r = Math.min(sw, x + tx + Math.max(w, 0)), b = Math.min(sh, y + ty + Math.max(h, 0));
        cx = l; cy = t; cw = Math.max(0, r - l); ch = Math.max(0, b - t);
    }
    public void clipRect(int x, int y, int w, int h) {
        int l = Math.max(cx, x + tx), t = Math.max(cy, y + ty);
        int r = Math.min(cx + cw, x + tx + Math.max(w, 0)), b = Math.min(cy + ch, y + ty + Math.max(h, 0));
        cx = l; cy = t; cw = Math.max(0, r - l); ch = Math.max(0, b - t);
    }
    public int getClipX() { return cx - tx; }
    public int getClipY() { return cy - ty; }
    public int getClipWidth() { return cw; }
    public int getClipHeight() { return ch; }

    // ---- primitives ----
    public void fillRect(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        int ocx = cx, ocy = cy;
        boolean comp = owner != null && Display.compensateBigMapFill(owner);
        if (comp) {
            x -= Display.snapQ; y -= Display.snapR;
            // kotak clip dari game ada di koordinat nominal (tanpa kompensasi); ikut digeser supaya baris yang bergeser tidak terpotong
            // (kalau tidak, |Q|/|R| piksel di tepi panel peta besar tidak terisi: strip hitam)
            cx -= Display.snapQ; cy -= Display.snapR;
        }
        if (isBuffer(owner) && !Bridge.popupOn && !Bridge.hudTopOn && w >= Bridge.viewW && h >= Bridge.viewH) clearLayer();
        try {
            if (!begin()) return;
            cv.drawRect(x + tx, y + ty, x + tx + w, y + ty + h, fillPaint);
            end();
        } finally { if (comp) { cx = ocx; cy = ocy; } }
    }

    public void drawRect(int x, int y, int w, int h) {
        if (w < 0 || h < 0 || !begin()) return;
        int l = x + tx, t = y + ty, r = l + w + 1, b = t + h + 1;
        cv.drawRect(l, t, r, t + 1, fillPaint);
        cv.drawRect(l, b - 1, r, b, fillPaint);
        cv.drawRect(l, t, l + 1, b, fillPaint);
        cv.drawRect(r - 1, t, r, b, fillPaint);
        end();
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        if (!begin()) return;
        x1 += tx; x2 += tx; y1 += ty; y2 += ty;
        if (y1 == y2) {
            cv.drawRect(Math.min(x1, x2), y1, Math.max(x1, x2) + 1, y1 + 1, fillPaint);
        } else if (x1 == x2) {
            cv.drawRect(x1, Math.min(y1, y2), x1 + 1, Math.max(y1, y2) + 1, fillPaint);
        } else {
            cv.drawLine(x1 + 0.5f, y1 + 0.5f, x2 + 0.5f, y2 + 0.5f, linePaint);
        }
        end();
    }

    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
        if (!begin()) return;
        path.reset();
        path.moveTo(x1 + tx + 0.5f, y1 + ty + 0.5f);
        path.lineTo(x2 + tx + 0.5f, y2 + ty + 0.5f);
        path.lineTo(x3 + tx + 0.5f, y3 + ty + 0.5f);
        path.close();
        cv.drawPath(path, fillPaint);
        end();
    }

    public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) {
        if (w < 0 || h < 0 || !begin()) return;
        rectF.set(x + tx + 0.5f, y + ty + 0.5f, x + tx + w + 0.5f, y + ty + h + 0.5f);
        cv.drawRoundRect(rectF, aw / 2f, ah / 2f, linePaint);
        end();
    }

    public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) {
        if (w <= 0 || h <= 0 || !begin()) return;
        rectF.set(x + tx, y + ty, x + tx + w, y + ty + h);
        cv.drawRoundRect(rectF, aw / 2f, ah / 2f, fillPaint);
        end();
    }

    public void drawArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (w < 0 || h < 0 || !begin()) return;
        rectF.set(x + tx + 0.5f, y + ty + 0.5f, x + tx + w + 0.5f, y + ty + h + 0.5f);
        cv.drawArc(rectF, -startAngle, -arcAngle, false, linePaint);
        end();
    }

    public void fillArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (w <= 0 || h <= 0 || !begin()) return;
        rectF.set(x + tx, y + ty, x + tx + w, y + ty + h);
        cv.drawArc(rectF, -startAngle, -arcAngle, true, fillPaint);
        end();
    }

    // ---- text ----
    public void drawString(String str, int x, int y, int anchor) {
        if (str == null) throw new NullPointerException();
        if (!begin()) return;
        Paint p = font.paint;
        p.setColor(0xFF000000 | color);
        float bx = x;
        if ((anchor & (HCENTER | RIGHT)) != 0) {
            float wd = p.measureText(str);
            bx = (anchor & HCENTER) != 0 ? x - wd / 2f : x - wd;
        }
        float by;
        if ((anchor & BASELINE) != 0) by = y;
        else if ((anchor & BOTTOM) != 0) by = y - font.fm.descent;
        else by = y - font.fm.ascent;
        cv.drawText(str, bx + tx, by + ty, p);
        end();
    }

    public void drawSubstring(String str, int off, int len, int x, int y, int anchor) {
        drawString(str.substring(off, off + len), x, y, anchor);
    }
    public void drawChar(char c, int x, int y, int anchor) { drawString(String.valueOf(c), x, y, anchor); }
    public void drawChars(char[] data, int off, int len, int x, int y, int anchor) {
        drawString(new String(data, off, len), x, y, anchor);
    }

    // ---- images ----
    public void drawImage(Image img, int x, int y, int anchor) {
        if (img == null) throw new NullPointerException();
        x = ax(x, img.getWidth(), anchor);
        y = ay(y, img.getHeight(), anchor);
        if (owner != null && com.aowmod.gl.android.PanCam.fullScreen()) {
            if (img == Display.snapSrc && owner == Display.snapDst) {            // salinan 1: layar -> snapshot (tanpa geser)
                Display.snapHit(x, y);
            } else if (img == Display.snapDst && owner == Display.snapSrc && x == 0 && y == 0
                    && Display.snapHits > Display.snapArm && Display.fromScreenRoutine()) {   // salinan 2: snapshot -> layar, digeser Q/R
                Display.showHit();
                x += Display.snapQ; y += Display.snapR;
                hShiftX = Display.snapQ; hShiftY = Display.snapR;
            }
        }
        if (isBuffer(img)) {
            if (isBuffer(owner)) clearLayer();                       // S[0] -> S[1]: frame baru
            else if (owner == null) { blitX = x + tx; blitY = y + ty; }   // buffer -> layar
        }
        if (!begin()) return;
        cv.drawBitmap(img.bmp, x + tx, y + ty, bmpPaint);
        end();
    }

    public void drawRegion(Image src, int xs, int ys, int w, int h, int transform, int xd, int yd, int anchor) {
        if (src == null) throw new NullPointerException();
        if (transform < 0 || transform > 7) throw new IllegalArgumentException();
        if (src.menuBg && transform == 0) ys = yd - 10;   // bg menu pengganti: potongan 320 px lama dipetakan ke baris layar yang sama (margin buffer atas 10 px)
        Bitmap b = src.bmp;
        int bw = b.getWidth(), bh = b.getHeight();
        if (xs < 0) { w += xs; xs = 0; }
        if (ys < 0) { h += ys; ys = 0; }
        if (xs + w > bw) w = bw - xs;
        if (ys + h > bh) h = bh - ys;
        if (w <= 0 || h <= 0) return;
        boolean swap = transform >= 4;
        int tw = swap ? h : w, th = swap ? w : h;
        xd = ax(xd, tw, anchor);
        yd = ay(yd, th, anchor);
        textOp = isFont(src);
        if (!begin()) { textOp = false; return; }
        srcR.set(xs, ys, xs + w, ys + h);
        if (transform == 0 && textOp && Bridge.textZoomK != 1f) {
            // teks glyph diperbesar (panel CHEAT): posisi + ukuran diskalakan terhadap tengah baris
            // (Bridge.textZoom), tetapi TIDAK digambar ke buffer (bilinear di buffer = buram saat
            // diperbesar ke layar). Dicatat untuk digambar GameView di resolusi layar (drawZoomText).
            float k = Bridge.textZoomK;
            float fx = Bridge.textZoomCX + (xd + tx - Bridge.textZoomCX) * k;
            float fy = Bridge.textZoomCY + (yd + ty - Bridge.textZoomCY) * k;
            recordZoomText(b, xs, ys, w, h, fx, fy, w * k, h * k);
        } else if (transform == 0) {
            dstR.set(xd + tx, yd + ty, xd + tx + w, yd + ty + h);
            cv.drawBitmap(b, srcR, dstR, bmpPaint);
        } else {
            cv.translate(xd + tx, yd + ty);
            switch (transform) {
                case 1: m(1, 0, 0, 0, -1, h); break;   // mirror + rot180
                case 2: m(-1, 0, w, 0, 1, 0); break;   // mirror
                case 3: m(-1, 0, w, 0, -1, h); break;  // rot180
                case 4: m(0, 1, 0, 1, 0, 0); break;    // mirror + rot270
                case 5: m(0, -1, h, 1, 0, 0); break;   // rot90
                case 6: m(0, 1, 0, -1, 0, w); break;   // rot270
                default: m(0, -1, h, -1, 0, w); break; // mirror + rot90
            }
            cv.concat(matrix);
            dstR.set(0, 0, w, h);
            cv.drawBitmap(b, srcR, dstR, bmpPaint);
        }
        end();
    }

    private void m(float a, float b, float c, float d, float e, float f) {
        mv[0] = a; mv[1] = b; mv[2] = c; mv[3] = d; mv[4] = e; mv[5] = f; mv[6] = 0; mv[7] = 0; mv[8] = 1;
        matrix.setValues(mv);
    }

    public void drawRGB(int[] rgb, int offset, int scanlength, int x, int y, int w, int h, boolean processAlpha) {
        if (rgb == null) throw new NullPointerException();
        if (w <= 0 || h <= 0 || !begin()) return;
        cv.drawBitmap(rgb, offset, scanlength, x + tx, y + ty, w, h, processAlpha, null);
        end();
    }
}
