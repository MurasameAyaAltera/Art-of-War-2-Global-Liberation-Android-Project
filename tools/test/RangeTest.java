import java.lang.reflect.*;
/** Uji Range Construction (RangeConstructionPatch) di simulator: memakai bytecode asli e.c/e.s/e.W.
 *  Perintah skrip: rnginfo | rngtest. State misi diatur deterministik di thread game (onGame):
 *  bangunan utama tim pemain lain dimatikan (kolom 54=0), petak uji dikosongkan, kabut dibuka (a.bs=3),
 *  uang cukup. Kursor dipindah LANGSUNG (e.as/e.at, persis Touch.setCursorTile) tanpa tombol arah. */
public class RangeTest {
    static Object e, h, a; static short[] eu; static short[][] dS, eM; static byte[][] gz;
    static byte[] ah; static short[] ai; static int fg, ST = 201, fails;
    static Field f(Class<?> c, String n) throws Exception { return Sim.f(c, n); }
    static void init() throws Exception {
        e = Sim.e(); h = Sim.h(); a = Sim.canvasObj;
        eu = (short[]) f(Sim.E, "eu").get(e); dS = (short[][]) f(Sim.E, "dS").get(e);
        eM = (short[][]) f(Sim.A, "eM").get(a); gz = (byte[][]) f(Sim.A, "gz").get(a);
        ah = (byte[]) f(Sim.E, "ah").get(e); ai = (short[]) f(Sim.E, "ai").get(e);
        fg = f(Sim.A, "fg").getByte(a);
    }
    static int c(int col, int id) { return eu[col * ST + id]; }
    static boolean mainBld(int id) { return ((c(54, id) + 1) & 255) > 1 && (c(60, id) & 1) == 0 && ah[ai[94] + c(56, id)] % 3 == 0; }
    static void info() throws Exception { Script.onGame(() -> { init();
        System.out.println("rnginfo peta g=" + f(Sim.H, "g").getByte(h) + " h=" + f(Sim.H, "h").getByte(h)
            + " fg=" + fg + " ff=" + f(Sim.E, "ff").getByte(e) + " bs=" + f(Sim.A, "bs").getByte(a)
            + " eM0=" + java.util.Arrays.toString(eM[0]) + " eM1=" + java.util.Arrays.toString(eM[1])
            + " hi=" + f(Sim.H, "i").getByte(h) + " hj=" + f(Sim.H, "j").getByte(h) + " p=" + f(Sim.H, "p").getByte(h));
        short[] aj = (short[]) f(Sim.E, "aj").get(e); short[] ak = (short[]) f(Sim.E, "ak").get(e);
        StringBuilder sb = new StringBuilder("rnginfo tipe (tipe:gz18xgz19 g94 harga):");
        for (int t = 0; t < 24; t++) sb.append(" ").append(t).append(":").append(gz[18][t]).append("x").append(gz[19][t])
            .append(" g=").append(ah[ai[94] + t]).append(" $").append(aj[ak[6] + t]);
        System.out.println(sb);
        StringBuilder el = new StringBuilder("rnginfo elips aj[ak8..]:");
        for (int n = 0; n < 42; n++) el.append(" ").append(aj[ak[8] + n]);
        System.out.println(el);
        for (int id = 1; id <= 200; id++) if (c(54, id) != 0)
            System.out.println("rnginfo b" + id + " tipe=" + c(56, id) + " g=" + ah[ai[94] + c(56, id)] + " pusat=" + c(52, id) + "," + c(53, id)
                + " pojok=" + c(63, id) + "," + c(64, id) + " hp54=" + c(54, id) + " flag60=" + c(60, id) + " utama=" + mainBld(id));
    }); }

