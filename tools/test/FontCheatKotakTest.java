import java.lang.reflect.*;

/** Font CHEAT jelas + kotak kuning angka 100 (0.1.19).
 *  Geometri kotak unit (UnitBoxGeom, murni Java) + antrean glyph diperbesar
 *  (Graphics.beginZoomTextFrame/snapshotPopup/zoomTextCount) + geometri panel
 *  CHEAT tidak berubah (cht di jar s6t).
 *  Pakai: javac -cp <host+jar> -d work-fontcheat/testout tools/test/FontCheatKotakTest.java
 *         java  -cp work-fontcheat/testout:<host+jar> FontCheatKotakTest */
public class FontCheatKotakTest {
    static int ok, fail;
    static void ck(String name, boolean cond) {
        if (cond) ok++; else { fail++; System.out.println("GAGAL: " + name); }
    }
    static int geom(String m, int n) throws Exception {
        Class<?> k = Class.forName("com.aowmod.gl.android.UnitBoxGeom");
        Method mm = k.getDeclaredMethod(m, int.class); mm.setAccessible(true);
        return (Integer) mm.invoke(null, n);
    }
    public static void main(String[] args) throws Exception {
        // di bawah 100: ukuran persis biasa, tidak memanjang
        for (int n : new int[]{0, 1, 9, 10, 50, 99}) {
            ck("extra " + n + " = 0", geom("extra", n) == 0);
            ck("boxW " + n + " = 126", geom("boxW", n) == 126);
        }
        ck("digitsW 99 = 45", geom("digitsW", 99) == 45);
        ck("digitsW 9 = 21", geom("digitsW", 9) == 21);
        // 100: memanjang 15 px aset ke kiri, ikon+angka pas dengan margin sama
        ck("digitsW 100 = 60", geom("digitsW", 100) == 60);
        ck("extra 100 = 15", geom("extra", 100) == 15);
        ck("boxW 100 = 141", geom("boxW", 100) == 141);
        // margin kanan + jarak ikon-angka sama untuk semua angka
        for (int n : new int[]{99, 100, 101, 200, 888, 999}) {
            ck("margin kanan " + n + " = 14", geom("rightMargin", n) == 14);
        }
        for (int n : new int[]{0, 9, 99, 100, 101, 111, 200, 888, 999}) {
            ck("jarak ikon " + n + " = 8", geom("iconGap", n) == 8);
            ck("angka muat " + n, geom("digitsX", n) + geom("digitsW", n) <= 2 + geom("boxW", n));
        }
        // >100 tetap muat (888 terlebar), jepit 999
        ck("extra 888 = 24", geom("extra", 888) == 24);
        ck("extra 1000 dijepit 999", geom("extra", 1000) == geom("extra", 999));
        ck("extra negatif = 0", geom("extra", -5) == 0);

        // antrean glyph CHEAT: kosong di awal frame, snapshot memindahkan, frame baru mengosongkan tampil
        Class<?> g = Class.forName("javax.microedition.lcdui.Graphics");
        Method begin = g.getMethod("beginZoomTextFrame");
        Method snap = g.getMethod("snapshotPopup");
        Method count = g.getMethod("zoomTextCount");
        begin.invoke(null); snap.invoke(null);
        ck("antrean glyph kosong sesudah snapshot frame kosong", (Integer) count.invoke(null) == 0);

        // panel CHEAT geometri/tap tidak berubah dari 0.1.18
        Class<?> k = Class.forName("cht");
        Method pw = k.getDeclaredMethod("pw", int.class); pw.setAccessible(true);
        Method ph = k.getDeclaredMethod("ph", int.class); ph.setAccessible(true);
        Method rh = k.getDeclaredMethod("rh", int.class); rh.setAccessible(true);
        ck("panel pw 720 = 300", (Integer) pw.invoke(null, 720) == 300);
        ck("panel pw 660 = 300", (Integer) pw.invoke(null, 660) == 300);
        ck("panel ph = 179", (Integer) ph.invoke(null, 720) == 179);
        ck("panel rh = 21", (Integer) rh.invoke(null, 720) == 21);

        System.out.println("FontCheatKotakTest " + ok + "/" + (ok + fail) + (fail == 0 ? " lulus" : " GAGAL " + fail));
        if (fail > 0) System.exit(1);
    }
}
