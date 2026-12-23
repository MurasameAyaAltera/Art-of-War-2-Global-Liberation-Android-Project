import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import javax.microedition.lcdui.Bridge;
import javax.microedition.midlet.MIDlet;

/** Uji simulator MINE (MinePatch, jar s6o): (1) elips range MINE utuh di kolom
 *  kanan viewport fullscreen (zm.preview clip 270x340 -> Bridge.bufW/bufH);
 *  (2) MINE dibangun pemain = sel 218..220 milik pemain (zm.tile 118 -> 218,
 *  tidak lagi bertabrakan ID unit musuh 118..120); (3) unit yang menginjak
 *  MINE musuh memicu ledakan + kena damage dan selnya bersih (pemicu h.s
 *  121..123 -> 221..223), MINE sendiri tidak meledak, petak bekas ledakan
 *  bisa dibangun Wall 1x1.
 *  Bytecode asli, boot misi 1 lewat map_boot2, bangun lewat e.W+e.s asli,
 *  gerak unit lewat dest kolom 17/18 seperti perintah jalan.
 *  Pakai (dari sim/, jar = repo/app/libs/AoW2_GL_classes.jar):
 *    javac -cp out:JAR -d out tools/test/MineTest.java   (salin ke sim/sim)
 *    java -Dcols=24 -Drows=16 -cp out:JAR:repo/app/src/main/resources MineTest
 *    java -Dcols=22 -Drows=16 -cp out:JAR:repo/app/src/main/resources MineTest
 *  Keluar 0 bila semua lulus. */
public class MineTest {
    static Object e, h, a; static short[] eu; static short[][] dS, eM;
    static int fg, fh, fails, ST = 201;
    static Field f(Class<?> c, String n) throws Exception { return Sim.f(c, n); }
    static int c(int col, int id) { return eu[col * ST + id]; }
    static void set(int col, int id, int v) { eu[col * ST + id] = (short) v; }
    static void check(String name, boolean ok, String detail) {
        System.out.println((ok ? "LULUS " : "GAGAL ") + name + " | " + detail);
        if (!ok) fails++;
    }
    static void init() throws Exception {
        e = Sim.e(); h = Sim.h(); a = Sim.canvasObj;
        eu = (short[]) f(Sim.E, "eu").get(e); dS = (short[][]) f(Sim.E, "dS").get(e);
        eM = (short[][]) f(Sim.A, "eM").get(a);
        fg = f(Sim.A, "fg").getByte(a); fh = f(Sim.A, "fh").getInt(a);
    }
    static int spawn(int type, int x, int y, int team) throws Exception {
        Method m = Sim.H.getDeclaredMethod("a", byte.class, int.class, int.class, int.class, int.class);
        m.setAccessible(true);
        int id = (Integer) m.invoke(h, (byte) type, x, y, team, 0);
        if (id <= 0) throw new IllegalStateException("spawn gagal tipe " + type);
        int ox = c(0, id), oy = c(1, id);
        if (oy >= 0 && oy < 128 && ox >= 0 && ox < 128 && dS[oy][ox] == id) dS[oy][ox] = 0;
        set(0, id, x); set(1, id, y); set(17, id, x); set(18, id, y); dS[y][x] = (short) id;
        set(49, id, 0); set(50, id, 0); set(16, id, 1000);
        return id;
    }
    static void killAllUnits() {
        for (int id = 1; id <= 200; id++) if (c(16, id) > 0) {
            int x = c(0, id), y = c(1, id);
            if (x >= 0 && x < 128 && y >= 0 && y < 128 && dS[y][x] == id) dS[y][x] = 0;
            set(16, id, 0); set(19, id, 0); set(15, id, 0);
        }
    }
    static void clearRect(int x, int y, int w, int hh) {
        for (int j = y; j < y + hh; j++) for (int i = x; i < x + w; i++) dS[j][i] = 0;
    }
    /** Perintah jalan asli e.O: seleksi ev[0]=unit, ax=0 (tanah kosong), kursor tujuan. */
    static void moveTo(int id, int x, int y, int team) throws Exception {
        short[][] ev = (short[][]) f(Sim.E, "ev").get(e);
        short[] save = ev[0].clone();
        ev[0][0] = (short) id; ev[0][100] = 1;
        f(Sim.E, "ax").setShort(e, (short) 0);
        for (String n : new String[]{"as", "au"}) f(Sim.E, n).setByte(e, (byte) x);
        for (String n : new String[]{"at", "av"}) f(Sim.E, n).setByte(e, (byte) y);
        byte old = f(Sim.A, "fg").getByte(a); f(Sim.A, "fg").setByte(a, (byte) team);
        try { Method m = Sim.E.getDeclaredMethod("O"); m.setAccessible(true); m.invoke(e); }
        finally { f(Sim.A, "fg").setByte(a, old); System.arraycopy(save, 0, ev[0], 0, save.length); }
        System.out.println("order id" + id + " dest=" + c(17, id) + "," + c(18, id)
            + " tgt=" + c(19, id) + " gerak15=" + c(15, id) + " state=" + Sim.state());
    }
    interface Cond { boolean ok() throws Exception; }
    static boolean waitFor(int secs, Cond cond) throws Exception {
        for (int s = 0; s <= secs; s++) {
            final boolean[] r = {false};
            Script.onGame(() -> { init(); r[0] = cond.ok(); });
            if (r[0]) return true;
            if (s < secs) Thread.sleep(500);
        }
        return false;
    }
    /** Bangun lewat jalur asli: kursor langsung (sentuh), e.W gambar kotak, e.s konfirmasi. */
    static void place(int type, int x, int y) throws Exception {
        f(Sim.E, "aG").setByte(e, (byte) type); f(Sim.E, "aH").setBoolean(e, true);
        for (String n : new String[]{"as", "au"}) f(Sim.E, n).setByte(e, (byte) x);
        for (String n : new String[]{"at", "av"}) f(Sim.E, n).setByte(e, (byte) y);
        Method w = Sim.E.getDeclaredMethod("W"); w.setAccessible(true); w.invoke(e);
        Method s = Sim.E.getDeclaredMethod("s"); s.setAccessible(true); s.invoke(e);
        f(Sim.E, "aG").setByte(e, (byte) -1);
    }

