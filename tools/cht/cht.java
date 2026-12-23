// Layar CHEAT (menu Pause, di bawah STATUS MODIFIER). Meniru pola sted/sfx: flag open, ky(I)Z (tombol), pt(Graphics,Canvas) (gambar).
// Aksi cheat memakai logika bawaan game: e.h() dengan gv=4 dan a.fZ=tombol (3797 lalu 1/3/7/9/0).
// Panel diperbesar 1,5x di viewport lebar (2026-12-24, jar s6t): lebar maks 200 -> 300, baris 14 -> 21,
// teks glyph diskalakan 1,5x lewat Bridge.textZoom (Graphics host/sim). Viewport sempit (<480) ukuran lama.
// String dibungkus lg.t eksplisit di sumber (dulu LangPatch membungkus LDC; jangan jalankan LangPatch ke cht lagi).
import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;

public class cht {
    static boolean open;
    static int sel;
    static String msg;

    static final int N = 5;
    static final int[] KEYS = { 1, 3, 7, 9, 0 };

    /** Pengganti GETSTATIC sted.open di e.a(Z)V dan e.f()V. */
    public static boolean so() { return sted.open || open || lg.open; }

    /** Nama item menu Pause (dipanggil e.dm): 80 = STATUS MODIFIER, 81 = CHEAT. */
    public static String nm(int id) { return id == 81 ? lg.t("CHEAT") : lg.t("STATUS MODIFIER"); }

    /** Pengganti sted.op() di e.a(B)V. */
    public static void go(int id) {
        if (id == 81) { sel = 0; msg = null; open = true; repaint(); }
        else sted.op();
    }

    /** Pengganti sted.ky(I)Z di rmn.ky(I)Z. */
    public static boolean ky2(int k) { return lg.ky(k) || ky(k) || sted.ky(k); }

    /** Pengganti sted.pt(...) di rmn.pt(...). */
    public static void pt2(Graphics g, Canvas c) { pt(g, c); sted.pt(g, c); lg.pt(g, c); }

    static void repaint() { if (sfx.cv != null) sfx.cv.repaint(); }

    static boolean ky(int k) {
        if (!open) return false;
        if (k == 2) { sel = (sel + N - 1) % N; msg = null; }
        else if (k == 8) { sel = (sel + 1) % N; msg = null; }
        else if (k == 5 || k == 10) apply(sel);
        else if (k == 11) { open = false; msg = null; }
        repaint();
        return true;
    }

    // ---- geometri panel (satu sumber untuk gambar pt dan tap baris) ----
    static boolean big(int W) { return W >= 480; }              // viewport landscape lebar: panel 1,5x
    static int rh(int W) { return big(W) ? 21 : 14; }           // tinggi baris item
    static int pw(int W) { int p = W - 40; int cap = big(W) ? 300 : 200; return p > cap ? cap : p; }
    static int head(int W) { return big(W) ? 32 : 21; }         // judul + garis atas
    static int foot(int W) { return big(W) ? 42 : 28; }         // garis bawah + OK: APPLY
    static int ph(int W) { return head(W) + N * rh(W) + foot(W); }
    static int x0(int W) { return (W - pw(W)) / 2; }
    static int y0(int W, int H) {
        int y = (H - ph(W)) / 2;
        if (y + ph(W) > H) y = H - ph(W);
        return y < 0 ? 0 : y;
    }
    /** Baris item di titik (x,y) koordinat buffer, -1 bila di luar daftar item. */
    static int rowAt(int x, int y, int W, int H) {
        if (x < x0(W) || x >= x0(W) + pw(W)) return -1;
        int r = (y - (y0(W, H) + head(W))) / rh(W);
        return r >= 0 && r < N && y >= y0(W, H) + head(W) ? r : -1;
    }

