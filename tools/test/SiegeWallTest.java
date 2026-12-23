import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import javax.microedition.lcdui.Bridge;
import javax.microedition.midlet.MIDlet;

/** Uji simulator s6n: (1) Missile Launcher musuh masuk Mode Siege sendiri
 *  (EnemySiegeRes: ambang t[u[4]+13] -1 -> 10), Sniper/Rhino musuh tetap,
 *  AutoSiege pemain tetap mengikuti saklar OPTIONS; (2) pemain bisa menyerang
 *  Wall musuh kind 25/29 dan Wall Zona sampai hancur (WallMarkerPatch:
 *  penanda target dinding 126 -> 254), musuh menyerang wall pemain tetap bisa.
 *  Bytecode asli, boot misi 1 lewat map_boot2, perintah dinding lewat e.O asli.
 *  Pakai (dari sim/, jar = repo/app/libs/AoW2_GL_classes.jar s6n):
 *    javac -cp out:JAR -d out tools/test/SiegeWallTest.java   (salin ke sim/sim)
 *    java -Dcols=24 -Drows=16 -cp out:JAR:repo/app/src/main/resources SiegeWallTest
 *  Keluar 0 bila semua lulus. */
public class SiegeWallTest {
    static Object e, h, a; static short[] eu, t, u; static short[][] dS, ev;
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
        ev = (short[][]) f(Sim.E, "ev").get(e);
        t = (short[]) f(Sim.H, "t").get(h); u = (short[]) f(Sim.H, "u").get(h);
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
    /** Perintah asli e.O: ax = isi sel kursor, seleksi ev[0], kursor di (x,y), sisi fgOrder. */
    static void order(int unit, int ax, int x, int y, int fgOrder) throws Exception {
        short[] save = ev[0].clone();
        ev[0][0] = (short) unit; ev[0][100] = 1;
        f(Sim.E, "ax").setShort(e, (short) ax);
        for (String n : new String[]{"as", "au"}) f(Sim.E, n).setByte(e, (byte) x);
        for (String n : new String[]{"at", "av"}) f(Sim.E, n).setByte(e, (byte) y);
        byte old = f(Sim.A, "fg").getByte(a); f(Sim.A, "fg").setByte(a, (byte) fgOrder);
        try { Method m = Sim.E.getDeclaredMethod("O"); m.setAccessible(true); m.invoke(e); }
        finally { f(Sim.A, "fg").setByte(a, old); System.arraycopy(save, 0, ev[0], 0, save.length); }
    }
    interface Cond { boolean ok() throws Exception; }
    static boolean waitFor(int secs, Cond cond) throws Exception {
        for (int s = 0; s <= secs; s++) {
            final boolean[] r = {false};
            Script.onGame(() -> { init(); r[0] = cond.ok(); });
            if (r[0]) return true;
            if (s < secs) Thread.sleep(1000);
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        Bridge.setCols(Integer.getInteger("cols", 24)); Bridge.setRows(16);
        Sim.g = Bridge.createGraphics(Sim.screen, Sim.GW, Sim.GH);
        Thread rt = new Thread(() -> Sim.renderLoop(), "AoW-Render"); rt.setDaemon(true); rt.start();
        Sim.flog = new PrintStream(new FileOutputStream("/home/claude/sim/frames.log"));
        MIDlet m = (MIDlet) Class.forName("aow2").getDeclaredConstructor().newInstance();
        m.androidStart();
        Script.run("/home/claude/sim/sim/map_boot2.txt");
        System.out.println("BOOT state=" + Sim.state());

        // ---- ambang siege AI dari resource a
        Script.onGame(() -> { init();
            check("ambang ML t[u4+13]=10", t[u[4] + 13] == 10, "t=" + t[u[4] + 13]
                + " sniper=" + t[u[4] + 4] + " rhino=" + t[u[4] + 10]);
            check("ambang sniper/rhino utuh", t[u[4] + 4] == 10 && t[u[4] + 10] == 200, "");
            f(Sim.A, "bs").setByte(a, (byte) 3);   // kabut terbuka
        });

        // ---- siege musuh: Sniper/Rhino/Missile Launcher jarak 6 dari target pemain
        final int[] foe = new int[3], tgt = new int[3];
        Script.onGame(() -> { init(); killAllUnits(); clearRect(10, 4, 24, 28);
            int[] types = {4, 10, 13}, ys = {8, 16, 24};
            for (int i = 0; i < 3; i++) {
                foe[i] = spawn(types[i], 15, ys[i], fh); set(16, foe[i], 30000);
                tgt[i] = spawn(1, 21, ys[i], fg); set(16, tgt[i], 30000);
                set(19, foe[i], tgt[i]); set(17, foe[i], 21); set(18, foe[i], ys[i]);
            }
            System.out.println("siege setup musuh=" + Arrays.toString(foe) + " target=" + Arrays.toString(tgt));
        });
        boolean sieged = waitFor(6, () -> c(23, foe[0]) == 14 && c(23, foe[1]) == 15 && c(23, foe[2]) == 16);
        Script.onGame(() -> { init();
            check("musuh Sniper/Rhino/ML semua siege", sieged,
                "tipe=" + c(23, foe[0]) + "/" + c(23, foe[1]) + "/" + c(23, foe[2])
                + " flag29=" + c(29, foe[0]) + "/" + c(29, foe[1]) + "/" + c(29, foe[2]));
        });
        // keluar siege: target pemain dimatikan, ML harus kembali tipe 13
        Script.onGame(() -> { init();
            for (int id : tgt) { int x = c(0, id), y = c(1, id); if (dS[y][x] == id) dS[y][x] = 0; set(16, id, 0); }
        });
        boolean exited = waitFor(8, () -> c(23, foe[2]) == 13 || c(19, foe[2]) < 0);
        Script.onGame(() -> { init();
            // target unit hilang: ML keluar siege ATAU mengakuisisi bangunan pemain
            // terdekat dan tetap siege menyerangnya (perilaku AI asli, bukan macet)
            check("ML musuh tidak macet sesudah target hilang", exited,
                "tipeML=" + c(23, foe[2]) + " target=" + c(19, foe[2]) + " @" + c(0, foe[2]) + "," + c(1, foe[2]));
            killAllUnits(); clearRect(10, 4, 24, 28);
            int ml16 = spawn(16, 15, 24, fh); set(16, ml16, 30000); foe[2] = ml16;
            for (int b = 1; b <= 100; b++) set(54, b, 0);   // tidak ada bangunan pemain untuk diakuisisi ulang
            set(19, ml16, -5); set(17, ml16, 50); set(18, ml16, 35);   // target jauh > Q3[16]=13: cabang keluar 457
        });
        boolean exited2 = waitFor(8, () -> c(23, foe[2]) == 13);
        Script.onGame(() -> { init();
            check("ML16 musuh target jauh keluar siege -> 13", exited2,
                "tipeML=" + c(23, foe[2]) + " target=" + c(19, foe[2]));
            killAllUnits();
        });

        // ---- AutoSiege pemain: MANUAL tidak otomatis, AUTO otomatis (regresi zs)
        final int[] pml = new int[1], ptgt = new int[1];
        Script.onGame(() -> { init(); clearRect(10, 4, 24, 28);
            Method sm = Sim.H.getDeclaredMethod("a", byte.class, int.class, int.class, int.class, int.class);
            sm.setAccessible(true);
            pml[0] = (Integer) sm.invoke(h, (byte) 13, 15, 24, fg, 0); set(16, pml[0], 30000);
            ptgt[0] = (Integer) sm.invoke(h, (byte) 1, 21, 24, fh, 0); set(16, ptgt[0], 30000);
            System.out.println("autosiege spawn alami pml=" + pml[0] + " @" + c(0,pml[0]) + "," + c(1,pml[0])
                + " ptgt=" + ptgt[0] + " @" + c(0,ptgt[0]) + "," + c(1,ptgt[0]));
            set(19, pml[0], ptgt[0]); set(17, pml[0], 15); set(18, pml[0], 24);   // diam di tempat (bukan perintah gerak)
            System.out.println("autosiege pemain mode=" + Class.forName("zs").getMethod("name").invoke(null));
        });
        Thread.sleep(3000);
        Script.onGame(() -> { init();
            check("ML pemain MANUAL tidak auto-siege", c(23, pml[0]) == 13, "tipe=" + c(23, pml[0]));
            Class.forName("zs").getMethod("toggle").invoke(null);
            System.out.println("autosiege pemain mode=" + Class.forName("zs").getMethod("name").invoke(null));
        });
        boolean auto = waitFor(6, () -> c(23, pml[0]) == 16);
        Script.onGame(() -> { init();
            check("ML pemain AUTO auto-siege", auto, "tipe=" + c(23, pml[0]) + " @" + c(0, pml[0]) + "," + c(1, pml[0]) + " wp45=" + c(45, pml[0]) + " target=" + c(19, pml[0]) + " hp=" + c(16, pml[0]));
            Class.forName("zs").getMethod("toggle").invoke(null);   // kembali MANUAL
            killAllUnits();
        });

        // ---- dinding: 8 infantry diperintah lewat e.O asli
        wallScenario("Wall25 musuh", 1101, fg, false);
        wallScenario("Wall29 musuh", 1181, fg, false);
        wallScenario("Wall Zona (h.G -> 1101)", 1101, fg, true);
        wallScenario("Wall pemain diserang musuh", 1001, fh, false, 9, 4);

        System.out.println(fails == 0 ? "SEMUA LULUS" : fails + " GAGAL");
        Sim.running = false;
        System.exit(fails == 0 ? 0 : 1);
    }

    static void killLater() throws Exception {
        Script.onGame(() -> { init(); killAllUnits(); clearRect(20, 6, 16, 14); });
    }
    static void wallScenario(String name, int cell, int side, boolean zona) throws Exception {
        wallScenario(name, cell, side, zona, 0, 8);
    }
    static void wallScenario(String name, int cell, int side, boolean zona, int unitType, int count) throws Exception {
        final int[] first = new int[1];
        Script.onGame(() -> { init(); killAllUnits(); clearRect(20, 6, 16, 14);
            if (zona) {
                byte[][] hE = (byte[][]) f(Sim.H, "hE").get(h);
                byte[] save = hE[0].clone();
                Arrays.fill(hE[0], (byte) 0); hE[0][0] = 28; hE[0][1] = 12; hE[0][2] = 1; hE[0][3] = 1; hE[0][40] = 1;
                boolean[] hI = (boolean[]) f(Sim.H, "hI").get(h); byte[] iH = (byte[]) f(Sim.H, "iH").get(h);
                boolean saveI = hI[0]; byte saveH = iH[0]; int saveFi = f(Sim.A, "fi").getInt(a);
                hI[0] = true; iH[0] = 1; f(Sim.A, "fi").setInt(a, 70);
                Method g = Sim.H.getDeclaredMethod("G"); g.setAccessible(true); g.invoke(h);
                hI[0] = saveI; iH[0] = saveH; f(Sim.A, "fi").setInt(a, saveFi);
                System.arraycopy(save, 0, hE[0], 0, save.length);
                check(name + " terisi h.G", dS[12][28] == 1101, "sel=" + dS[12][28]);
            } else dS[12][28] = (short) cell;
            for (int i = 0; i < count; i++) {
                int id = spawn(unitType, 25, 8 + i, side); if (i == 0) first[0] = id;
                order(id, dS[12][28], 28, 12, side);
            }
            check(name + " target19=254", c(19, first[0]) == 254,
                "target=" + c(19, first[0]) + " dest=" + c(17, first[0]) + "," + c(18, first[0]) + " sel=" + dS[12][28]);
        });
        boolean damaged = waitFor(8, () -> dS[12][28] != cell);
        Script.onGame(() -> { init();
            check(name + " kena damage", damaged, "sel=" + dS[12][28] + " (awal " + cell + ")");
        });
        if (side != fg) { killLater(); return; }
        boolean destroyed = waitFor(20, () -> dS[12][28] == 0);
        Script.onGame(() -> { init();
            check(name + " hancur, petak bebas", destroyed, "sel=" + dS[12][28]);
        });
        boolean cleared = waitFor(6, () -> c(19, first[0]) != 254);
        Script.onGame(() -> { init();
            check(name + " target bersih sesudah hancur", cleared, "target=" + c(19, first[0]));
            killAllUnits(); clearRect(20, 6, 16, 14);
        });
    }
}
