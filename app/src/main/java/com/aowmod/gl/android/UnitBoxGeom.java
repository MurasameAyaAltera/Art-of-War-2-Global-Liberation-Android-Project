package com.aowmod.gl.android;

/** Geometri murni kotak jumlah unit terseleksi (pojok kanan atas), piksel aset 3x.
 *  Dipisah dari HudOverlay supaya bisa dites di desktop tanpa Android.
 *
 *  Kotak biasa 126x45: ikon di x=10 (lebar 51, berakhir 61), angka mulai x=69,
 *  lebar angka 2 digit terlebar "99" = 45, berakhir 114, margin kanan 14 dari tepi kotak (kotak mulai x=2).
 *  Angka 3 digit yang lebih lebar dari 45 (mis. 100 = 60) membuat kotak
 *  memanjang ke KIRI sebesar kelebihannya (100 -> +15, lebar 141): ikon ikut
 *  geser kiri, angka tetap berakhir dengan margin kanan 14 dan jarak ikon-angka
 *  sama seperti 2 digit. Di bawah 100 kelebihan selalu 0, ukuran persis biasa.
 *  Tepi kanan dan bawah kotak tidak berubah, jadi tombol DG di bawahnya tetap. */
final class UnitBoxGeom {
    private UnitBoxGeom() { }

    static final int BOX_W = 126, BOX_H = 45;
    static final int ICON_X = 10, ICON_W = 51;
    static final int DIGITS_X = 69, DIGITS_W2 = 45;   // lebar angka 2 digit terlebar
    static final int CAP = 12;                          // lebar tutup kiri/kanan gambar 3-slice
    // lebar glyph digit 0-9 pada unit_font.png (px game), sama dengan HudOverlay.GLYPH_W
    private static final int[] GLYPH_W = { 7, 4, 7, 7, 7, 7, 7, 6, 7, 7 };

    /** Lebar angka n dalam piksel aset (glyph x3 + jarak 3 antar glyph). n dijepit 0..999. */
    static int digitsW(int n) {
        if (n < 0) n = 0;
        if (n > 999) n = 999;
        String s = Integer.toString(n);
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += GLYPH_W[s.charAt(i) - '0'] * 3 + (i > 0 ? 3 : 0);
        return w;
    }

    /** Tambahan lebar kotak untuk angka n: 0 di bawah 100, 15 untuk 100. */
    static int extra(int n) { return Math.max(0, digitsW(n) - DIGITS_W2); }

    /** Lebar kotak untuk angka n. */
    static int boxW(int n) { return BOX_W + extra(n); }

    /** X awal angka relatif asal blok (kotak mulai x=2): tetap 69, karena blok
     *  memanjang ke kiri dan ikon+angka bergeser kiri bersama. */
    static int digitsX(int n) { return DIGITS_X; }

    /** Margin kanan angka ke tepi kanan kotak (14 bila angka selebar/lebih lebar dari 2 digit). */
    static int rightMargin(int n) { return 2 + boxW(n) - (digitsX(n) + digitsW(n)); }

    /** Jarak ikon ke angka (selalu 8). */
    static int iconGap(int n) { return digitsX(n) - (ICON_X + ICON_W); }
}
