package com.aowmod.gl.android;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

import javax.microedition.lcdui.Bridge;

/**
 * HUD bawah baru (kotak besar untuk layar sentuh), digambar di atas bitmap game pada resolusi layar.
 * Aset dibuat pada skala 3x (lebar 720 px = 240 px game x 3); geometri di bawah dalam "piksel aset" relatif terhadap dasar HUD
 * (dasar = tepi bawah viewport game). Skala tampil = (lebar viewport game / 240) / 3.
 * HUD lama (sprite 134/144) disembunyikan game lewat Bridge.hudSpriteY (tools/HudHidePatch) saat mode peta.
 */
final class HudOverlay {
    /** Piksel aset per piksel game. */
    static final float ASSET_SCALE = 3f;
    // geometri (piksel aset); y = jarak ke atas dari dasar HUD
    static final int FRAME_W = 230, FRAME_H = 210, SOFT_W = HudGeom.SOFT_W, SOFT_H = HudGeom.SOFT_H, BOX_W = HudGeom.BOX_W, BOX_H = HudGeom.BOX_H;
    static final int FRAME_L_X = 0, FRAME_R_X = 490, SOFT_L_X = HudGeom.SOFT_L_X, SOFT_R_X = HudGeom.SOFT_R_X;
    static final int BOX_X0 = HudGeom.BOX_X0, BOX_STEP = HudGeom.BOX_STEP, BOX_N = HudGeom.BOX_N;
    static final int HUD_W = HudGeom.HUD_W;
    /** Landscape: separuh kanan HUD (kotak 7/9, bingkai kanan, soft kanan) digeser ke tepi kanan viewport; piksel aset, diisi draw() dari lebar viewport. */
    private int sh;

    /** Yang sedang ditekan: 0..3 = kotak 1/3/7/9, 4 = soft kiri, 5 = soft kanan, -1 = tidak ada (diisi Touch). */
    volatile int pressed = -1;

    /** Kotak 1/3/7/9 yang SELALU aktif (box_active) selama unit terseleksi = isi grup itu (diisi Touch tiap frame; null = tidak ada). */
    volatile boolean[] active;

    /** Layout 4+4: kotak MENU kanan (0..3) yang box_active-nya menyala terus (perintah select/move/fire yang menunggu sentuhan di dunia); null = tidak ada. */
    volatile boolean[] activeR;

    /** Mode peta landscape: layout 4+4 (4 kotak grup di kiri, 4 kotak menu di kanan). Diisi Touch sebelum draw() mode peta; layar lain tetap layout lama 2+2. */
    volatile boolean split4;

    private Bitmap frameL, frameR, softL, softR, box, boxActive, unitBoxBmp, unitIconBmp, unitFontBmp;
    private Bitmap skMap, skConfirm, skPause, skCancel, mapMin, mapPlus;   // ikon softkey (piksel asli 3x, dipusatkan di bg soft key)
    private boolean loaded;
    private final Paint bmp = new Paint();
    private final Paint ink = new Paint();
    private final RectF r = new RectF();

    // font blok 5x5 (bit tinggi = kiri), simetris atas-bawah
    private static final int[][] FONT = {
        { 0x1F, 0x11, 0x11, 0x11, 0x1F },   // 0
        { 0x0E, 0x06, 0x06, 0x06, 0x0F },   // 1
        { 0x1F, 0x01, 0x1F, 0x10, 0x1F },   // 2
        { 0x1F, 0x01, 0x0F, 0x01, 0x1F },   // 3
        { 0x11, 0x11, 0x1F, 0x01, 0x01 },   // 4
        { 0x1F, 0x10, 0x1F, 0x01, 0x1F },   // 5
        { 0x1F, 0x10, 0x1F, 0x11, 0x1F },   // 6
        { 0x1F, 0x01, 0x01, 0x01, 0x01 },   // 7
        { 0x1F, 0x11, 0x1F, 0x11, 0x1F },   // 8
        { 0x1F, 0x11, 0x1F, 0x01, 0x1F },   // 9
    };
    private static final int INK = 0xFFD7C3FF;

    HudOverlay() {
        bmp.setFilterBitmap(false);
        bmp.setAntiAlias(false);
        ink.setColor(INK);
        ink.setAntiAlias(false);
    }

