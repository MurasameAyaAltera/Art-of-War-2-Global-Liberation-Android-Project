import java.lang.reflect.*;

/** Panel CHEAT 1,5x (jar s6t): geometri + tap baris, lewat refleksi ke cht di jar.
 *  Pakai: javac -cp <host+jar> -d work-cheat/testout tools/test/CheatPanelTest.java
 *         java  -cp work-cheat/testout:<host+jar> CheatPanelTest */
public class CheatPanelTest {
    static int ok, fail;
    static void ck(String name, boolean cond) {
        if (cond) ok++; else { fail++; System.out.println("GAGAL: " + name); }
    }
    static int call(Class<?> k, String m, int... a) throws Exception {
        Method mm = k.getDeclaredMethod(m, int.class); mm.setAccessible(true);
        return (Integer) mm.invoke(null, a[0]);
    }
    public static void main(String[] args) throws Exception {
        Class<?> k = Class.forName("cht");
        Method rowAt = k.getDeclaredMethod("rowAt", int.class, int.class, int.class, int.class);
        rowAt.setAccessible(true);
        Field open = k.getDeclaredField("open"); open.setAccessible(true);
        Field sel = k.getDeclaredField("sel"); sel.setAccessible(true);
        Method tap = k.getMethod("tap", int.class, int.class, int.class, int.class);

        // viewport lebar Show cols24 (720x320) dan Hide cols22 (660x320): panel 300x179, baris 21
        for (int W : new int[]{720, 660}) {
            ck("pw " + W, call(k, "pw", W) == 300);
            ck("rh " + W, call(k, "rh", W) == 21);
            ck("ph " + W, call(k, "ph", W) == 179);
            int x0 = call(k, "x0", W);
            Method y0m = k.getDeclaredMethod("y0", int.class, int.class); y0m.setAccessible(true);
            int y0 = (Integer) y0m.invoke(null, W, 320);
            ck("tengah x " + W, x0 == (W - 300) / 2);
            ck("tengah y " + W, y0 == (320 - 179) / 2);
            ck("tidak menutup softkey " + W, y0 + 179 <= 320 - 24);
            for (int r = 0; r < 5; r++) {
                int cy = y0 + 32 + r * 21 + 10;
                ck("rowAt tengah baris " + r + " W" + W, (Integer) rowAt.invoke(null, W / 2, cy, W, 320) == r);
                ck("rowAt tepi atas baris " + r + " W" + W, (Integer) rowAt.invoke(null, x0 + 5, y0 + 32 + r * 21, W, 320) == r);
            }
            ck("rowAt judul " + W, (Integer) rowAt.invoke(null, W / 2, y0 + 10, W, 320) == -1);
            ck("rowAt footer " + W, (Integer) rowAt.invoke(null, W / 2, y0 + 32 + 5 * 21 + 10, W, 320) == -1);
            ck("rowAt luar kiri " + W, (Integer) rowAt.invoke(null, x0 - 1, y0 + 40, W, 320) == -1);
            ck("rowAt luar kanan " + W, (Integer) rowAt.invoke(null, x0 + 300, y0 + 40, W, 320) == -1);
        }
        // viewport sempit: ukuran lama persis
        ck("pw 240", call(k, "pw", 240) == 200);
        ck("rh 240", call(k, "rh", 240) == 14);
        ck("ph 240", call(k, "ph", 240) == 119);

        // tap baris memilih baris itu (apply tanpa misi -> msg, sel tetap baris yang ditap)
        open.setBoolean(null, true);
        for (int r = 0; r < 5; r++) {
            sel.setInt(null, 0);
            tap.invoke(null, 360, (320 - 179) / 2 + 32 + r * 21 + 10, 720, 320);
            ck("tap baris " + r, sel.getInt(null) == r);
        }
        // tap di luar daftar: pilihan tidak berubah
        sel.setInt(null, 3);
        tap.invoke(null, 10, 10, 720, 320);
        ck("tap luar daftar", sel.getInt(null) == 3);
        // panel tertutup: tap tidak melakukan apa-apa
        open.setBoolean(null, false);
        sel.setInt(null, 1);
        tap.invoke(null, 360, (320 - 179) / 2 + 32 + 4 * 21 + 10, 720, 320);
        ck("tap saat tertutup", sel.getInt(null) == 1);

        System.out.println("CheatPanelTest " + ok + "/" + (ok + fail) + (fail == 0 ? " lulus" : " GAGAL " + fail));
        if (fail > 0) System.exit(1);
    }
}
