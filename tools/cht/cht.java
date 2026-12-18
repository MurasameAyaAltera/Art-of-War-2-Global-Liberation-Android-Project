// Layar CHEAT (menu Pause, di bawah STATUS MODIFIER). Meniru pola sted/sfx: flag open, ky(I)Z (tombol), pt(Graphics,Canvas) (gambar).
// Aksi cheat memakai logika bawaan game: e.h() dengan gv=4 dan a.fZ=tombol (3797 lalu 1/3/7/9/0).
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
    public static String nm(int id) { return id == 81 ? "CHEAT" : "STATUS MODIFIER"; }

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

    static void apply(int i) {
        try {
            e g = game();
            if (g == null || g.h == null) { msg = "NOT IN MISSION"; return; }
            g.gv = 4;                 // seolah 3,7,9,7 sudah ditekan
            g.h.fZ = (byte) KEYS[i];  // tombol cheat: 1/3/7/9/0
            g.h();                    // logika cheat bawaan game (juga membersihkan fZ)
            if (i == 2) msg = "5000 MONEY ADDED";
            else if (i == 3) msg = "CLOSE MENU TO WIN";
            else msg = null;
        } catch (Throwable t) { msg = "CHEAT FAILED"; }
    }

    static e game() {
        Canvas c = sfx.cv;
        return c instanceof a ? ((a) c).A : null;
    }

    static String onoff(boolean b) { return b ? "ON" : "OFF"; }

    static String label(int i) {
        a c = null;
        try { e g = game(); if (g != null) c = g.h; } catch (Throwable t) { }
        switch (i) {
            case 0: return "GOD MODE: " + onoff(c != null && c.s);
            case 1: return "OPEN MAP: " + onoff(c != null && c.t);
            case 2: return "5000 MONEY";
            case 3: return "INSTANT WIN";
            default: return "COOLDOWN: " + onoff(c != null && c.zR);
        }
    }

    static void pt(Graphics g, Canvas cv) {
        if (!open) return;
        a ca = (a) cv;
        int W = cv.getWidth(), H = cv.getHeight();
        int rh = 14;
        int pw = W - 40; if (pw > 200) pw = 200;
        int ph = 21 + N * rh + 28;
        int x0 = (W - pw) / 2;
        int y0 = (H - ph) / 2;   // dipusatkan vertikal (sebelumnya +15; sfx/sted dipatch CenterDlgPatch)
        if (y0 + ph > H) y0 = H - ph;
        if (y0 < 0) y0 = 0;
        g.setClip(0, 0, W, H);
        g.setColor(1968176);  g.fillRect(x0, y0, pw, ph);
        g.setColor(8011716);  g.drawRect(x0, y0, pw - 1, ph - 1);
        g.setColor(4924552);  g.drawRect(x0 + 2, y0 + 2, pw - 5, ph - 5);
        g.fillRect(x0 + 8, y0 + 18, pw - 16, 1);
        sted.txt(ca, g, W / 2, y0 + 7, 1, "CHEAT");
        int y = y0 + 21;
        for (int i = 0; i < N; i++) {
            if (i == sel) {
                g.setClip(0, 0, W, H);
                g.setColor(4924552);  g.fillRect(x0 + 6, y, pw - 12, rh - 1);
                g.setColor(14269439); g.drawRect(x0 + 6, y, pw - 13, rh - 2);
            }
            sted.txt(ca, g, W / 2, y + 3, 1, label(i));
            y += rh;
        }
        g.setClip(0, 0, W, H);
        g.setColor(4924552);  g.fillRect(x0 + 8, y + 2, pw - 16, 1);
        sted.txt(ca, g, W / 2, y + 7, 1, msg != null ? msg : "OK: APPLY");
    }
}