    /** VIEW SMOOTH (menu OPTIONS) di layar peta landscape: ikon dan HUD digambar dengan filter bilinear; VIEW SHARP / portrait: tajam seperti semula. */
    static boolean smooth() { return Bridge.mapCols > 8 && !Bridge.viewSharp; }

    /** Aset HUD dibuat 3x (blok piksel 3 px bertangga): bila smooth, dirata-rata per SOFT_DIV x SOFT_DIV lalu diperbesar bilinear, jadi selembut peta (seni 1x diperbesar). */
    static final int SOFT_DIV = 3;
    /** Pembesaran nearest sesudah dirata-rata (1 = paling lembut tetapi warna/garis tipis pudar; 3 = hampir tajam). 2 = tepi halus, warna tetap pekat. */
    static final int SOFT_UP = 2;
    private final java.util.IdentityHashMap<Bitmap, Bitmap> softCache = new java.util.IdentityHashMap<Bitmap, Bitmap>();

    /** Versi lembut aset (dibuat sekali, di-cache); aset asli bila VIEW SHARP / portrait. */
    private Bitmap S(Bitmap b) {
        if (b == null || !smooth()) return b;
        Bitmap s = softCache.get(b);
        if (s == null) {
            Bitmap one; synchronized (ONE_X) { one = ONE_X.get(b); }
            s = one != null ? upNearest(one) : soften(b);
            softCache.put(b, s);
        }
        return s;
    }

    /** Aset ukuran asli game -> nearest SOFT_UP x (tanpa perataan; piksel asli dipakai apa adanya). */
    private static Bitmap upNearest(Bitmap one) {
        final int U = SOFT_UP, w = one.getWidth(), h = one.getHeight(), uw = w * U, uh = h * U;
        int[] src = new int[w * h], up = new int[uw * uh];
        one.getPixels(src, 0, w, 0, 0, w, h);
        for (int y = 0; y < uh; y++) for (int x = 0; x < uw; x++) up[y * uw + x] = src[(y / U) * w + x / U];
        return Bitmap.createBitmap(up, uw, uh, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap soften(Bitmap b) {
        final int D = SOFT_DIV, w = b.getWidth(), h = b.getHeight(), nw = Math.max(1, (w + D - 1) / D), nh = Math.max(1, (h + D - 1) / D);
        int[] src = new int[w * h], out = new int[nw * nh];
        b.getPixels(src, 0, w, 0, 0, w, h);
        for (int j = 0; j < nh; j++)
            for (int i = 0; i < nw; i++) {
                long sa = 0, sr = 0, sg = 0, sb = 0; int n = 0;
                for (int y = j * D; y < Math.min(h, j * D + D); y++)
                    for (int x = i * D; x < Math.min(w, i * D + D); x++) {
                        int p = src[y * w + x], a = p >>> 24;
                        sa += a; sr += ((p >> 16) & 255) * a; sg += ((p >> 8) & 255) * a; sb += (p & 255) * a; n++;
                    }
                if (sa == 0 || n == 0) { out[j * nw + i] = 0; continue; }
                out[j * nw + i] = ((int) (sa / n) << 24) | ((int) (sr / sa) << 16) | ((int) (sg / sa) << 8) | (int) (sb / sa);
            }
        final int U = SOFT_UP, uw = nw * U, uh = nh * U;
        int[] up = new int[uw * uh];
        for (int y = 0; y < uh; y++) for (int x = 0; x < uw; x++) up[y * uw + x] = out[(y / U) * nw + x / U];
        return Bitmap.createBitmap(up, uw, uh, Bitmap.Config.ARGB_8888);
    }

    /** Skala piksel aset -> piksel layar untuk viewport game dst. */
    static float scale(Rect dst) { return (Bridge.mapCols == 8 ? dst.width() / 240f : dst.height() / (float) Bridge.viewH) / ASSET_SCALE; }   // landscape: skala dari tinggi (piksel game persegi)

    /** Tinggi HUD terpakai (piksel game) = kotak/soft key; dipakai Touch untuk area sentuh. */
    static float boxTopGame() { return BOX_H / ASSET_SCALE; }

    private Bitmap load(String n) {
        try {
            java.io.InputStream in = Host.openAsset("hud/" + n);
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false;
                Bitmap b = BitmapFactory.decodeStream(in, null, o);
                tryOneX(b, "hud/" + n);
                return b;
            } finally { in.close(); }
        } catch (Throwable t) { Host.reportError("hud " + n, t); return null; }
    }

    /** Versi ukuran asli game (1 px aset = 1 px game) per aset 3x, dari berkas `nama@1x.png` di folder yang sama; dipakai mode smooth sebagai pengganti perataan 3x3. */
    private static final java.util.IdentityHashMap<Bitmap, Bitmap> ONE_X = new java.util.IdentityHashMap<Bitmap, Bitmap>();

    /** Dipanggil setelah aset 3x `assetPath` (mis. "hud/cmd_3_move.png") dimuat: bila ada `hud/cmd_3_move@1x.png`, daftarkan sebagai sumber smooth. Diam bila tidak ada. */
    static void tryOneX(Bitmap big, String assetPath) {
        if (big == null || !assetPath.endsWith(".png")) return;
        // Ikon perintah unit (cmd_*), soft key (sk_*) dan menu bangunan (bld_*) bukan seni piksel 1:1: PNG 3x-nya sudah halus, jadi dipakai sendiri
        // sebagai sumber smooth (nearest 2x + bilinear) tanpa berkas @1x salinan (bagian 82.3, 83).
        if (assetPath.startsWith("hud/cmd_") || assetPath.startsWith("hud/sk_") || assetPath.startsWith("hud/bld_")) {
            synchronized (ONE_X) { ONE_X.put(big, big); }
            return;
        }
        try {
            java.io.InputStream in = Host.openAsset(assetPath.substring(0, assetPath.length() - 4) + "@1x.png");
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false;
                Bitmap one = BitmapFactory.decodeStream(in, null, o);
                if (one != null) synchronized (ONE_X) { ONE_X.put(big, one); }
            } finally { in.close(); }
        } catch (Throwable ignored) { }
    }

