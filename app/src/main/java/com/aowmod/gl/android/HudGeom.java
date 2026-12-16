package com.aowmod.gl.android;

/**
 * Geometri HUD bawah (tanpa dependensi Android, supaya bisa diuji dengan javac biasa).
 *
 * Aset HUD dibuat pada skala 3x untuk lebar 240 px game (720 px aset). Di landscape (lebar game > 240) HUD dibelah di
 * SPLIT: separuh kiri (soft kiri, bingkai kiri, kotak 1 dan 3) menempel di tepi kiri viewport, separuh kanan (kotak 7 dan 9,
 * bingkai kanan, soft kanan) menempel di tepi kanan; bagian tengah dibiarkan kosong untuk peta. Pada lebar 240 pergeseran = 0,
 * jadi hasilnya identik dengan HUD portrait lama.
 */
final class HudGeom {
    static final int ASSET = 3, HUD_W = 720;
    static final int SOFT_W = 100, SOFT_H = 86, BOX_W = 117, BOX_H = 75;
    static final int SOFT_L_X = 0, SOFT_R_X = 620;
    static final int BOX_X0 = 133, BOX_STEP = 114, BOX_N = 4;
    /** Batas separuh kiri/kanan (piksel aset): kotak 0 dan 1 di kiri (x < 361), kotak 2 dan 3 di kanan (mulai 361). */
    static final int SPLIT = 361;

    private HudGeom() { }

    /** Pergeseran separuh kanan (piksel aset) untuk viewport selebar gameW piksel game; 0 pada lebar 240 atau kurang. */
    static int shiftR(int gameW) { return Math.max(0, gameW * ASSET - HUD_W); }

    /** Lebar viewport (piksel game) dari rect tampil: dst.width / skala; dipakai HudOverlay untuk membedakan peta lebar dan layar 240 yang di-letterbox. */
    static int gameWidth(int dstW, int dstH, int viewH) { return dstH <= 0 ? 240 : Math.round(dstW * (float) viewH / dstH); }

    /** Koordinat x aset "portrait" (0..720) untuk x aset layar xa pada viewport selebar gameW; -1 bila di celah tengah. */
    static int localX(int xa, int gameW) {
        int off = shiftR(gameW);
        if (xa < SPLIT) return xa;
        if (xa >= SPLIT + off) return xa - off;
        return -1;
    }

    /** Dasar viewport ke titik game y dalam piksel aset (memakai tengah piksel). */
    static int bottomDist(int y, int viewH) { return viewH * ASSET - (y * ASSET + 1); }

    /** Tombol HUD di titik game (x,y): 0..3 kotak slot, 4 soft kiri, 5 soft kanan, -1 bukan tombol. */
    static int hit(int x, int y, int gameW, int viewH) {
        int ax = localX(x * ASSET + 1, gameW), d = bottomDist(y, viewH);
        if (ax < 0) return -1;
        if (ax < SOFT_W && d <= SOFT_H) return 4;
        if (ax >= SOFT_R_X && d <= SOFT_H) return 5;
        int last = BOX_X0 + BOX_STEP * (BOX_N - 1) + BOX_W;
        if (d <= BOX_H && ax >= BOX_X0 && ax < last) return Math.min(BOX_N - 1, (ax - BOX_X0) / BOX_STEP);
        return -1;
    }

    /** Sentuhan yang ditelan HUD: tombol, ditambah jalur setinggi kotak di bawah SISI kiri/kanan (celah tengah landscape diteruskan ke peta). */
    static boolean strip(int x, int y, int gameW, int viewH) {
        if (hit(x, y, gameW, viewH) >= 0) return true;
        return bottomDist(y, viewH) <= BOX_H && localX(x * ASSET + 1, gameW) >= 0;
    }

    // ---- Layout landscape 4+4 (mode peta): 4 kotak grup di kiri (grup 1/3/7/9), 4 kotak menu di kanan (perintah unit / menu bangunan).
    // Kotak kanan = cermin kotak kiri terhadap lebar HUD 720: x = 720 - 133 - 117 - 121*(3-j) = 107 + 121*j (piksel aset "portrait", digeser shiftR).
    static final int STEP4 = 121;   // jarak antar kotak layout 4+4 (117 lebar + 4 celah, piksel aset)
    static final int RBOX_X0 = 107;
    /** Indeks tombol layout 4+4: 0..3 kotak grup kiri, 4 soft kiri, 5 soft kanan, 6..9 kotak menu kanan. */
    static final int RIGHT0 = 6;
    /** Peta Besar layout 4+4: zoom minus / plus di kotak kanan nomor ini (0..3 dari kiri; dipilih user: kotak kanan ke-2 dan ke-3). Ubah di sini bila ingin posisi lain. */
    static final int BIG_MINUS = 1, BIG_PLUS = 2;
    /** Kotak kiri berakhir di 613 dan kotak kanan mulai di 107 + shift: butuh shift >= 520 (lebar viewport >= 414 px game) supaya tidak bertumpuk. */
    static final int MIN_SHIFT_4 = 520;
    static final int LEFT_END_4 = 620, RIGHT_START_4 = 100;   // batas jalur tertelan: kiri x < 620, kanan x' >= 100 (x' = x - shift)

    /** true bila viewport selebar gameW piksel game cukup lebar untuk layout 4+4. */
    static boolean wide4(int gameW) { return shiftR(gameW) >= MIN_SHIFT_4; }

    /** Tombol layout 4+4 di titik game (x,y): 0..3 kotak grup, 4 soft kiri, 5 soft kanan, 6..9 kotak menu kanan, -1 bukan tombol. Hanya untuk wide4(gameW). */
    static int hit4(int x, int y, int gameW, int viewH) {
        int xa = x * ASSET + 1, d = bottomDist(y, viewH), off = shiftR(gameW);
        if (xa < LEFT_END_4) {
            if (xa < SOFT_W && d <= SOFT_H) return 4;
            int last = BOX_X0 + STEP4 * (BOX_N - 1) + BOX_W;
            if (d <= BOX_H && xa >= BOX_X0 && xa < last) return Math.min(BOX_N - 1, (xa - BOX_X0) / STEP4);
            return -1;
        }
        int xr = xa - off;
        if (xr < RIGHT_START_4) return -1;
        if (xr >= SOFT_R_X && d <= SOFT_H) return 5;
        int last = RBOX_X0 + STEP4 * (BOX_N - 1) + BOX_W;
        if (d <= BOX_H && xr >= RBOX_X0 && xr < last) return RIGHT0 + Math.min(BOX_N - 1, (xr - RBOX_X0) / STEP4);
        return -1;
    }

    /** Sentuhan yang ditelan HUD layout 4+4: tombol + jalur setinggi kotak di bawah sisi kiri (x < 620) dan sisi kanan (x' >= 100); celah tengah milik peta. */
    static boolean strip4(int x, int y, int gameW, int viewH) {
        if (hit4(x, y, gameW, viewH) >= 0) return true;
        if (bottomDist(y, viewH) > BOX_H) return false;
        int xa = x * ASSET + 1;
        return xa < LEFT_END_4 || xa - shiftR(gameW) >= RIGHT_START_4;
    }
}