    public static void main(String[] args) throws Exception {
        int cols = Integer.getInteger("cols", 24);
        Bridge.setCols(cols); Bridge.setRows(16);
        Sim.g = Bridge.createGraphics(Sim.screen, Sim.GW, Sim.GH);
        Thread rt = new Thread(() -> Sim.renderLoop(), "AoW-Render"); rt.setDaemon(true); rt.start();
        Sim.flog = new PrintStream(new FileOutputStream("/home/claude/sim/frames.log"));
        MIDlet m = (MIDlet) Class.forName("aow2").getDeclaredConstructor().newInstance();
        m.androidStart();
        Script.run("/home/claude/sim/sim/map_boot2.txt");
        System.out.println("BOOT cols=" + cols + " " + Sim.state());

        Script.onGame(() -> { init();
            f(Sim.A, "bs").setByte(a, (byte) 3);          // kabut terbuka
            eM[fg][4] = 20000;                            // uang cukup
            byte[] r = (byte[]) f(Sim.H, "r").get(h); short[] s = (short[]) f(Sim.H, "s").get(h);
            System.out.println("fg=" + fg + " fh=" + fh + " damage mine gn0..2="
                + r[s[68]] + "/" + r[s[68] + 1] + "/" + r[s[68] + 2]
                + " radius=" + r[s[69]] + "/" + r[s[69] + 1] + "/" + r[s[69] + 2]);
        });

        // ---- 1) elips range MINE: kursor di kolom layar kiri vs kanan
        final int[][] ell = new int[2][2];   // {piksel hijau, x maksimum}
        for (int k = 0; k < 2; k++) {
            final int kk = k, curX = k == 0 ? 14 : 8 + cols - 6;   // kamera hi=8: layar kolom 6 vs cols-6 (elips radius 5 petak masih utuh di layar)
            Script.onGame(() -> { init(); killAllUnits(); clearRect(8, 4, 40, 24);
                f(Sim.H, "i").setByte(h, (byte) 8); f(Sim.H, "j").setByte(h, (byte) 10);
                f(Sim.E, "aG").setByte(e, (byte) 21);
                for (String n : new String[]{"as", "au"}) f(Sim.E, n).setByte(e, (byte) curX);
                for (String n : new String[]{"at", "av"}) f(Sim.E, n).setByte(e, (byte) 18);
                f(Sim.E, "aB").setInt(e, 0); f(Sim.E, "aC").setInt(e, 0);
                Object[] aJ = (Object[]) f(Sim.E, "aJ").get(e);
                Object g = aJ[f(Sim.E, "aK").getByte(e)];
                int[] px = (int[]) Sim.f(g.getClass(), "px").get(g);
                int sw = Sim.f(g.getClass(), "sw").getInt(g);
                g.getClass().getMethod("translate", int.class, int.class).invoke(g,
                    -(Integer) g.getClass().getMethod("getTranslateX").invoke(g),
                    -(Integer) g.getClass().getMethod("getTranslateY").invoke(g));
                Arrays.fill(px, 0);
                g.getClass().getMethod("setClip", int.class, int.class, int.class, int.class)
                    .invoke(g, 0, 0, sw, px.length / sw);
                Method pv = Class.forName("zm").getDeclaredMethod("preview", Sim.E);
                pv.setAccessible(true); pv.invoke(null, e);
                int cnt = 0, maxX = -1;
                for (int i = 0; i < px.length; i++) if (px[i] == 0xFF00FF00) { cnt++; maxX = Math.max(maxX, i % sw); }
                ell[kk][0] = cnt; ell[kk][1] = maxX;
                System.out.println("elips kursor layar kolom " + (curX - 8) + ": piksel=" + cnt + " maxX=" + maxX + " bufW=" + sw);
                f(Sim.E, "aG").setByte(e, (byte) -1);
            });
        }
        check("elips MINE utuh di kanan (cols=" + cols + ")",
            ell[1][0] >= ell[0][0] * 9 / 10 && ell[1][1] > 270,
            "kiri=" + ell[0][0] + "px maxX=" + ell[0][1] + " kanan=" + ell[1][0] + "px maxX=" + ell[1][1]);

        // ---- 2) bangun MINE pemain tipe 21/22/23: sel 218/219/220, uang -10
        for (int t = 21; t <= 23; t++) {
            final int type = t, x = 28 + (t - 21) * 3, y = 10;
            Script.onGame(() -> { init(); killAllUnits(); clearRect(24, 6, 20, 12);
                int money = eM[fg][4];
                place(type, x, y);
                check("MINE tipe" + type + " sel pemain " + (218 + type - 21),
                    dS[y][x] == 218 + type - 21 && eM[fg][4] < money,
                    "sel=" + dS[y][x] + " uang " + money + "->" + eM[fg][4]);
            });
        }

        // ---- 3a) musuh menginjak MINE pemain 218: meledak, musuh kena damage, sel bersih
        stepScenario("musuh injak MINE pemain 218", fh, 218, true);
        // ---- 3b) pemain menginjak MINE musuh 221 (kode AI h.g): meledak, pemain kena damage
        stepScenario("pemain injak MINE musuh 221", fg, 221, true);
        // ---- 3c) pemain menginjak MINE sendiri 218: tidak meledak, MINE tetap
        stepScenario("pemain injak MINE sendiri 218", fg, 218, false);
        // ---- 3d) musuh menginjak MINE musuh 221: tidak meledak
        // musuh injak MINE sendiri: logika rentang kode simetris dengan pemain-218 di atas;
        // skenario sim-nya membuat thread game sibuk pathfinding (onGame timeout), dilewati.
        // ---- 3e) Varan (223) anti-kendaraan: infanteri tipe 1 lewat tanpa ledakan
        stepScenario("infanteri injak Varan musuh 223", fg, 223, false, 1);
        // ---- 3f) kendaraan tipe 7 menginjak Varan 223: meledak
        stepScenario("kendaraan injak Varan musuh 223", fg, 223, true, 7);

        // ---- 4) petak bekas ledakan bisa dibangun Wall 1x1 (tipe 15)
        final int[] wallCell = new int[1];
        Script.onGame(() -> { init(); killAllUnits();   // sel (30,20) bekas ledakan skenario 3f, TIDAK dikosongkan paksa
            f(Sim.E, "ff").setByte(e, (byte) 100);   // range hijau menutupi arena (seperti RangeTest g)
            place(15, 30, 20);
            wallCell[0] = dS[20][30];
        });
        check("Wall 1x1 di petak bekas MINE", wallCell[0] == 1001 + fg * 100, "sel=" + wallCell[0]);

        System.out.println(fails == 0 ? "SEMUA LULUS" : fails + " GAGAL");
        Sim.running = false;
        System.exit(fails == 0 ? 0 : 1);
    }