    private void ensure() {
        if (loaded) return;
        loaded = true;
        frameL = load("left_frame.png"); frameR = load("right_frame.png");
        softL = load("bg_left_soft_key.png"); softR = load("bg_right_soft_key.png");
        box = load("box.png"); boxActive = load("box_active.png");
        skMap = load("sk_left_map.png"); skConfirm = load("sk_left_confirm.png");
        skPause = load("sk_right_pause.png"); skCancel = load("sk_right_cancel.png");
        mapMin = load("map_1_min.png"); mapPlus = load("map_3_plus.png");
        unitBoxBmp = load("unit_box.png"); unitIconBmp = load("unit_icon.png"); unitFontBmp = load("unit_font.png");
    }

    /** Pergeseran separuh kanan HUD (piksel aset) untuk rect tampil dst: 0 pada layar 240 (portrait, atau layar non-peta yang di-letterbox). */
    static int shift(Rect dst) { return HudGeom.shiftR(HudGeom.gameWidth(dst.width(), dst.height(), Bridge.viewH)); }

    private void put(Canvas c, Bitmap b, Rect dst, float k, int ax, int ay, int w, int h, boolean right) {
        if (b == null) return;
        float l = dst.left + (ax + (right ? sh : 0)) * k, bottom = dst.bottom;
        r.set(l, bottom - ay * k, l + w * k, bottom - (ay - h) * k);
        c.drawBitmap(S(b), null, r, bmp);
    }

    /** Kotak slot ke-i: lebar, tinggi, dan jarak dibulatkan ke piksel layar supaya semua kotak (dan tepinya) identik. */
    private void putSlot(Canvas c, Bitmap b, Rect dst, float k, int baseX, int step, int i, boolean right) {
        if (b == null) return;
        int l = Math.round(dst.left + (baseX + (right ? sh : 0)) * k) + i * Math.round(step * k);
        int h = Math.round(BOX_H * k);
        r.set(l, dst.bottom - h, l + Math.round(BOX_W * k), dst.bottom);
        c.drawBitmap(S(b), null, r, bmp);
    }

    /** Titik tengah ikon di dalam bg soft key (piksel aset; sedikit ke bawah karena takik diagonal di sudut atas dalam). */
    static final int SOFT_ICON_CY = 43;   // titik tengah isi (gelap) bg soft key diukur dari piksel: y 43.5 dari atas; x 49 (kiri) / 51 (kanan)

