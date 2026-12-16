// Item menu OPTIONS: 100 = VIEW SMOOTH/SHARP, 101 = BRIGHT n (nilai di Bridge, dibaca GameView). Pola sama dengan cht.
import javax.microedition.lcdui.Bridge;

public class vw {
    /** e.a(B)V: id 100/101 ikut cabang item 126 (ADVANCED SFX). */
    public static int m(int id) { return (id == 100 || id == 101) ? 126 : id; }

    /** e.zC(I)I (nilai baris OPTIONS): baris 4 dan 5 (item baru) bernilai 0 seperti ADVANCED SFX; baris 6 (GRAPHICS) tetap a.Z. */
    public static int r(int row) { return (row == 4 || row == 5) ? 3 : row; }

    /** Pengganti sfx.op() di e.a(B)V. */
    public static void go(int id) {
        if (id == 100 || id == 101) Bridge.optGo(id); else sfx.op();
    }

    /** Pengganti d.a(IIII)V (gambar nama item) di e.dm. */
    public static void dmv(d dd, int x, int y, int w, int id) {
        if (id == 100 || id == 101) dd.a(x, y, w, Bridge.optName(id), -1); else dd.a(x, y, w, id);
    }
}
