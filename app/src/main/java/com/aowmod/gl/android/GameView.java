package com.aowmod.gl.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.concurrent.ConcurrentLinkedQueue;

import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;

/**
 * Renders the 240x320 MIDP screen scaled to the phone screen (nearest neighbour, aspect kept),
 * draws the on-screen keypad and turns touches into MIDP key/pointer events.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    /** Lebar layar MIDP asli (8 kolom x 30 px); layar non-peta (menu/pause/info) tetap selebar ini. */
    private static final int BASE_W = 240;
    /** Lebar layar game (kolom peta terlihat x 30 px), diatur Bridge.setCols() di MainActivity sebelum view dibuat. */
    private final int gw = Bridge.viewW;
    /** Tinggi layar game (baris peta terlihat x 20 px), diatur Bridge.setRows() di MainActivity sebelum view dibuat. */
    private final int gh = Bridge.viewH;
    private static final int BASE_H = 320;   // tinggi MIDP asli (16 baris)
    /** true: layar non-peta (lebar 240) sedang ditampilkan di tengah viewport LEBAR (landscape, letterbox horizontal). Ditetapkan di render thread. */
    private volatile boolean letter;
    private final Rect srcL = new Rect(0, 0, BASE_W, gh);
    private final Rect dstL = new Rect();
    /** true: menu latar globe di viewport lebar: bg_menu selebar viewport, isi menu 240 px tetap di tengah, soft key di tepi. */
    private volatile boolean wideMenu;
    private final Rect wideSrc = new Rect(0, 0, gw, gh);
    // panel menu utama diperbesar 135% terhadap titik tengah layar. Daerah sumber = piksel game di bawah judul.
    private static final float MENU_ZOOM = 1.35f;
    private static final int ZX0 = 26, ZX1 = 214, ZY0 = 62, ZY1 = 258;
    /** true bila frame terakhir menggambar panel menu yang diperbesar (sentuhan harus dipetakan balik). */
    private volatile boolean zoomed;
    /** true bila frame terakhir berisi dialog mod (ADVANCED SFX / MAP SETTINGS, Bridge.dlgW): digambar 100% di tengah strip 240, tanpa zoom 135%. */
    private volatile boolean dlgFrame;
    /** true bila dialog mod di frame terakhir adalah MAP SETTINGS: kotaknya diperbesar 135% seperti panel lain. */
    private volatile boolean mapDlg;
    private static final int MAP_DLG_DY = 4;   // turun sedikit (piksel game) supaya kotak yang diperbesar tidak menimpa judul
    /** Daerah sumber (piksel game) dan geser turun panel yang sedang diperbesar; dipakai toGame. */
    private volatile int zx0 = ZX0, zy0 = ZY0, zx1 = ZX1, zy1 = ZY1, zdy;
    /** true: lapisan popup frame terakhir boleh ditampilkan (peta atau layar berlatar dunia). */
    private volatile boolean popupZoom;
    /** Popup dalam misi digambar 135% terhadap titik tengah viewport (midX, midY), di atas dunia. */
    private void drawPopup(Canvas c) {
        Bitmap p = popupZoom && !letter ? Graphics.popupBitmap() : null;
        if (p == null) return;
        Rect d = activeDst();
        float s = d.width() / (float) activeW(), k = Bridge.POPUP_ZOOM;
        float left = d.left + (Bridge.midX + (Graphics.popupX() - Bridge.midX) * k) * s;
        float top = d.top + (Bridge.midY + (Graphics.popupY() - Bridge.midY) * k) * s;
        c.save();
        c.clipRect(d);
        Bitmap pq = p;
        if (SMOOTH_POPUP && HudOverlay.smooth()) {
            int v = Graphics.popupVersion();
            if (popUp == null || v != popUpVer) { popUp = upscale(p, p.getHeight(), popUp); popUpVer = v; }
            pq = popUp;
        }
        c.drawBitmap(pq, null, new RectF(left, top, left + p.getWidth() * k * s, top + p.getHeight() * k * s), SMOOTH_POPUP ? uiPaint : blit);
        Bitmap t = Graphics.popupTextBitmap();
        if (t != null) {   // teks popup: lapisan terpisah; VIEW SMOOTH = tepi halus dengan warna pekat (2x nearest dulu), SHARP = tajam
            Bitmap tq = t;
            boolean sm = SMOOTH_POPUP && HudOverlay.smooth();
            if (sm) {
                if (popTextUp == null || popTextVer != Graphics.popupVersion() || popTextUp.getWidth() != t.getWidth() * UI_UP) { popTextUp = upscale(t, t.getHeight(), popTextUp); popTextVer = Graphics.popupVersion(); }
                tq = popTextUp;
            }
            c.drawBitmap(tq, null, new RectF(left, top, left + t.getWidth() * k * s, top + t.getHeight() * k * s), sm ? uiPaint : blit);
        }
        c.restore();
    }
    /** true: lapisan HUD atas frame terakhir boleh ditampilkan (peta atau layar berlatar dunia). */
    private volatile boolean hudZoom, hudDim;
    /** Pause / Peta Besar: dunia digelapkan game, HUD atas (lapisan terpisah) ikut digelapkan. */
    private final Paint hudDimPaint = new Paint();
    static final float HUD_DIM = 0.55f;
    private final Paint hudDimSharp = new Paint();   // sama dengan hudDimPaint, selalu tanpa filter (teks)
    { hudDimSharp.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[] { HUD_DIM, 0, 0, 0, 0,  0, HUD_DIM, 0, 0, 0,  0, 0, HUD_DIM, 0, 0,  0, 0, 0, 1, 0 })); }
    { hudDimPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[] { HUD_DIM, 0, 0, 0, 0,  0, HUD_DIM, 0, 0, 0,  0, 0, HUD_DIM, 0, 0,  0, 0, 0, 1, 0 })); }
    /** HUD atas (minimap, unit, listrik, uang) digambar 135% terhadap pojok kiri-atas viewport; lapisan berisi HUD dengan kompensasi Q/R, jadi tetap diam saat kamera bergeser. */
    private void drawHudTop(Canvas c) {
        Bitmap p = hudZoom && !letter ? Graphics.hudTopBitmap() : null;
        if (p == null) return;
        Rect d = activeDst();
        float s = d.width() / (float) activeW(), k = Bridge.HUD_TOP_ZOOM;
        float left = d.left + Graphics.hudTopX() * k * s;
        float top = d.top + Graphics.hudTopY() * k * s;
        c.save();
        c.clipRect(d);
        Bitmap hq = p;
        int rows = p.getHeight();
        if (SMOOTH_HUD_TOP && HudOverlay.smooth()) {
            rows = Math.min(HUD_STRIP, p.getHeight());
            int v = Graphics.hudTopVersion();
            if (hudUp == null || v != hudUpVer) { hudUp = upscale(p, rows, hudUp); hudUpVer = v; }
            hq = hudUp;
        }
        c.drawBitmap(hq, null, new RectF(left, top, left + p.getWidth() * k * s, top + rows * k * s), hudDim ? hudDimPaint : SMOOTH_HUD_TOP ? uiPaint : blit);
        Bitmap t = Graphics.hudTopTextBitmap();
        if (t != null) {   // teks HUD atas: VIEW SMOOTH = tepi halus, warna pekat; SHARP = tajam
            boolean sm = SMOOTH_HUD_TOP && HudOverlay.smooth();
            Bitmap tq = t;
            int trows = t.getHeight();
            if (sm) {
                trows = Math.min(HUD_STRIP, t.getHeight());
                if (hudTextUp == null || hudTextVer != Graphics.hudTopVersion() || hudTextUp.getWidth() != t.getWidth() * UI_UP) { hudTextUp = upscale(t, trows, hudTextUp); hudTextVer = Graphics.hudTopVersion(); }
                tq = hudTextUp;
            }
            c.drawBitmap(tq, null, new RectF(left, top, left + t.getWidth() * k * s, top + trows * k * s), sm ? (hudDim ? hudDimPaint : uiPaint) : (hudDim ? hudDimSharp : blit));
        }
        c.restore();
    }
    private Rect touchDst() { return wideMenu ? dst : dstL; }
    private Rect activeDst() { return letter ? dstL : dst; }
    private int activeW() { return letter ? BASE_W : gw; }
    private int activeH() { return gh; }
    private static final int KEY_DOWN = 0, KEY_UP = 1, PTR_DOWN = 2, PTR_DRAG = 3, PTR_UP = 4, PTR_2ND = 5, PTR_2ND_DRAG = 6, PTR_2ND_UP = 7;
    private int secondId = -1;                       // penunjuk jari ke-2 di dunia (-1 = tidak ada)

    private final Bitmap screen = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
    private final Graphics g = Bridge.createGraphics(new Canvas(screen), gw, gh);
    private final Paint blit = new Paint();
    private final Paint blitSmooth = new Paint();
    /** HUD atas dan popup: true = gambar/ikon ikut VIEW SMOOTH. Teks game (lembar font) ada di lapisan terpisah (Graphics.*TextBitmap) yang SELALU tajam. */
    private final Paint uiPaint = new Paint();
    static final boolean SMOOTH_HUD_TOP = true, SMOOTH_POPUP = true;
    /** Lapisan HUD atas / popup saat VIEW SMOOTH: diperbesar nearest UI_UP kali dulu (cache), baru bilinear ke layar = tepi halus, warna pekat. */
    private static final int UI_UP = 2, HUD_STRIP = 96;
    private Bitmap hudUp, popUp, hudTextUp, popTextUp;
    private int hudTextVer = -1, popTextVer = -1;
    private int hudUpVer = -1, popUpVer = -1;
    private Bitmap upscale(Bitmap src, int rows, Bitmap old) {
        int w = src.getWidth() * UI_UP, h = rows * UI_UP;
        Bitmap b = old != null && old.getWidth() == w && old.getHeight() == h ? old : Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0);
        new Canvas(b).drawBitmap(src, new Rect(0, 0, src.getWidth(), rows), new Rect(0, 0, w, h), blit);
        return b;
    }
    // Menu OPTIONS > VIEW SMOOTH/SHARP + BRIGHT n (Bridge.viewSharp/gainSmooth/gainSharp): paint peta dibangun ulang bila berubah
    private final Paint viewPaint = new Paint();
    private int viewKey = -1;
    private android.content.SharedPreferences viewPrefs;
    private Paint mapPaint() {
        boolean sharp = Bridge.viewSharp;
        int gain = sharp ? Bridge.gainSharp : Bridge.gainSmooth;
        int key = (sharp ? 1000 : 0) + gain;
        if (key != viewKey) {
            viewKey = key;
            viewPaint.setFilterBitmap(!sharp);
            viewPaint.setAntiAlias(false);
            float k = gain / 100f;
            viewPaint.setColorFilter(gain == 100 ? null : new android.graphics.ColorMatrixColorFilter(new float[] { k, 0, 0, 0, 0,  0, k, 0, 0, 0,  0, 0, k, 0, 0,  0, 0, 0, 1, 0 }));
        }
        return viewPaint;
    }
    private void viewLoad(Context ctx) {
        try {
            viewPrefs = ctx.getSharedPreferences("aow2view", Context.MODE_PRIVATE);
            Bridge.viewSharp = viewPrefs.getBoolean("sharp", false);
            Bridge.gainSmooth = viewPrefs.getInt("gainSmooth", 115);
            Bridge.gainSharp = viewPrefs.getInt("gainSharp", 100);
        } catch (Throwable ignored) { }
    }
    private void viewSave() {
        try {
            if (viewPrefs != null) viewPrefs.edit().putBoolean("sharp", Bridge.viewSharp).putInt("gainSmooth", Bridge.gainSmooth).putInt("gainSharp", Bridge.gainSharp).apply();
        } catch (Throwable ignored) { }
    }
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect(0, 0, gw, gh);
    private final Rect dst = new Rect();
    private final VirtualPad pad = new VirtualPad();
    private final ConcurrentLinkedQueue<int[]> events = new ConcurrentLinkedQueue<int[]>();
    private final Touch touch = new Touch(events);

    // per touch pointer: key code held by the pad, or game-pointer mode
    private final int[] heldKey = new int[16];
    private final boolean[] gamePtr = new boolean[16];

    // diagnostics
    private final Paint dbgText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dbgBg = new Paint();
    private java.util.List<String> dbgThreads = new java.util.ArrayList<String>();
    private long dbgNext, dbgSecStart = System.currentTimeMillis();
    private int dbgFrames, dbgFps;
    private long lastDbgTick;
    private int dbgBtnId = -1;
    private final Paint dbgBtnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dbgBtnR = new RectF();
    /** Kotak tombol DG (DEBUG, hanya build debug): tepat di BAWAH kotak ikon unit
     *  kuning/emas kanan atas (permintaan user), tepi kanan sejajar tepi kanan kotak
     *  itu. Rumus kotak unit satu-satunya di HudOverlay.unitBoxRect, jadi gambar DG
     *  dan area tap-nya selalu pindah bersama kotak unit di lebar window berapa pun
     *  (Show fullscreen maupun Hide Camera Cutout). Ukuran seperti sebelumnya. */
    private RectF dbgBtnRect() {
        float W = getWidth();
        float m = Math.max(3f, W / 400f);                      // jarak ke kotak unit di atasnya
        float w = Math.max(24f, Math.min(56f, W / 32f));       // 1600 -> 50, 1486 -> 46
        float h = w * 0.62f;
        RectF ub = HudOverlay.unitBoxRect(dst);
        float r = Math.min(ub.right, W - m);
        float t = ub.bottom + m;
        dbgBtnR.set(r - w, t, r, t + h);
        return dbgBtnR;
    }
    private void drawDebugButton(Canvas c) {
        RectF r = dbgBtnRect();
        dbgBtnPaint.setStyle(Paint.Style.FILL);
        dbgBtnPaint.setColor(Host.debug ? 0xCC1B5E20 : 0x99000000);
        c.drawRoundRect(r, r.height() * 0.25f, r.height() * 0.25f, dbgBtnPaint);
        dbgBtnPaint.setStyle(Paint.Style.STROKE);
        dbgBtnPaint.setStrokeWidth(1.5f);
        dbgBtnPaint.setColor(Host.debug ? 0xFF66FF66 : 0xFFAAAAAA);
        c.drawRoundRect(r, r.height() * 0.25f, r.height() * 0.25f, dbgBtnPaint);
        dbgBtnPaint.setStyle(Paint.Style.FILL);
        dbgBtnPaint.setTextAlign(Paint.Align.CENTER);
        dbgBtnPaint.setTextSize(r.height() * 0.56f);
        dbgBtnPaint.setColor(Host.debug ? 0xFF66FF66 : 0xFFDDDDDD);
        c.drawText("DG", r.centerX(), r.centerY() + r.height() * 0.2f, dbgBtnPaint);
        dbgBtnPaint.setTextAlign(Paint.Align.LEFT);
    }

    private long pressT;
    private float pressX, pressY;

    private volatile boolean surfaceReady;
    private String[] stallShown;      // laporan macet yang sudah ditampilkan (lihat StallWatch)
    private volatile boolean running;
    private Thread thread;

    public GameView(Context ctx) {
        super(ctx);
        screen.eraseColor(0xFF000000);
        blit.setFilterBitmap(false);
        blit.setAntiAlias(false);
        blitSmooth.setFilterBitmap(true);
        blitSmooth.setAntiAlias(false);
        uiPaint.setAntiAlias(false);
        viewLoad(ctx);
        java.util.Arrays.fill(heldKey, VirtualPad.NONE);
        getHolder().addCallback(this);
        setFocusable(true);
        Bridge.setFrameHook(touch.frameHook());     // pan kamera: dijalankan thread game setelah paint, sebelum gambar frame berikutnya
        Bridge.setIdle(touch.idle());               // frame tambahan di sela tidur game saat kamera digeser
    }

    // ---------------------------------------------------------------- surface / layout
    public void surfaceCreated(SurfaceHolder h) {
        surfaceReady = true;
        running = true;
        thread = new Thread(this, "AoW-Render");
        thread.start();
        StallWatch.start();
    }

    public void surfaceChanged(SurfaceHolder h, int format, int w, int hgt) {
        // Ganti Show<->Hide Camera Cutout saat app berjalan mengubah ukuran window:
        // layout() fit mengecilkan/membesarkan dst utuh (HUD ikut skala dst, tap
        // lewat toGame(dst) tetap akurat, tidak ada yang kepotong). Cols terkunci
        // sejak boot (buffer game dialokasi sebesar cols); cols optimal untuk mode
        // baru berlaku sesudah app dibuka ulang. Jangan restart di tengah misi.
        Host.log("surface " + w + "x" + hgt + " cols=" + Bridge.mapCols);
        layout(w, hgt);
        Bridge.requestRepaint();
    }

    public void surfaceDestroyed(SurfaceHolder h) {
        surfaceReady = false;
        running = false;
        if (thread != null) {
            try { thread.join(1000); } catch (InterruptedException ignored) { }
            thread = null;
        }
        events.clear();
        pad.releaseAll();
    }

    /**
     * Jumlah baris peta terlihat untuk layar (portrait). Rasio layar 20:9 -> 26 baris, 4:3 -> 16 (sama seperti sebelumnya).
     * Dipanggil di MainActivity sebelum Bridge.setRows dan sebelum game dimulai.
     */
    public static int rowsFor(int w, int h) {
        if (w <= 0) return 16;
        int rows = (int) Math.floor(h / (float) w * 12f);
        return Math.max(16, Math.min(28, rows));
    }

    /**
     * Jumlah kolom peta terlihat untuk landscape (w >= h): piksel game persegi, tinggi layar = rows x 20 px, sehingga
     * kolom = lebar window / (tinggi window / (rows*20)) / 30, DIBULATKAN (bukan floor)
     * supaya dst mengisi lebar window tanpa strip hitam samping: sisa pembulatan
     * pindah ke atas/bawah yang jauh lebih tipis. 1600x720 (Galaxy A07 Show
     * Cutout) -> 24 kolom, dst 1600x711, strip samping 0, atas/bawah ~4,4 px;
     * ~1486x720 (Hide) -> 22 kolom, dst 1485x720 di dalam window; 1520-1536x720
     * -> 23 kolom selebar window. Dunia benar-benar melebar (cols bertambah),
     * skala seragam, bukan gambar diregangkan. Batas 8..24.
     */
    public static int colsFor(int w, int h, int rows) {
        if (h <= 0) return 8;
        int cols = Math.round(w / (float) h * (rows * 20f) / 30f);
        return Math.max(8, Math.min(24, cols));
    }

    /** Safe inset atas (px) dari DisplayCutout (API 28+); 0 bila tidak ada/tidak terbaca. */
    private int cutoutTop() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.view.WindowInsets wi = getRootWindowInsets();
                android.view.DisplayCutout dc = wi == null ? null : wi.getDisplayCutout();
                if (dc != null) return Math.max(0, dc.getSafeInsetTop());
            }
        } catch (Throwable ignored) { }
        return 0;
    }

    /** Safe inset kiri/kanan (px) dari DisplayCutout (API 28+); 0 bila tidak ada. Landscape: notch di sisi kiri/kanan tidak boleh menutup soft key HUD di tepi. */
    private int cutoutSide(boolean leftSide) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.view.WindowInsets wi = getRootWindowInsets();
                android.view.DisplayCutout dc = wi == null ? null : wi.getDisplayCutout();
                if (dc != null) return Math.max(0, leftSide ? dc.getSafeInsetLeft() : dc.getSafeInsetRight());
            }
        } catch (Throwable ignored) { }
        return 0;
    }

    private int lastW, lastH;
    @Override
    public android.view.WindowInsets onApplyWindowInsets(android.view.WindowInsets in) {
        android.view.WindowInsets r = super.onApplyWindowInsets(in);
        if (lastW > 0) { layout(lastW, lastH); Bridge.requestRepaint(); }   // inset notch baru tersedia/berubah
        return r;
    }

    private void layout(int w, int h) {
        lastW = w; lastH = h;
        float s = Math.min(w / (float) gw, h / (float) gh);
        float gwp = gw * s, gph = gh * s;
        float left = (w - gwp) / 2f;
        // Landscape: viewport dipusatkan horizontal (tanpa geser inset samping). Sebelumnya inset kiri mendorong game ke kanan.
        boolean panel = (h - gph) >= 0.30f * w;
        // Landscape lebar (fullscreen menembus cutout): dst terpusat vertikal, sisa
        // pembulatan cols terbagi rata atas/bawah (~4,4 px di 1600x720 cols 24).
        // Rumus lama memaku dst ke atas (min(..., cutoutTop())) sehingga seluruh
        // sisa menumpuk di bawah; pada Hide-di-tengah-jalan strip bawah bisa 60 px.
        // Portrait/panel tetap rumus lama BAGIAN 32 (batas atas = tepi bawah notch).
        float top = panel ? 0f : (gw > BASE_W ? (h - gph) / 2f : Math.min((h - gph) / 2f, cutoutTop()));
        dst.set(Math.round(left), Math.round(top), Math.round(left + gwp), Math.round(top + gph));
        // letterbox horizontal untuk layar non-peta (landscape): lebar 240 di tengah viewport lebar
        float lLeft = left + (gw - BASE_W) / 2f * s;
        dstL.set(Math.round(lLeft), Math.round(top), Math.round(lLeft + BASE_W * s), Math.round(top + gph));
        if (panel) {
            pad.setShown(true);
            pad.layout(0, dst.bottom, w, h, false);
        } else {
            // Tanpa panel: bila viewport sudah lebih tinggi dari 240x320 (game mengisi layar), pad disembunyikan
            // (sentuhan HUD bawah ditangani Touch). Pada 16 baris (4:3) pad tetap tampil sebagai overlay seperti sebelumnya.
            boolean fill = gh > BASE_H || gw > BASE_W;   // landscape lebar: pad virtual tidak dipakai
            pad.setShown(!fill);
            float ph = Math.min(h * 0.55f, w * 0.95f);
            pad.layout(0, h - ph, w, h, true);
        }
    }

    // ---------------------------------------------------------------- touch input
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (!Host.release) {   // tombol DG (di bawah kotak ikon unit kuning kanan atas): menekannya menyalakan/mematikan log; sentuhan tidak diteruskan ke game
            if ((act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) && dbgBtnId < 0) {
                int i = e.getActionIndex();
                if (dbgBtnRect().contains(e.getX(i), e.getY(i))) { dbgBtnId = e.getPointerId(i); return true; }
            } else if (dbgBtnId >= 0) {
                int idx = e.findPointerIndex(dbgBtnId);
                if (act == MotionEvent.ACTION_CANCEL) { dbgBtnId = -1; return true; }
                if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) && idx >= 0 && idx == e.getActionIndex()) {
                    boolean in = dbgBtnRect().contains(e.getX(idx), e.getY(idx));
                    dbgBtnId = -1;
                    if (in) Host.debug = !Host.debug;
                    return true;
                }
                if (act == MotionEvent.ACTION_MOVE || act == MotionEvent.ACTION_UP) { if (act == MotionEvent.ACTION_UP) dbgBtnId = -1; return true; }
            }
        }
        if (act == MotionEvent.ACTION_DOWN) { pressT = System.currentTimeMillis(); pressX = e.getX(); pressY = e.getY(); }
        if (!Host.release && act == MotionEvent.ACTION_UP && pressT != 0
                && System.currentTimeMillis() - pressT > 5000
                && Math.abs(e.getX() - pressX) < 30 && Math.abs(e.getY() - pressY) < 30 && dst.contains((int) pressX, (int) pressY)) {
            Host.debug = !Host.debug;
        }
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                touchDown(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) touchMove(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                touchUp(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                for (int id = 0; id < heldKey.length; id++) touchUp(id, -1, -1);
                break;
            default:
                break;
        }
        return true;
    }

    private void touchDown(int id, float x, float y) {
        if (id < 0 || id >= heldKey.length) return;
        int code = pad.hit(x, y);
        if (code != VirtualPad.NONE) {
            press(id, code);
        } else if ((letter ? touchDst() : dst).contains((int) x, (int) y)) {
            // Game hanya mengenal SATU penunjuk (Touch/PanCam satu mesin status). Jari ke-2 yang turun saat
            // jari pertama masih menekan diabaikan; kalau diteruskan, pointerPressed baru mereset asal geser
            // dan tiap MOVE bergantian membawa posisi dua jari -> kamera meloncat.
            for (int k = 0; k < gamePtr.length; k++) if (gamePtr[k]) {
                if (secondId >= 0) return;
                secondId = id;
                events.add(new int[] { PTR_2ND, gx(x, y), gy(x, y), fx16(x, y), fy16(x, y) });   // Touch memakainya hanya untuk seleksi 2 jari (perintah select aktif); selain itu diabaikan
                return;
            }
            gamePtr[id] = true;
            events.add(new int[] { PTR_DOWN, gx(x, y), gy(x, y), fx16(x, y), fy16(x, y) });
        }
    }

    private void touchMove(int id, float x, float y) {
        if (id < 0 || id >= heldKey.length) return;
        if (id == secondId) {
            events.add(new int[] { PTR_2ND_DRAG, gx(x, y), gy(x, y), fx16(x, y), fy16(x, y) });
            return;
        }
        if (gamePtr[id]) {
            events.add(new int[] { PTR_DRAG, gx(x, y), gy(x, y), fx16(x, y), fy16(x, y) });
            return;
        }
        int code = pad.hit(x, y);
        if (code != heldKey[id]) {
            release(id);
            if (code != VirtualPad.NONE) press(id, code);
        }
    }

    private void touchUp(int id, float x, float y) {
        if (id < 0 || id >= heldKey.length) return;
        if (id == secondId) {
            secondId = -1;
            events.add(new int[] { PTR_2ND_UP, 0, 0, 0, 0 });
        }
        if (gamePtr[id]) {
            gamePtr[id] = false;
            events.add(new int[] { PTR_UP, gx(x, y), gy(x, y), fx16(x, y), fy16(x, y) });
        }
        release(id);
    }

    private void press(int id, int code) {
        heldKey[id] = code;
        pad.setPressed(code, true);
        events.add(new int[] { KEY_DOWN, code, 0 });
        Probe.keyDown(code);
    }

    private void release(int id) {
        int code = heldKey[id];
        if (code == VirtualPad.NONE) return;
        heldKey[id] = VirtualPad.NONE;
        pad.setPressed(code, false);
        events.add(new int[] { KEY_UP, code, 0 });
        Probe.keyUp(code);
    }

    /** Posisi game (pecahan) dari titik layar; di atas panel menu yang diperbesar dipetakan balik ke posisi asli. */
    private float[] toGame(float x, float y) {
        Rect d = activeDst();
        float px = (x - d.left) * activeW() / (float) d.width(), py = (y - d.top) * activeH() / (float) d.height();
        if (zoomed) {
            float mx = activeW() / 2f, my = activeH() / 2f;
            float ux = mx + (px - mx) / MENU_ZOOM, uy = my + (py - zdy - my) / MENU_ZOOM;
            if (ux >= zx0 && ux < zx1 && uy >= zy0 && uy < zy1) return new float[] { ux, uy };
        }
        return new float[] { px, py };
    }
    private int gx(float x, float y) {
        float p = toGame(x, y)[0];
        if (wideMenu) return (int) Math.floor(p);   // boleh di luar 0..239 (area samping menu lebar)
        return Math.max(0, Math.min(activeW() - 1, (int) p));
    }
    private int gy(float x, float y) { return Math.max(0, Math.min(activeH() - 1, (int) toGame(x, y)[1])); }
    /** Posisi jari dalam piksel game x16 (tanpa dijepit), supaya gerak kamera tidak tersendat oleh pembulatan ke piksel game. */
    private int fx16(float x, float y) { return Math.round(toGame(x, y)[0] * 16f); }
    private int fy16(float x, float y) { return Math.round(toGame(x, y)[1] * 16f); }

    /** Key from a physical keyboard / hardware button. */
    public void sendKey(boolean down, int code) {
        events.add(new int[] { down ? KEY_DOWN : KEY_UP, code, 0 });
        pad.setPressed(code, down);
    }

    // ---------------------------------------------------------------- render thread
    private boolean skipPresent;
    private volatile boolean holding;      // frame terakhir ditahan: gambar yang tampil harus salinan frame sebelumnya (menu perintah)
    private Bitmap shown;
    private android.graphics.Canvas shownCanvas;

    private void keepShown() {
        if (shown == null || shown.getWidth() != screen.getWidth() || shown.getHeight() != screen.getHeight()) {
            shown = Bitmap.createBitmap(screen.getWidth(), screen.getHeight(), Bitmap.Config.ARGB_8888);
            shownCanvas = new android.graphics.Canvas(shown);
        }
        shownCanvas.drawBitmap(screen, 0, 0, null);
    }

    public void run() {
        Bridge.setRenderThread(Thread.currentThread());
        try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY); } catch (Throwable ignored) { }
        ProfSampler.start();
        while (running) {
            try {
                dispatchEvents();
                if (Host.debug) Probe.tick(Bridge.current());
                boolean gameFrame = surfaceReady && Bridge.takeRepaint();   // jangan buang permintaan repaint saat surface belum siap (game menunggu paint -> a.p() berputar selamanya)
                boolean uiOnly = pad.takeDirty() | Bridge.takeOverlay();
                if (gameFrame && surfaceReady) {
                    Displayable d = Bridge.current();
                    try {
                        if (d instanceof javax.microedition.lcdui.Canvas) {
                            Bridge.resetGraphics(g);
                            synchronized (Bridge.lock()) {
                                touch.beforePaint(d);
                                long pt0 = System.nanoTime();
                                Bridge.dlgDrawn = false;
                                Graphics.beginZoomTextFrame();   // catatan glyph CHEAT frame ini (digambar tajam di present)
                                Bridge.paint((javax.microedition.lcdui.Canvas) d, g);
                                profPaint(System.nanoTime() - pt0);
                                skipPresent = touch.afterPaint(d, screen, shown);
                                // Sesudah paint: e.dm (latar bola dunia / dunia) baru pasti setelah e.f() menggambar. Portrait: selalu false.
                                if (!skipPresent) {
                                    letter = gw > BASE_W && !touch.isFullWidth();
                                    wideMenu = letter && touch.globeScreen() && javax.microedition.lcdui.Image.menuWide() != null;
                                    dlgFrame = Bridge.dlgDrawn;
                                    mapDlg = dlgFrame && Bridge.mapSettingsOpen(d.getClass());
                                    Graphics.snapshotPopup();
                                    popupZoom = touch.popupVisible() && !Bridge.modOverlayOpen(d.getClass());
                                    touch.popupZoomed = popupZoom && Graphics.popupBitmap() != null;
                                    hudZoom = touch.hudTopVisible();
                                    hudDim = !touch.isMapView();
                                }
                            }
                        }
                    } catch (Throwable t) {
                        Host.reportError("paint", t);
                    } finally {
                        Bridge.paintDone();        // game (menunggu di repaint()) boleh lanjut menyiapkan frame berikutnya selagi frame ini ditampilkan
                    }
                    if (skipPresent) { skipPresent = false; holding = true; }
                    else { holding = false; present(); keepShown(); }
                } else if (surfaceReady && StallWatch.report != stallShown) {
                    stallShown = StallWatch.report;
                    present();                    // tampilkan/hapus laporan macet walau game tidak meminta frame
                } else if (uiOnly && surfaceReady) {
                    present();                    // hanya tombol virtual berubah: tampilkan ulang gambar terakhir, jangan paint game lagi
                } else if (Host.debug && surfaceReady && System.currentTimeMillis() - lastDbgTick > 500) {
                    lastDbgTick = System.currentTimeMillis();
                    present();
                } else {
                    try { Thread.sleep(2); } catch (InterruptedException ignored) { }
                }
            } catch (Throwable t) {
                Host.reportError("render", t);
                try { Thread.sleep(50); } catch (InterruptedException ignored) { }
            }
        }
    }

    private void dispatchEvents() {
        int[] ev;
        while ((ev = events.poll()) != null) {
            Displayable d = Bridge.current();
            if (!(d instanceof javax.microedition.lcdui.Canvas)) continue;
            javax.microedition.lcdui.Canvas c = (javax.microedition.lcdui.Canvas) d;
            try {
                if (ev[0] >= PTR_DOWN && touch.handle(c, ev[0], ev[1], ev[2], ev.length > 4 ? ev[3] : ev[1] << 4, ev.length > 4 ? ev[4] : ev[2] << 4)) continue;
                switch (ev[0]) {
                    case KEY_DOWN: Bridge.keyPressed(c, ev[1]); break;
                    case KEY_UP: Bridge.keyReleased(c, ev[1]); break;
                    case PTR_DOWN: Bridge.pointerPressed(c, ev[1], ev[2]); break;
                    case PTR_DRAG: Bridge.pointerDragged(c, ev[1], ev[2]); break;
                    default: Bridge.pointerReleased(c, ev[1], ev[2]); break;
                }
            } catch (Throwable t) {
                Host.reportError("input", t);
            }
        }
    }

    private final android.graphics.Paint blackFill = new android.graphics.Paint();
    { blackFill.setColor(0xFF000000); }

    private int[] stripPx, expPx, fgPx;
    private Bitmap expSrc, fgBmp;
    private int expX;
    /**
     * Layar globe di viewport lebar. Strip 240 px dari buffer game dibandingkan piksel demi piksel dengan latar yang seharusnya
     * (menuWide, potongan tengah); latar di strip kadang bergeser vertikal beberapa baris dari latar lebar, atau sebagian barisnya
     * belum digambar (sisa rumput battle / hitam sesudah Restart). Langkah: (1) cari pergeseran vertikal terbaik s; (2) baris yang
     * hampir tidak cocok dengan latar sama sekali dibuang; (3) piksel yang sama dengan latar dibuat transparan, sisanya (kartu,
     * teks, ikon) digambar di atas latar lebar -> tanpa sambungan. Mengembalikan false bila tidak bisa memeriksa / tidak ada kecocokan.
     */
    private boolean drawGlobeStrip(Canvas c, Bitmap bmp, Bitmap wide) {
        try {
            final int W = BASE_W, rows = gh;
            if (bmp.getWidth() < W || bmp.getHeight() < rows || wide.getWidth() < W) return false;
            if (stripPx == null) { stripPx = new int[W * rows]; fgPx = new int[W * rows]; fgBmp = Bitmap.createBitmap(W, rows, Bitmap.Config.ARGB_8888); }
            int eh = Math.min(rows, wide.getHeight());
            if (wide != expSrc || expPx == null) {
                expPx = new int[W * eh]; expX = (wide.getWidth() - W) / 2;
                wide.getPixels(expPx, 0, W, expX, 0, W, eh);
                expSrc = wide;
            }
            bmp.getPixels(stripPx, 0, W, 0, 0, W, rows);
            // (1) pergeseran vertikal terbaik: strip baris y berisi latar baris y+s
            int bestS = 0, bestN = -1;
            for (int sh = -14; sh <= 14; sh++) {
                int n = 0;
                for (int y = 0; y < rows; y += 3) {
                    int ey = y + sh; if (ey < 0 || ey >= eh) continue;
                    for (int x = 0; x < 14; x++) {
                        if (near(stripPx[y * W + x], expPx[ey * W + x])) n++;
                        if (near(stripPx[y * W + (W - 1 - x)], expPx[ey * W + (W - 1 - x)])) n++;
                    }
                }
                if (n > bestN) { bestN = n; bestS = sh; }
            }
            if (bestN < 40) return false;   // tidak ada kecocokan: bukan layar globe bawaan -> gambar apa adanya
            // (2)+(3) baris tak cocok dibuang; piksel cocok -> transparan
            for (int y = 0; y < rows; y++) {
                int ey = y + bestS, o = y * W, cnt = 0;
                boolean ok = ey >= 0 && ey < eh;
                if (ok) {
                    int eo = ey * W;
                    for (int x = 0; x < W; x++) if (near(stripPx[o + x], expPx[eo + x])) cnt++;
                    ok = dlgFrame || cnt >= W / 7;   // >= ~14% piksel baris = latar polos (kartu menutupi paling banyak ~70%); frame dialog mod: semua baris dipertahankan
                    if (ok) for (int x = 0; x < W; x++) fgPx[o + x] = near(stripPx[o + x], expPx[eo + x]) ? 0 : (stripPx[o + x] | 0xFF000000);
                }
                if (!ok) java.util.Arrays.fill(fgPx, o, o + W, 0);
            }
            fgBmp.setPixels(fgPx, 0, W, 0, 0, W, rows);
            Rect d = activeDst();
            if (touch.globeScreen() && !dlgFrame && rows >= ZY1) {
                // baris panel diisi penuh di antara piksel terluarnya, supaya bagian dalam panel tidak bolong
                for (int y = ZY0; y < ZY1; y++) {
                    int o = y * W, a = ZX0, b = ZX1 - 1;
                    while (a <= b && fgPx[o + a] == 0) a++;
                    while (b >= a && fgPx[o + b] == 0) b--;
                    for (int x = a; x <= b; x++) fgPx[o + x] = stripPx[o + x] | 0xFF000000;
                }
                fgBmp.setPixels(fgPx, 0, W, 0, 0, W, rows);
                float s = d.width() / (float) W, cx = d.left + W / 2f * s, cy = d.top + rows / 2f * s;
                // di luar panel (judul, sorotan negara pada peta misi): ukuran asli
                drawPart(c, d, s, 0, 0, W, ZY0);
                drawPart(c, d, s, 0, ZY1, W, rows);
                drawPart(c, d, s, 0, ZY0, ZX0, ZY1);
                drawPart(c, d, s, ZX1, ZY0, W, ZY1);
                RectF to = new RectF(cx + (ZX0 - W / 2f) * MENU_ZOOM * s, cy + (ZY0 - rows / 2f) * MENU_ZOOM * s,
                        cx + (ZX1 - W / 2f) * MENU_ZOOM * s, cy + (ZY1 - rows / 2f) * MENU_ZOOM * s);
                c.drawBitmap(fgBmp, new Rect(ZX0, ZY0, ZX1, ZY1), to, blit);
                zx0 = ZX0; zy0 = ZY0; zx1 = ZX1; zy1 = ZY1; zdy = 0;
                zoomed = true;
            } else {
                c.drawBitmap(fgBmp, new Rect(0, 0, W, rows), d, blit);
                if (mapDlg) drawMapDlg(c, bmp, d, rows);
            }
            return true;
        } catch (Throwable t) { return false; }
    }
    /** MAP SETTINGS: salin kotak dialog (opak) dan gambar 135% di atas kotak asli, yang tertutup seluruhnya. */
    private void drawMapDlg(Canvas c, Bitmap bmp, Rect d, int rows) {
        // ukuran kotak sama dengan hitungan rmn.pt (6 baris pengaturan, lebar 200)
        int n = Math.max(1, Math.min(6, (rows - 86) / 14));
        int bh = Math.min(rows, Math.max(136, n * 14 + 41) + 26);
        int x0 = (BASE_W - 200) / 2, y0 = (rows - bh) / 2, x1 = x0 + 200, y1 = y0 + bh;
        float s = d.width() / (float) BASE_W, cx = d.left + BASE_W / 2f * s, cy = d.top + rows / 2f * s;
        float k = MENU_ZOOM * s, dy = MAP_DLG_DY * s;
        c.drawBitmap(bmp, new Rect(x0, y0, x1, y1), new RectF(cx + (x0 - BASE_W / 2f) * k, cy + (y0 - rows / 2f) * k + dy,
                cx + (x1 - BASE_W / 2f) * k, cy + (y1 - rows / 2f) * k + dy), blit);
        zx0 = x0; zy0 = y0; zx1 = x1; zy1 = y1; zdy = MAP_DLG_DY;
        zoomed = true;
    }
    private void drawPart(Canvas c, Rect d, float s, int x0, int y0, int x1, int y1) {
        c.drawBitmap(fgBmp, new Rect(x0, y0, x1, y1), new RectF(d.left + x0 * s, d.top + y0 * s, d.left + x1 * s, d.top + y1 * s), blit);
    }
    private static boolean near(int p, int q) {
        int dr = ((p >> 16) & 255) - ((q >> 16) & 255), dg = ((p >> 8) & 255) - ((q >> 8) & 255), db = (p & 255) - (q & 255);
        return Math.abs(dr) + Math.abs(dg) + Math.abs(db) <= 9;
    }

    private void present() {
        if (Bridge.viewDirty) { Bridge.viewDirty = false; viewSave(); }
        boolean uiSmooth = HudOverlay.smooth();
        uiPaint.setFilterBitmap(uiSmooth);
        hudDimPaint.setFilterBitmap(uiSmooth && SMOOTH_HUD_TOP);
        hudDimSharp.setFilterBitmap(false);
        SurfaceHolder h = getHolder();
        Canvas c = null;
        try {
            c = Build.VERSION.SDK_INT >= 26 ? h.lockHardwareCanvas() : h.lockCanvas();
            if (c == null) return;
            c.drawColor(0xFF000000);
            Bitmap bmp = holding && shown != null ? shown : screen;
            android.graphics.Bitmap wide = wideMenu ? javax.microedition.lcdui.Image.menuWide() : null;
            if (wide != null) c.drawBitmap(wide, wideSrc, dst, blit);
            zoomed = false;
            if (wide != null && letter && drawGlobeStrip(c, bmp, wide)) { /* baris kosong/rumput dilewati: latar lebar terlihat */ }
            else {
                Paint mp = blit;
                if (!letter && Bridge.mapCols > 8 && touch.isMapView()) mp = mapPaint();
                else if (Bridge.mapCols > 8 && !Bridge.viewSharp && touch.worldOrBigMap()) mp = blitSmooth;   // VIEW SMOOTH: Pause/Info dan Peta Besar ikut halus (tanpa koreksi terang: game sudah menggelapkannya)
                c.drawBitmap(bmp, letter ? srcL : src, activeDst(), mp);
            }
            if (touch.globeScreen()) {   // BAGIAN 33: baris bawah bitmap tidak tertimpa layar globe -> sisa gambar battle muncul; tutup 6 baris game terbawah
                Rect d = activeDst();
                float sc = d.height() / (float) activeH();
                if (wide != null) {          // viewport lebar: isi ulang baris bawah dengan latar, bukan hitam
                    c.save();
                    c.clipRect(dst.left, d.bottom - 12 * sc, dst.right, d.bottom);   // 12 baris (dulu 6): sisa rumput battle sesudah Restart ada sampai ~8 baris dari dasar
                    c.drawBitmap(wide, wideSrc, dst, blit);
                    c.restore();
                } else c.drawRect(d.left, d.bottom - 6 * sc, d.right, d.bottom, blackFill);
            }
            drawHudTop(c);
            drawPopup(c);
            // Teks panel CHEAT (glyph diperbesar): digambar di resolusi layar dari glyph asli
            // (Graphics.drawZoomText), bukan dari buffer, supaya hurufnya jelas tidak buram.
            Graphics.drawZoomText(c, activeDst(), letter ? srcL.left : 0, letter ? srcL.width() : gw, uiPaint);
            touch.drawOverlay(c, wide != null ? dst : activeDst());
            pad.draw(c);
            dbgFrames++;
            if (Host.debug) drawDebug(c);
            if (!Host.release) drawDebugButton(c);
            if (!Host.release) {            // release: tanpa overlay diagnostik (error & macet tetap masuk logcat)
                if (Host.error != null) drawError(c);
                String[] st = StallWatch.report;
                if (st != null) drawStall(c, st);
            }
        } catch (Throwable t) {
            // surface went away while drawing; the next frame will recover
        } finally {
            if (c != null) {
                try { h.unlockCanvasAndPost(c); } catch (Throwable ignored) { }
            }
        }
    }

    // ---- profiler: waktu Canvas.paint game (thread render) + GC ART per detik ----
    private long pwStart = System.nanoTime(), pwSum, pwMax;
    private int pwN, pwAvgUs, pwMaxUs, pwCount;
    private long gcCount0 = -1, gcTime0, gcBlock0;
    private int gcPerSec, gcMsPerSec, gcBlockPerSec;

    private void profPaint(long ns) {
        pwSum += ns; if (ns > pwMax) pwMax = ns; pwN++;
        long now = System.nanoTime();
        if (now - pwStart >= 1000000000L) {
            pwAvgUs = (int) (pwSum / Math.max(pwN, 1) / 1000L); pwMaxUs = (int) (pwMax / 1000L); pwCount = pwN;
            pwStart = now; pwSum = 0; pwMax = 0; pwN = 0;
            if (Build.VERSION.SDK_INT >= 23) {
                try {
                    long cnt = Long.parseLong(android.os.Debug.getRuntimeStat("art.gc.gc-count"));
                    long tm = Long.parseLong(android.os.Debug.getRuntimeStat("art.gc.gc-time"));
                    long bl = Long.parseLong(android.os.Debug.getRuntimeStat("art.gc.blocking-gc-count"));
                    if (gcCount0 >= 0) { gcPerSec = (int) (cnt - gcCount0); gcMsPerSec = (int) (tm - gcTime0); gcBlockPerSec = (int) (bl - gcBlock0); }
                    gcCount0 = cnt; gcTime0 = tm; gcBlock0 = bl;
                } catch (Throwable ignored) { }
            }
        }
    }

    private String[] profLines() {
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) >> 20;
        return new String[] {
            "PROF logika " + Bridge.profLoops + "/dtk kerja avg=" + (Bridge.profWorkAvgUs / 1000f) + " maks=" + (Bridge.profWorkMaxUs / 1000f)
                + "ms telat=" + Bridge.profLate + " tidur=" + Bridge.profReqAvgMs + "ms",
            "PROF paint " + pwCount + "/dtk avg=" + (pwAvgUs / 1000f) + " maks=" + (pwMaxUs / 1000f) + "ms | GC " + gcPerSec + "x "
                + gcMsPerSec + "ms blok=" + gcBlockPerSec + " heap=" + usedMb + "MB" };
    }

    private void drawDebug(Canvas c) {
        long now = System.currentTimeMillis();
        if (now - dbgSecStart >= 1000) { dbgFps = dbgFrames; dbgFrames = 0; dbgSecStart = now; }
        if (Host.dumpThreads && now >= dbgNext) { dbgNext = now + 1000; try { dbgThreads = Host.threadLines(); } catch (Throwable ignored) { } }
        java.util.ArrayList<String> lines = new java.util.ArrayList<String>();
        lines.add("DEBUG MODE fps=" + dbgFps
                + "  screen=" + (Bridge.current() == null ? "null" : Bridge.current().getClass().getName()));
        for (String pl : profLines()) lines.add(pl);
        for (String sl : ProfSampler.lines) lines.add(sl);
        if (Host.dumpThreads) lines.addAll(dbgThreads);
        for (String l : Host.logLines()) lines.add(l);
        float size = Math.max(8f, getWidth() / 100f);
        dbgText.setTextSize(size);
        dbgText.setColor(0xFF66FF66);
        dbgBg.setColor(0x80000000);   // hitam 50% transparan

        float lineH = size + 2f;      // samakan dengan spasi baris yang Anda pakai
        float padX = size * 0.4f;
        float rowTop = 0f;            // log kembali ke paling atas

        for (String l : lines) {
            if (l.length() > 190) l = l.substring(0, 190);
            float tw = dbgText.measureText(l);
             // Kotak latar selebar teks + padding kanan, tingginya pas 1 baris agar tidak tumpang tindih
            c.drawRect(0, rowTop, tw + padX * 2f, rowTop + lineH, dbgBg);
            c.drawText(l, padX, rowTop + size * 0.85f, dbgText);
            rowTop += lineH;
        }
    }

    private void drawStall(Canvas c, String[] lines) {
        // huruf disesuaikan agar semua baris (3 sampel) muat dalam satu screenshot
        float size = Math.max(9f, Math.min(getWidth() / 48f, getHeight() / (lines.length + 2f) - 2f));
        text.setTextSize(size);
        text.setColor(0xFFFFFF00);
        Paint bg = new Paint();
        bg.setColor(0x00000000);
        c.drawRect(0, 0, getWidth(), (lines.length + 1) * (size + 2f), bg);
        float y = size * 1.4f;
        for (String l : lines) {
            c.drawText(l, size * 0.5f, y, text);
            y += size + 2f;
        }
    }

    private void drawError(Canvas c) {
        String[] lines = Host.error.split("\n");
        float size = Math.max(14f, getWidth() / 42f);
        text.setTextSize(size);
        text.setColor(0xFFFF8080);
        float h = Math.min(lines.length, 40) * (size + 2f) + size;
        Paint bg = new Paint();
        bg.setColor(0x00000000);
        c.drawRect(0, 0, getWidth(), h, bg);
        float y = size * 1.4f;
        for (int i = 0; i < lines.length && i < 40; i++) {
            c.drawText(lines[i], size * 0.5f, y, text);
            y += size + 2f;
        }
    }
}