    /** Ikon di tengah soft key (down dipertahankan untuk pemakaian nanti; saat ini tidak diisi Touch). */
    private void softIcon(Canvas c, Rect dst, float k, Bitmap b, int softX, int cx, boolean down) {
        if (b == null) return;
        bmp.setAlpha(down ? 150 : 255);
        put(c, b, dst, k, softX + cx - b.getWidth() / 2, Math.round(SOFT_H - SOFT_ICON_CY - 0.5f + b.getHeight() / 2f), b.getWidth(), b.getHeight(), softX == SOFT_R_X);
        bmp.setAlpha(255);
    }

    /** Ikon kotak HUD Peta Besar: kotak 1 = minus (perkecil, tombol 1), kotak 2 = plus (perbesar, tombol 3); kotak 0 dan 3 kosong. */
    Bitmap[] bigMapIcons() { ensure(); return new Bitmap[] { null, mapMin, mapPlus, null }; }

    /** Peta Besar layout 4+4: ikon di kotak kanan BIG_MINUS (minus) dan BIG_PLUS (plus). */
    Bitmap[] bigMapIcons4() {
        ensure();
        Bitmap[] r4 = new Bitmap[HudGeom.BOX_N];
        r4[HudGeom.BIG_MINUS] = mapMin; r4[HudGeom.BIG_PLUS] = mapPlus;
        return r4;
    }

    /** Ikon menu unit dipusatkan di kotak slot (piksel asli aset). */
    private void boxIcon(Canvas c, Rect dst, float k, Bitmap b, int boxX, boolean right) {
        if (b == null) return;
        put(c, b, dst, k, boxX + (BOX_W - b.getWidth()) / 2, (BOX_H + b.getHeight()) / 2, b.getWidth(), b.getHeight(), right);
    }

    /**
     * counts = jumlah unit grup 1/3/7/9 (4 angka). Digambar hanya bila dipanggil (mode peta).
     * menuIcons != null = menu perintah unit aktif: 4 kotak menampilkan ikon (null = kotak kosong) sebagai pengganti angka.
     * confirmMode: soft kiri = Confirm (true) atau Map (false); cancelMode: soft kanan = Cancel (true) atau Pause (false).
     */
    void draw(Canvas c, Rect dst, int[] counts, boolean confirmMode, boolean cancelMode, Bitmap[] menuIcons) {
        draw(c, dst, counts, confirmMode, cancelMode, menuIcons, true);
    }