    /** Tap layar (dipanggil host Touch lewat Bridge.postGame, thread game): tap baris = pilih + terapkan baris itu;
     *  tap di luar daftar = terapkan pilihan sekarang (perilaku tap lama). */
    public static void tap(int x, int y, int W, int H) {
        if (!open) return;
        int r = rowAt(x, y, W, H);
        if (r >= 0) sel = r;
        apply(sel);
        repaint();
    }

    static void apply(int i) {
        try {
            e g = game();
            if (g == null || g.h == null) { msg = lg.t("NOT IN MISSION"); return; }
            g.gv = 4;                 // seolah 3,7,9,7 sudah ditekan
            g.h.fZ = (byte) KEYS[i];  // tombol cheat: 1/3/7/9/0
            g.h();                    // logika cheat bawaan game (juga membersihkan fZ)
            if (i == 2) msg = lg.t("5000 MONEY ADDED");
            else if (i == 3) msg = lg.t("CLOSE MENU TO WIN");
            else msg = null;
        } catch (Throwable t) { msg = lg.t("CHEAT FAILED"); }
    }

    static e game() {
        Canvas c = sfx.cv;
        return c instanceof a ? ((a) c).A : null;
    }

    static String onoff(boolean b) { return b ? lg.t("ON") : lg.t("OFF"); }

    static String label(int i) {
        a c = null;
        try { e g = game(); if (g != null) c = g.h; } catch (Throwable t) { }
        switch (i) {
            case 0: return lg.t("GOD MODE: ") + onoff(c != null && c.s);
            case 1: return lg.t("OPEN MAP: ") + onoff(c != null && c.t);
            case 2: return lg.t("5000 MONEY");
            case 3: return lg.t("INSTANT WIN");
            default: return lg.t("COOLDOWN: ") + onoff(c != null && c.zR);
        }
    }

    /** Satu baris teks tengah; di panel besar glyph diskalakan 1,5x terhadap tengah baris. */
    static void txt(a ca, Graphics g, int W, int y, String s) {
        if (big(W)) Bridge.textZoom(W / 2, y + 4, 1.5f);
        try { sted.txt(ca, g, W / 2, y, 1, s); }
        finally { if (big(W)) Bridge.textZoomOff(); }
    }

    static void pt(Graphics g, Canvas cv) {
        if (!open) return;
        a ca = (a) cv;
        int W = cv.getWidth(), H = cv.getHeight();
        int rh = rh(W), pw = pw(W), ph = ph(W);
        int x0 = x0(W), y0 = y0(W, H);
        int pad = big(W) ? 12 : 8;    // margin dalam panel (garis pemisah)
        g.setClip(0, 0, W, H);
        g.setColor(1968176);  g.fillRect(x0, y0, pw, ph);
        g.setColor(8011716);  g.drawRect(x0, y0, pw - 1, ph - 1);
        g.setColor(4924552);  g.drawRect(x0 + 2, y0 + 2, pw - 5, ph - 5);
        g.fillRect(x0 + pad, y0 + head(W) - (big(W) ? 5 : 3), pw - 2 * pad, 1);
        txt(ca, g, W, y0 + (big(W) ? 11 : 7), lg.t("CHEAT"));
        int y = y0 + head(W);
        for (int i = 0; i < N; i++) {
            if (i == sel) {
                g.setClip(0, 0, W, H);
                g.setColor(4924552);  g.fillRect(x0 + (big(W) ? 9 : 6), y, pw - (big(W) ? 18 : 12), rh - 1);
                g.setColor(14269439); g.drawRect(x0 + (big(W) ? 9 : 6), y, pw - (big(W) ? 19 : 13), rh - 2);
            }
            txt(ca, g, W, y + (big(W) ? 7 : 3), label(i));
            y += rh;
        }
        g.setClip(0, 0, W, H);
        g.setColor(4924552);  g.fillRect(x0 + pad, y + (big(W) ? 4 : 2), pw - 2 * pad, 1);
        txt(ca, g, W, y + (big(W) ? 14 : 7), msg != null ? msg : lg.t("OK: APPLY"));
    }
}
