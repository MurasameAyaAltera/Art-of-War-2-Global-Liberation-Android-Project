package com.aowmod.gl.android;
public class HudGeomTest {
    // hit-test LAMA (Touch.hudHit/hudStrip sebelum Tahap 4), disalin apa adanya
    static int oldHit(int x, int y, int viewH) {
        int xa = x * 3 + 1, d = viewH * 3 - (y * 3 + 1);
        if (xa < 100 && d <= 86) return 4;
        if (xa >= 620 && d <= 86) return 5;
        int last = 133 + 114 * 3 + 117;
        if (d <= 75 && xa >= 133 && xa < last) return Math.min(3, (xa - 133) / 114);
        return -1;
    }
    static boolean oldStrip(int x, int y, int viewH) { return oldHit(x, y, viewH) >= 0 || (viewH * 3 - (y * 3 + 1)) <= 75; }
    static int fail = 0;
    static void check(boolean ok, String m) { if (!ok) { fail++; System.out.println("GAGAL: " + m); } }
    public static void main(String[] a) {
        // 1) portrait (lebar 240): identik dengan hit-test lama untuk semua piksel, beberapa tinggi viewport
        for (int vh : new int[] { 320, 400, 520 })
            for (int x = 0; x < 240; x++) for (int y = 0; y < vh; y++) {
                check(HudGeom.hit(x, y, 240, vh) == oldHit(x, y, vh), "hit portrait " + x + "," + y + " vh=" + vh);
                check(HudGeom.strip(x, y, 240, vh) == oldStrip(x, y, vh), "strip portrait " + x + "," + y);
            }
        // 2) landscape: separuh kiri identik dengan lama (x sama), separuh kanan = lama pada x - (gw-240)
        for (int gw : new int[] { 330, 450, 540, 690, 720 }) {
            int vh = 320, left = 0, right = 0, gap = 0;
            for (int x = 0; x < gw; x++) for (int y = 0; y < vh; y++) {
                int h = HudGeom.hit(x, y, gw, vh);
                boolean inLeft = x * 3 + 1 < HudGeom.SPLIT, inRight = x * 3 + 1 >= HudGeom.SPLIT + HudGeom.shiftR(gw);
                if (inLeft) { check(h == oldHit(x, y, vh), "kiri gw=" + gw + " " + x + "," + y); left++; }
                else if (inRight) { check(h == oldHit(x - (gw - 240), y, vh), "kanan gw=" + gw + " " + x + "," + y); right++; }
                else { check(h == -1 && !HudGeom.strip(x, y, gw, vh), "celah gw=" + gw + " " + x + "," + y); gap++; }
            }
            // tombol penting ada di tempat yang diharapkan
            check(HudGeom.hit(2, 315, gw, vh) == 4, "soft kiri gw=" + gw);
            check(HudGeom.hit(gw - 3, 315, gw, vh) == 5, "soft kanan gw=" + gw);
            check(HudGeom.hit(gw - 1, 315, gw, vh) == 5, "soft kanan tepi gw=" + gw);
            // kotak 1/3 di kiri, 7/9 di kanan (tinggi kotak = 25 px game; y=300 masih di dalam)
            check(HudGeom.hit(55, 300, gw, vh) == 0, "kotak 0 gw=" + gw);
            check(HudGeom.hit(100, 300, gw, vh) == 1, "kotak 1 gw=" + gw);
            check(HudGeom.hit(gw - 100, 300, gw, vh) == 2, "kotak 2 gw=" + gw);
            check(HudGeom.hit(gw - 55, 300, gw, vh) == 3, "kotak 3 gw=" + gw);
            if (gw >= 540) check(!HudGeom.strip(gw / 2, 310, gw, vh), "tengah bawah milik peta gw=" + gw);
            System.out.println("gw=" + gw + " kiri=" + left + " kanan=" + right + " celah=" + gap + " shift=" + HudGeom.shiftR(gw));
        }
        // 3) lebar dari rect tampil
        check(HudGeom.gameWidth(1080, 1080, 320) == 320, "gameWidth persegi");
        check(HudGeom.gameWidth(2400, 1080, 320) == 711, "gameWidth 2400x1080 -> " + HudGeom.gameWidth(2400, 1080, 320));
        check(HudGeom.gameWidth(720, 960, 320) == 240, "gameWidth portrait");
        check(HudGeom.shiftR(HudGeom.gameWidth(720, 960, 320)) == 0, "shift portrait 0");
        System.out.println(fail == 0 ? "SEMUA LULUS" : fail + " GAGAL");
    }
}