    /**
     * showBoxes = false: lewati baris 4 kotak slot DAN frame kiri/kanan (hanya bg soft key + ikon confirm/cancel). Frame
     * dilewati juga karena bentuknya dirancang membingkai kotak slot -- tanpa kotak di antaranya, frame tampil seperti
     * bracket mengambang tak berguna (laporan user: "Left dan Right frame jangan ditampilkan di menu utama"). Dipakai
     * untuk SEMUA layar eQ==0 (Pause sungguhan maupun menu utama & turunannya): lihat bagian 24 kenapa keduanya
     * diseragamkan (tidak ada field yang bisa membedakan Pause sungguhan dari menu utama setelah kembali dari misi).
     */
    void draw(Canvas c, Rect dst, int[] counts, boolean confirmMode, boolean cancelMode, Bitmap[] menuIcons, boolean showBoxes) {
        ensure();
        bmp.setFilterBitmap(smooth());
        float k = scale(dst);
        sh = shift(dst);
        // kotak, soft key, frame (urutan: bawah -> atas); kotak 0/1 + soft kiri + bingkai kiri di tepi kiri, kotak 2/3 + soft kanan + bingkai kanan di tepi kanan
        final int half = BOX_N / 2;
        final boolean four = split4 && showBoxes && HudGeom.wide4(HudGeom.gameWidth(dst.width(), dst.height(), Bridge.viewH));
        if (four) {
            // layout 4+4: kiri = 4 kotak grup (angka), kanan = 4 kotak menu (ikon perintah unit / menu bangunan; kosong bila tidak ada menu)
            boolean[] onL = new boolean[BOX_N], onR = new boolean[BOX_N];
            for (int i = 0; i < BOX_N; i++) {
                onL[i] = active != null && i < active.length && active[i];
                onR[i] = pressed == HudGeom.RIGHT0 + i || (activeR != null && i < activeR.length && activeR[i]);
            }
            for (int i = 0; i < BOX_N; i++) {
                if (!onL[i]) putSlot(c, box, dst, k, BOX_X0, HudGeom.STEP4, i, false);
                if (!onR[i]) putSlot(c, box, dst, k, HudGeom.RBOX_X0, HudGeom.STEP4, i, true);
            }
            for (int i = 0; i < BOX_N; i++) {
                if (onL[i]) putSlot(c, boxActive, dst, k, BOX_X0, HudGeom.STEP4, i, false);
                if (onR[i]) putSlot(c, boxActive, dst, k, HudGeom.RBOX_X0, HudGeom.STEP4, i, true);
            }
            put(c, softL, dst, k, SOFT_L_X, SOFT_H, SOFT_W, SOFT_H, false);
            put(c, softR, dst, k, SOFT_R_X, SOFT_H, SOFT_W, SOFT_H, true);
            put(c, frameL, dst, k, FRAME_L_X, FRAME_H, FRAME_W, FRAME_H, false);
            put(c, frameR, dst, k, FRAME_R_X, FRAME_H, FRAME_W, FRAME_H, true);
            softIcon(c, dst, k, confirmMode ? skConfirm : skMap, SOFT_L_X, 49, pressed == 4);
            softIcon(c, dst, k, cancelMode ? skCancel : skPause, SOFT_R_X, 51, pressed == 5);
            for (int i = 0; i < BOX_N; i++) {
                if (counts != null) digits(c, dst, k, i < counts.length ? counts[i] : 0, BOX_X0 + HudGeom.STEP4 * i, false);   // counts null (Peta Besar) = kotak kiri kosong
                if (menuIcons != null && i < menuIcons.length) boxIcon(c, dst, k, menuIcons[i], HudGeom.RBOX_X0 + HudGeom.STEP4 * i, true);
            }
            return;
        }
        if (showBoxes) {
            // kotak biasa dulu, kotak aktif (box_active) DIGAMBAR BELAKANGAN agar tepinya tidak tertutup kotak tetangga (kotak saling tumpang 3 px)
            boolean[] on = new boolean[BOX_N];
            for (int i = 0; i < BOX_N; i++) on[i] = pressed == i || (active != null && menuIcons == null && i < active.length && active[i]);
            for (int i = 0; i < BOX_N; i++) if (!on[i]) putSlot(c, box, dst, k, BOX_X0, BOX_STEP, i, i >= half);
            for (int i = 0; i < BOX_N; i++) if (on[i]) putSlot(c, boxActive, dst, k, BOX_X0, BOX_STEP, i, i >= half);
        }
        put(c, softL, dst, k, SOFT_L_X, SOFT_H, SOFT_W, SOFT_H, false);
        put(c, softR, dst, k, SOFT_R_X, SOFT_H, SOFT_W, SOFT_H, true);
        if (showBoxes) {
            put(c, frameL, dst, k, FRAME_L_X, FRAME_H, FRAME_W, FRAME_H, false);
            put(c, frameR, dst, k, FRAME_R_X, FRAME_H, FRAME_W, FRAME_H, true);
        }
        softIcon(c, dst, k, confirmMode ? skConfirm : skMap, SOFT_L_X, 49, pressed == 4);
        softIcon(c, dst, k, cancelMode ? skCancel : skPause, SOFT_R_X, 51, pressed == 5);
        if (!showBoxes) return;
        for (int i = 0; i < BOX_N; i++) {
            if (menuIcons != null) boxIcon(c, dst, k, i < menuIcons.length ? menuIcons[i] : null, BOX_X0 + BOX_STEP * i, i >= half);
            else digits(c, dst, k, counts != null && i < counts.length ? counts[i] : 0, BOX_X0 + BOX_STEP * i, i >= half);
        }
    }

    // ---- Kotak jumlah unit terseleksi (pojok kanan atas). Geometri diukur dari mockup user (piksel aset 3x, relatif ke
    // pojok kiri-atas blok, blok menempel di pojok KANAN atas viewport): kotak 126x45 di (2,2), ikon di (10,9), angka mulai x=69, y=13.
    static final int UB_X = 2, UB_Y = 2, UI_X = 10, UI_Y = 9, UD_X = 69, UD_Y = 13, UB_W = 126, UB_H = 45;   // UB_W/UB_H = ukuran unit_box.png

