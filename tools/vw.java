// Item menu OPTIONS: 100 = VIEW SMOOTH/SHARP, 101 = BRIGHT n (nilai di Bridge, dibaca GameView), 102 = MANUAL/AUTO SIEGE (zs), 103 = LANGUAGE/BAHASA (lg, di bawah GRAPHICS). Pola sama dengan cht.
import javax.microedition.lcdui.Bridge;

public class vw {
    /** e.a(B)V: id 100/101 ikut cabang item 126 (ADVANCED SFX). */
    public static int m(int id) { return (id >= 100 && id <= 103) ? 126 : id; }

    /** e.zC(I)I (nilai baris OPTIONS): baris 4..6 dan 8 (item baru) bernilai 0 seperti ADVANCED SFX; baris 7 (GRAPHICS) tetap a.Z. */
    public static int r(int row) { return ((row >= 4 && row <= 6) || row == 8) ? 3 : row; }

    /** Pengganti sfx.op() di e.a(B)V. */
    public static void go(int id) {
        if (id == 103) lg.go(); else if (id == 102) zs.toggle(); else if (id == 100 || id == 101) Bridge.optGo(id); else sfx.op();
    }

    /** Pengganti d.a(IIII)V (gambar nama item) di e.dm. */
    public static void dmv(d dd, int x, int y, int w, int id) {
        if (id == 103) dd.a(x, y, w, lg.name(), -1); else if (id == 102) dd.a(x, y, w, zs.name(), -1); else if (id == 100 || id == 101) dd.a(x, y, w, lg.opt(Bridge.optName(id)), -1); else dd.a(x, y, w, id);
    }
}