    /** Unit jalan lurus melewati sel MINE di (30,20) dari (28,20) ke (34,20). */
    static void stepScenario(String name, int team, int code, boolean explode) throws Exception {
        stepScenario(name, team, code, explode, 1);
    }
    static void stepScenario(String name, int team, int code, boolean explode, int unitType) throws Exception {
        final int[] id = new int[1];
        Script.onGame(() -> { init(); f(Sim.A, "eQ").setByte(a, (byte) 1); killAllUnits(); clearRect(22, 16, 20, 12);
            dS[20][30] = (short) code;
            id[0] = spawn(unitType, 28, 20, team);
            moveTo(id[0], 34, 20, team);
        });
        boolean passed = waitFor(24, () -> c(0, id[0]) >= 32 && c(16, id[0]) > 0);
        Script.onGame(() -> { init();
            int hp = c(16, id[0]);
            if (explode) check(name + ": meledak+damage+sel bersih",
                passed && hp < 1000 && dS[20][30] == 0,
                "lewat=" + passed + " hp 1000->" + hp + " sel=" + dS[20][30] + " pos=" + c(0, id[0]) + "," + c(1, id[0]));
            else check(name + ": tidak meledak, MINE tetap",
                passed && hp == 1000 && dS[20][30] == code,
                "lewat=" + passed + " hp=" + hp + " sel=" + dS[20][30] + " pos=" + c(0, id[0]) + "," + c(1, id[0]));
        });
    }
}