    /** Angka terakhir yang digambar unitBox0; unitBoxRect(dst) memakainya supaya
     *  geometri DG selalu mengikuti kotak yang sedang tampil. */
    private static volatile int lastUnitN;

    /** Kotak ikon unit kuning/emas kanan atas dalam koordinat layar untuk dst ini.
     *  Satu-satunya rumus posisinya: unitBox0 menggambar di sini dan tombol DG
     *  (GameView.dbgBtnRect) menempel tepat di bawahnya, jadi keduanya selalu
     *  sejajar di lebar window berapa pun (Show/Hide Camera Cutout).
     *  Angka 100 (3 digit lebar) memanjangkan kotak ke kiri (UnitBoxGeom.extra);
     *  tepi kanan/bawah tidak berubah, jadi DG tidak bergeser. Di bawah 100
     *  ukurannya persis seperti biasa. */
    static android.graphics.RectF unitBoxRect(Rect dst) { return unitBoxRect(dst, lastUnitN); }
    static android.graphics.RectF unitBoxRect(Rect dst, int n) {
        float k = scale(dst) * javax.microedition.lcdui.Bridge.HUD_TOP_ZOOM;
        int bw = UnitBoxGeom.boxW(n);
        float ox = dst.right - (bw + 2 * UB_X) * k, oy = dst.top;
        return new android.graphics.RectF(ox + UB_X * k, oy + UB_Y * k,
                ox + (UB_X + bw) * k, oy + (UB_Y + UB_H) * k);
    }
    static final int UNIT_INK = 0xFFFFD52B;
    // segmen a,b,c,d,e,f,g (bit0..6) per digit
    private static final int[] SEG = { 0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F };
    private final Paint unitInk = new Paint();

    /** Kotak jumlah unit terseleksi; selalu digambar di mode peta, 0 bila tidak ada unit terseleksi. */
    void unitBox(Canvas c, Rect dst, int n) { unitBox(c, dst, n, false); }
    private static final android.graphics.ColorMatrixColorFilter UB_DIM = new android.graphics.ColorMatrixColorFilter(new float[] {
        GameView.HUD_DIM, 0, 0, 0, 0,  0, GameView.HUD_DIM, 0, 0, 0,  0, 0, GameView.HUD_DIM, 0, 0,  0, 0, 0, 1, 0 });
    /** dim = true: Pause / Peta Besar (dunia dan HUD atas digelapkan, kotak unit ikut). */
    void unitBox(Canvas c, Rect dst, int n, boolean dim) {
        if (dim) bmp.setColorFilter(UB_DIM);
        try { unitBox0(c, dst, n); } finally { if (dim) bmp.setColorFilter(null); }
    }
    private void unitBox0(Canvas c, Rect dst, int n) {
        if (n < 0) n = 0;
        if (n > 999) n = 999;   // T7: limit 100 per sisi -> 3 digit
        lastUnitN = n;
        ensure();
        bmp.setFilterBitmap(smooth());
        float k = scale(dst) * javax.microedition.lcdui.Bridge.HUD_TOP_ZOOM;   // sama dengan HUD atas (135%), jangkar pojok kanan-atas
        int extra = UnitBoxGeom.extra(n);   // 100 -> kotak memanjang 15 px aset ke kiri; <100 -> 0, persis biasa
        float ox = dst.right - (UB_W + extra + 2 * UB_X) * k, oy = dst.top;
        if (unitBoxBmp != null) {
            Bitmap bb = S(unitBoxBmp);
            if (extra == 0) { r.set(unitBoxRect(dst, n)); c.drawBitmap(bb, null, r, bmp); }
            else {   // 3-slice: tutup kiri/kanan utuh, tengah (isi datar) yang memanjang; bingkai tidak melar
                int bw = bb.getWidth(), bh = bb.getHeight();
                int cap = Math.max(1, bw * UnitBoxGeom.CAP / UB_W);
                float capK = UnitBoxGeom.CAP * k, midW = (UB_W + extra - 2 * UnitBoxGeom.CAP) * k;
                float bx = ox + UB_X * k, by = oy + UB_Y * k, bhK = UB_H * k;
                srcR.set(0, 0, cap, bh);            r.set(bx, by, bx + capK, by + bhK);                        c.drawBitmap(bb, srcR, r, bmp);
                srcR.set(cap, 0, bw - cap, bh);     r.set(bx + capK, by, bx + capK + midW, by + bhK);          c.drawBitmap(bb, srcR, r, bmp);
                srcR.set(bw - cap, 0, bw, bh);      r.set(bx + capK + midW, by, bx + capK + midW + capK, by + bhK); c.drawBitmap(bb, srcR, r, bmp);
            }
        }
        if (unitIconBmp != null) { r.set(ox + UI_X * k, oy + UI_Y * k, ox + (UI_X + unitIconBmp.getWidth()) * k, oy + (UI_Y + unitIconBmp.getHeight()) * k); c.drawBitmap(S(unitIconBmp), null, r, bmp); }
        String s = Integer.toString(n);
        // angka memakai font game asli: glyph dari sheet unit_font.png (koordinat dari number_font.txt), 1 px game = 3 px aset
        if (unitFontBmp == null) return;
        final int px = 3;                                   // skala 1 px game -> 3 px aset (sama dengan HUD lain)
        int x = UnitBoxGeom.digitsX(n);                     // tetap 69: blok memanjang ke kiri, ikon+angka geser bersama
        int tw3 = UnitBoxGeom.digitsW(n);
        for (int i = 0; i < s.length(); i++) {
            int d = s.charAt(i) - '0';
            int sx = GLYPH_X[d], sw = GLYPH_W[d];
            float l = ox + x * k, t = oy + UD_Y * k;
            r.set(Math.round(l), Math.round(t), Math.round(l + sw * px * k), Math.round(t + GLYPH_H * px * k));
            if (smooth()) {   // glyph halus: salinan 2x nearest + bantalan transparan 1 px game (tanpa bocor antar glyph), tepi dihaluskan bilinear
                Bitmap gb = glyphSoft(d);
                if (gb != null) {
                    float pad = px * k;
                    r.set(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad);
                    c.drawBitmap(gb, null, r, bmp);
                    x += (sw + 1) * px;
                    continue;
                }
            }
            srcR.set(sx, GLYPH_Y, sx + sw, GLYPH_Y + GLYPH_H);
            c.drawBitmap(unitFontBmp, srcR, r, bmp);
            x += (sw + 1) * px;                             // jarak 1 px game antar glyph
        }
    }