    static void check(String name, boolean ok, String detail) {
        System.out.println("rng " + (ok ? "LULUS" : "GAGAL") + " " + name + " | " + detail); if (!ok) fails++;
    }
    static void clear(int x, int y, int w, int hh) {
        for (int j = Math.max(0, y); j < Math.min(128, y + hh); j++)
            for (int i = Math.max(0, x); i < Math.min(128, x + w); i++) dS[j][i] = 0;
    }
    static void place(int type, int x, int y) throws Exception {   // persis sentuhan: kursor dipindah langsung, aH basi = true
        clear(x, y, gz[18][type], gz[19][type]);
        f(Sim.E, "aG").setByte(e, (byte) type); f(Sim.E, "aH").setBoolean(e, true);
        for (String n : new String[] {"as", "au"}) f(Sim.E, n).setByte(e, (byte) x);
        for (String n : new String[] {"at", "av"}) f(Sim.E, n).setByte(e, (byte) y);
        f(Sim.H, "i").setByte(h, (byte) Math.max(0, Math.min(40, x - 4)));       // kamera ke kotak (gambar e.W wajar)
        f(Sim.H, "j").setByte(h, (byte) Math.max(0, Math.min(24, y - 4)));
    }
    static boolean boxValid() throws Exception {                    // e.W: gambar kotak (putih/merah dari e.aH)
        Method m = Sim.E.getDeclaredMethod("W"); m.setAccessible(true);
        try { m.invoke(e); } catch (InvocationTargetException x) { System.out.println("rng (e.W melempar " + x.getCause() + ")"); }
        return f(Sim.E, "aH").getBoolean(e);
    }
    static int[] confirm() throws Exception {                       // e.s: jalur FIRE/OK asli. {uangSebelum, uangSesudah, bldSebelum, bldSesudah}
        int m0 = eM[fg][4], b0 = eM[fg][1];
        Method m = Sim.E.getDeclaredMethod("s"); m.setAccessible(true); m.invoke(e);
        return new int[] { m0, eM[fg][4], b0, eM[fg][1] };
    }
    static String d(int[] r) { return "uang " + r[0] + "->" + r[1] + " bangunan " + r[2] + "->" + r[3]; }
    static int curX() throws Exception { return f(Sim.E, "as").getByte(e); }
    static int curY() throws Exception { return f(Sim.E, "at").getByte(e); }
    /** Konfirmasi langsung TANPA e.W dulu (kursor dipaksa keluar peta): guard zr.inside di e.c harus menolak. */
    static void rejectedDirect(String name, int type, int x, int y) throws Exception {
        place(type, x, y); int[] r = confirm();
        check(name, r[0] == r[1] && r[2] == r[3] && curX() == x && curY() == y,
            "tipe" + type + " @" + x + "," + y + " kursor=" + curX() + "," + curY() + " " + d(r));
    }
    /** Kotak digeser menembus tepi: e.W menjepit jangkar mepet tepi (zr.clamp), lalu terbangun di situ. */
    static void clampedBuilt(String name, int type, int x, int y, int expX, int expY, int cost) throws Exception {
        clear(expX, expY, gz[18][type], gz[19][type]);
        place(type, x, y); boolean box = boxValid();
        int cx = curX(), cy = curY(); int[] r = confirm();
        check(name, cx == expX && cy == expY && box && r[1] == r[0] - cost && dS[expY][expX] != 0,
            "tipe" + type + " @" + x + "," + y + " -> kursor=" + cx + "," + cy + " kotakValid=" + box + " " + d(r) + " dS=" + dS[expY][expX]);
    }
    static void arrow(String m, int n) throws Exception {
        Method mm = Sim.E.getDeclaredMethod(m); mm.setAccessible(true);
        for (int i = 0; i < n; i++) mm.invoke(e);
    }
    static void rejected(String name, int type, int x, int y) throws Exception {
        place(type, x, y); boolean box = boxValid(); int[] r = confirm();
        int cell = x >= 0 && y >= 0 && x < 128 && y < 128 ? dS[y][x] : 0;
        check(name, !box && r[0] == r[1] && r[2] == r[3] && cell == 0,
            "tipe" + type + " @" + x + "," + y + " kotakValid=" + box + " " + d(r) + " dS=" + cell);
    }
    static int built(String name, int type, int x, int y, int cost) throws Exception {
        place(type, x, y); boolean box = boxValid(); int[] r = confirm(); int id = dS[y][x] < 0 ? -dS[y][x] : 0;
        check(name, box && r[1] == r[0] - cost && (type >= 15 || (r[3] == r[2] + 1 && id > 0)),
            "tipe" + type + " @" + x + "," + y + " kotakValid=" + box + " " + d(r) + " dS=" + dS[y][x]);
        return id;
    }
    static void test() throws Exception { Script.onGame(() -> { init(); fails = 0;
        // Misi 1: CC b1 pusat 11,31; HQ b6 pusat 6,36; ff=20. HQ dimatikan dulu agar 1 range.
        eu[60 * ST + 6] |= 1;   // HQ "sedang dibangun" = range mati, id tetap terpakai
        f(Sim.A, "bs").setByte(a, (byte) 3); eM[fg][4] = 20000;    // kabut terbuka, uang cukup
        System.out.println("rng mulai: CC pusat=" + c(52,1) + "," + c(53,1) + " ff=" + f(Sim.E,"ff").getByte(e) + " fg=" + fg);
        built("a-dalam-range 3x3", 1, 18, 31, 200);
        rejected("b-jauh-di-luar 3x3", 1, 50, 5);
        rejected("b-HQ-baru-di-luar", 8, 48, 28);
        // tepi: 3x3 pojok 29,30 -> kolom x=31 sudutnya jarak^2=401 > 400 (pusat kotak 30,31 masih di dalam: asli lolos)
        rejected("c-tepi-1-kolom-keluar", 1, 29, 30);
        built("c-tepi-pas-di-dalam", 1, 28, 30, 200);               // petak terjauh 30,30/30,32: 362 <= 400
        rejected("c-1x1-jarak-21", 15, 32, 31);
        built("c-1x1-pas-jarak-20", 15, 31, 31, 20);               // tepat di garis = di dalam
        rejected("d-CC-baru-di-luar", 0, 45, 30);
        int cc2 = built("d-CC-baru-tepi-dalam 4x4", 0, 24, 20, 700); // petak terjauh 27,20: 377 <= 400; pusat baru 26,22
        rejected("d-sebelum-CC-selesai", 1, 38, 18);                // masih dibangun (kolom 60 bit0) -> range belum aktif
        eu[60 * ST + cc2] = (short) (eu[60 * ST + cc2] & ~1);       // konstruksi selesai
        built("d-range-meluas", 1, 38, 18, 200);                    // di luar CC lama, di dalam CC baru
        // e: gabungan. CC baru dimatikan, HQ dihidupkan dengan pusat 49,31 (sintetis): 3x3 29,30
        // kolom 29 hanya masuk CC lama, kolom 31 hanya masuk HQ; tak ada 1 range yang memuat semuanya.
        eu[60 * ST + cc2] |= 1;
        eu[60 * ST + 6] &= ~1; eu[52 * ST + 6] = 49; eu[53 * ST + 6] = 31;
        place(1, 29, 30); check("e-gabungan-2-range", boxValid(), "3x3 @29,30 CC(11,31)+HQ(49,31)");
        eu[60 * ST + 6] |= 1; place(1, 29, 30); check("e-CC-saja-kurang", !boxValid(), "tanpa HQ");
        eu[60 * ST + 6] &= ~1; eu[60 * ST + 1] |= 1;
        place(1, 29, 30); check("e-HQ-saja-kurang", !boxValid(), "tanpa CC");
        eu[60 * ST + 1] &= ~1; eu[60 * ST + cc2] &= ~1;
        // f: mine aturan sendiri (zm.clear: tanpa musuh k*k+j*j<=27), jauh di luar range hijau boleh
        clear(44, 0, 16, 14);
        built("f-mine-jauh-di-luar", 21, 50, 5, 10);
        clear(44, 0, 16, 14); dS[8][53] = 101;                      // unit musuh 3 petak dari titik mine
        rejected("f-mine-dekat-musuh", 21, 50, 8);
        // g: tepi peta (EdgePatch). Misi 1 = 60x40 (h.g=60 lebar, h.h=40 tinggi).
        // ff diperbesar agar range hijau menutupi seluruh peta: yang diuji murni batas peta.
        f(Sim.E, "ff").setByte(e, (byte) 100);
        built("g-bawah-pas-mepet 4x4", 0, 20, 36, 700);            // baris 36..39, baris terakhir = tepi
        built("g-kanan-pas-mepet 4x4", 0, 56, 10, 700);             // kolom 56..59, kolom terakhir = tepi
        built("g-1x1-pojok-terakhir", 15, 59, 39, 20);
        clear(52, 14, 12, 12);                                      // tidak ada musuh dekat titik mine
        built("g-mine-tepi-dalam", 21, 59, 20, 10);                 // mine jauh dari markas, di dalam tepi: boleh
        // guard konfirmasi: kursor dipaksa keluar peta lalu FIRE tanpa frame gambar (e.W) dulu.
        // Sejak BoxClampPatch kotak normalnya ter-clamp di e.W (bagian h), guard ini pengaman terakhir.
        rejectedDirect("g-bawah-sisa-1-petak 4x4", 0, 24, 39);      // kasus River Valley: 1 baris di dalam, 3 di luar
        rejectedDirect("g-bawah-1-baris-keluar 4x4", 0, 28, 37);    // baris 37..40, 1 baris di luar
        rejectedDirect("g-kanan-1-kolom-keluar 4x4", 0, 57, 16);    // kolom 57..60, 1 kolom di luar
        rejectedDirect("g-1x1-luar-kanan", 15, 60, 39);
        rejectedDirect("g-1x1-luar-bawah", 15, 59, 40);
        rejectedDirect("g-mine-luar-kanan", 21, 60, 20);
        rejectedDirect("g-mine-luar-bawah", 21, 59, 40);
        rejectedDirect("g-kiri-luar", 15, -1, 20);
        rejectedDirect("g-atas-luar", 15, 20, -1);
        // h: kotak tidak menembus tepi (BoxClampPatch zr.clamp di e.W + Touch.clampBoxTile).
        // Jangkar digeser paksa ke petak tepi terakhir (persis tap sentuh), e.W menjepitnya
        // mepet tepi dengan footprint utuh di dalam, lalu bangunan terbangun di situ.
        clampedBuilt("h-clamp-4x4-pojok-kanan-bawah", 0, 59, 39, 56, 36, 700);
        clampedBuilt("h-clamp-3x3-pojok-kanan-bawah", 1, 59, 39, 57, 37, 200);
        clear(52, 32, 12, 12);                                      // tidak ada musuh dekat pojok mine
        clampedBuilt("h-clamp-mine-luar-pojok", 21, 60, 40, 59, 39, 10);
        place(0, -2, -3); boxValid();                               // kiri/atas: jangkar dijepit ke 0,0 (tanpa crash dS[-1])
        check("h-clamp-kiri-atas", curX() == 0 && curY() == 0, "4x4 @-2,-3 -> kursor=" + curX() + "," + curY());
        place(0, 55, 35); arrow("v", 10); arrow("x", 10);           // tombol arah kanan/bawah berulang: berhenti mepet tepi
        check("h-panah-kanan-bawah-mepet", curX() == 56 && curY() == 36, "4x4 kursor=" + curX() + "," + curY());
        arrow("u", 100); arrow("w", 100);                           // tombol arah kiri/atas berulang: berhenti di 0,0
        check("h-panah-kiri-atas-nol", curX() == 0 && curY() == 0, "4x4 kursor=" + curX() + "," + curY());
        f(Sim.E, "aG").setByte(e, (byte) -1);                       // kursor normal bukan mode bangun: bebas ke petak tepi terakhir
        f(Sim.E, "as").setByte(e, (byte) 59); f(Sim.E, "at").setByte(e, (byte) 39); boxValid();
        check("h-kursor-normal-bebas", curX() == 59 && curY() == 39, "aG=-1 kursor=" + curX() + "," + curY());
        f(Sim.E, "aG").setByte(e, (byte) -1);
        System.out.println("rng SELESAI gagal=" + fails);
    }); }
    static void box(int t, int x, int y) throws Exception { Script.onGame(() -> { init(); place(t, x, y);
        System.out.println("rngbox tipe" + t + " @" + x + "," + y + " valid=" + boxValid()); }); }
}