    // glyph digit 0-9 pada unit_font.png (dari number_font.txt): X, W; tinggi 7, Y 24
    private static final int[] GLYPH_X = { 0, 7, 11, 18, 25, 32, 39, 46, 52, 59 };
    private static final int[] GLYPH_W = { 7, 4, 7, 7, 7, 7, 7, 6, 7, 7 };
    private static final int GLYPH_Y = 24, GLYPH_H = 7;
    private final Rect srcR = new Rect();
    private final Path digitPath = new Path();
    private final Bitmap[] glyphSoft = new Bitmap[10];
    /** Glyph digit d dari unit_font.png: nearest SOFT_UP x, bantalan transparan 1 px sheet di semua sisi. */
    private Bitmap glyphSoft(int d) {
        if (d < 0 || d > 9 || unitFontBmp == null) return null;
        if (glyphSoft[d] == null) {
            final int U = SOFT_UP, sw = GLYPH_W[d], sx = GLYPH_X[d], bw = (sw + 2) * U, bh = (GLYPH_H + 2) * U;
            int[] px = new int[sw * GLYPH_H], out = new int[bw * bh];
            unitFontBmp.getPixels(px, 0, sw, sx, GLYPH_Y, sw, GLYPH_H);
            for (int y = 0; y < GLYPH_H * U; y++) for (int x = 0; x < sw * U; x++) out[(y + U) * bw + x + U] = px[(y / U) * sw + x / U];
            glyphSoft[d] = Bitmap.createBitmap(out, bw, bh, Bitmap.Config.ARGB_8888);
        }
        return glyphSoft[d];
    }

    // ---- Angka kotak grup (1/3/7/9): glyph bergaya font asli game (7 baris, 2 px garis tegak), digambar dari topeng piksel sendiri.
    // Topeng dikutip dari baris lilac unit_font.png; glyph 1 dan 3 DIKOREKSI: 1 = bendera kiri + kaki simetris (tanpa kaki lebih panjang ke kanan),
    // 3 = batang tengah penuh selebar glyph (tidak menyatu / hilang di sebelah angka lain).
    private static final String[][] GRP = {
        { "#######", "##...##", "##...##", "##...##", "##...##", "##...##", "#######" },   // 0
        { "###.", ".##.", ".##.", ".##.", ".##.", ".##.", "####" },                           // 1 (kaki simetris kiri-kanan 1 sel)
        { "#######", ".....##", ".....##", "#######", "##.....", "##.....", "#######" },   // 2
        { "#######", ".....##", ".....##", "#######", ".....##", ".....##", "#######" },   // 3 (dikoreksi)
        { "##...##", "##...##", "##...##", "#######", ".....##", ".....##", ".....##" },   // 4
        { "#######", "##.....", "##.....", "#######", ".....##", ".....##", "#######" },   // 5
        { "#######", "##.....", "##.....", "#######", "##...##", "##...##", "#######" },   // 6
        { "######", "....##", "....##", "....##", "....##", "....##", "....##" },          // 7
        { "#######", "##...##", "##...##", "#######", "##...##", "##...##", "#######" },   // 8
        { "#######", "##...##", "##...##", "#######", ".....##", ".....##", "#######" },   // 9
    };
    private static final int GRP_H = 7, GRP_INK = 0xFFD7C3FF;
    private final Bitmap[] grpRaw = new Bitmap[10], grpSoftB = new Bitmap[10];

    /** Bitmap glyph digit d: soft = nearest SOFT_UP x + bantalan transparan 1 px sheet (tepi dihaluskan bilinear saat digambar); tidak soft = 1 piksel sheet = 1 px bitmap. */
    private Bitmap grp(int d, boolean soft) {
        final String[] m = GRP[d];
        final int w = m[0].length();
        if (!soft) {
            if (grpRaw[d] == null) {
                int[] px = new int[w * GRP_H];
                for (int y = 0; y < GRP_H; y++) for (int x = 0; x < w; x++) if (m[y].charAt(x) == '#') px[y * w + x] = GRP_INK;
                grpRaw[d] = Bitmap.createBitmap(px, w, GRP_H, Bitmap.Config.ARGB_8888);
            }
            return grpRaw[d];
        }
        if (grpSoftB[d] == null) {
            final int U = SOFT_UP, bw = (w + 2) * U, bh = (GRP_H + 2) * U;
            int[] out = new int[bw * bh];
            for (int y = 0; y < GRP_H * U; y++) for (int x = 0; x < w * U; x++) if (m[y / U].charAt(x / U) == '#') out[(y + U) * bw + x + U] = GRP_INK;
            grpSoftB[d] = Bitmap.createBitmap(out, bw, bh, Bitmap.Config.ARGB_8888);
        }
        return grpSoftB[d];
    }

    private void digits(Canvas c, Rect dst, float k, int n, int boxX, boolean right) {
        if (n < 0) n = 0;
        if (n > 999) n = 999;   // T7: 3 digit muat di kotak grup (80 < 117)
        String s = Integer.toString(n);
        final boolean sm = smooth();
        bmp.setFilterBitmap(sm);
        // 1 piksel sheet = 4 px aset (tinggi 7 -> 28, setara angka bar atas 135%). Tajam: sel dibulatkan ke piksel layar (semua garis sama tebal); smooth: pecahan.
        final float cell = sm ? 4 * k : Math.max(1, Math.round(4 * k));
        float tw = 0;
        for (int i = 0; i < s.length(); i++) tw += GRP[s.charAt(i) - '0'][0].length() * cell + (i > 0 ? cell : 0);   // jarak 1 sel antar glyph
        float x = dst.left + (boxX + BOX_W / 2f + (right ? sh : 0)) * k - tw / 2f;
        float y = dst.bottom - BOX_H / 2f * k - GRP_H * cell / 2f;
        if (!sm) { x = Math.round(x); y = Math.round(y); }
        for (int i = 0; i < s.length(); i++) {
            int d = s.charAt(i) - '0';
            float w = GRP[d][0].length() * cell;
            if (sm) {
                r.set(x - cell, y - cell, x + w + cell, y + GRP_H * cell + cell);   // bantalan 1 sel
                c.drawBitmap(grp(d, true), null, r, bmp);
            } else {
                r.set(x, y, x + w, y + GRP_H * cell);
                c.drawBitmap(grp(d, false), null, r, bmp);
            }
            x += w + cell;
        }
    }
}
