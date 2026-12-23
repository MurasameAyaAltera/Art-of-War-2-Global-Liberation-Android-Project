import com.aowmaps.tool.AowMap;
import com.aowmaps.tool.MapScript;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Uji audit Script OP editor (bytecode jar s6p + 51 map asli, 2058 event; lihat tools/SCRIPT_OP_AUDIT.md).
 * Semua event map asli harus lolos validasi baru dan round-trip script byte identik; nilai crash ditolak.
 * Pakai dari root repo:
 *   J=~/workspace/.tools/jdk-21.0.13.1+2/bin
 *   $J/javac -encoding UTF-8 -nowarn -d /tmp/scriptop-out $(find app/src/main/java/com/aowmaps/tool -name '*.java') tools/test/ScriptOpAuditTest.java
 *   $J/java -cp /tmp/scriptop-out ScriptOpAuditTest [folder resource game]
 * Keluar bukan-nol bila ada cek gagal.
 */
public class ScriptOpAuditTest {
    static int pass, fail;

    static void ck(boolean c, String what) {
        if (c) { pass++; System.out.println("  ok   " + what); }
        else { fail++; System.out.println("  GAGAL " + what); }
    }

    static boolean has(int[] vals, int v) {
        for (int x : vals) if (x == v) return true;
        return false;
    }

    static boolean hasAll(int op, int... vs) {
        int[] vals = MapScript.aValues(op);
        for (int v : vs) if (!has(vals, v)) return false;
        return true;
    }

    static String valid(int op, int x, int y, int a, int g) {
        return MapScript.validateEvent(new int[]{op, x, y, a, 0, g}, 40, 40);
    }

    /** 51 map asli: 30 mapN + 14 cc/m* + 7 misi campaign (miN digabung m<base> seperti JarProject). */
    static List<Object[]> stockMaps(Path res) throws IOException {
        List<Object[]> out = new ArrayList<Object[]>();
        for (int i = 1; i <= 31; i++) {
            Path p = res.resolve("map" + i);
            if (Files.exists(p)) out.add(new Object[]{"map" + i, AowMap.parse(Files.readAllBytes(p))});
        }
        List<Path> cc = new ArrayList<Path>();
        try (DirectoryStream<Path> s = Files.newDirectoryStream(res.resolve("cc"))) {
            for (Path p : s) if (p.getFileName().toString().startsWith("m")) cc.add(p);
        }
        Collections.sort(cc);
        for (Path p : cc) out.add(new Object[]{"cc/" + p.getFileName(), AowMap.parse(Files.readAllBytes(p))});
        for (int l = 0; l < 7; l++) {
            byte[] mi = Files.readAllBytes(res.resolve("mi" + l));
            int base = mi[0] & 255;
            byte[] m = Files.readAllBytes(res.resolve("m" + base));
            int len = 1 + m.length + (mi.length - 1);
            byte[] f = new byte[len + 2];
            f[0] = (byte) (len >> 8); f[1] = (byte) len; f[2] = (byte) 0xFF;
            System.arraycopy(m, 0, f, 3, m.length);
            System.arraycopy(mi, 1, f, 3 + m.length, mi.length - 1);
            out.add(new Object[]{"campaign mi" + l, AowMap.parse(f)});
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        Path res = Paths.get(args.length > 0 ? args[0] : "app/src/main/resources");
        List<Object[]> maps = stockMaps(res);

        System.out.println("[51 map asli: validasi + round-trip]");
        ck(maps.size() == 51, "51 map asli, dapat " + maps.size());
        int total = 0, rejected = 0, roundTripBad = 0, setBad = 0;
        String firstReject = "";
        int[] count15 = new int[20];
        for (Object[] e : maps) {
            String name = (String) e[0];
            AowMap m = (AowMap) e[1];
            List<int[]> ev = m.script();
            total += ev.size();
            for (int i = 0; i < ev.size(); i++) {
                int[] v = ev.get(i);
                String err = MapScript.validateEvent(v, m.width, m.height);
                if (err != null) {
                    rejected++;
                    if (firstReject.length() == 0) firstReject = name + " #" + (i + 1) + " " + Arrays.toString(v) + ": " + err;
                }
                if (name.matches("map([1-9]|1[0-5])") && v[0] >= 20 && v[0] <= 39) count15[v[0] - 20]++;
            }
            if (!Arrays.equals(MapScript.withEvents(m.rest, ev), m.rest)) roundTripBad++;
            byte[] restBefore = m.rest.clone();
            if (m.setScript(ev) != null || !Arrays.equals(m.rest, restBefore)) setBad++;
        }
        ck(total == 2058, "2058 event asli, dapat " + total);
        ck(rejected == 0, "semua event asli lolos validasi baru" + (rejected == 0 ? "" : " (" + rejected + " ditolak, pertama " + firstReject + ")"));
        ck(roundTripBad == 0, "round-trip script semua map byte identik (withEvents)");
        ck(setBad == 0, "setScript(script()) semua map diterima dan rest byte identik");

        System.out.println("[hitungan menu map1-15]");
        int[] want = {263, 132, 18, 16, 15, 15, 0, 83, 4, 15, 0, 0, 1, 75, 1, 8, 2, 0, 0, 0};
        ck(Arrays.equals(count15, want), "hitungan data map1-15 cocok audit " + Arrays.toString(count15));
        boolean menuOk = true;
        for (int op = 20; op <= 39; op++) {
            String label = MapScript.opMenuLabel(op);
            int n = want[op - 20];
            if (n == 0 ? !label.contains("[tidak dipakai di peta bawaan") : !label.contains("[dipakai " + n + "x di peta bawaan]"))
                menuOk = false;
        }
        ck(menuOk, "label menu [dipakai Nx] cocok data (op27=83, op33=75)");
        ck(MapScript.opMenuLabel(37).contains("dipakai di campaign")
                && MapScript.opMenuLabel(38).contains("dipakai di campaign")
                && MapScript.opMenuLabel(39).contains("dipakai di campaign"),
                "op37/38/39 berlabel dipakai di campaign");

        System.out.println("[op24/25: bukan posisi, ambang >100]");
        ck(valid(24, 2, 80, 0, 0) == null, "op24 y=80 di map 40x40 lolos (parameter skor, bukan kamera)");
        ck(valid(25, 250, 250, 52, 0) == null, "op25 kredit 2500/2500 A=52 lolos");
        ck(!MapScript.opName(24).contains("kamera") && MapScript.opName(24).contains("skor"), "nama op24 = parameter skor");
        ck(MapScript.xFieldLabel(24).contains("skor waktu") && MapScript.yFieldLabel(24).contains("skor akhir"),
                "label X/Y op24 = parameter skor waktu/akhir");
        ck(MapScript.xFieldLabel(25).equals("Kredit pemain (x10)") && MapScript.yFieldLabel(25).equals("Kredit musuh (x10)"),
                "label X/Y op25 = Kredit pemain/musuh (x10)");
        ck(!MapScript.isPositional(24) && !MapScript.isPositional(25), "op24/25 bukan posisional (tanpa penanda/pilih dari peta)");
        ck(hasAll(24, 0, 1, 2, 101, 102) && !has(MapScript.aValues(24), 51) && !has(MapScript.aValues(24), 52),
                "preset A op24 = 0,1,2,101,102 (bukan 51,52)");
        ck(hasAll(25, 0, 1, 52, 101, 102), "preset A op25 = 0,1,52,101,102");
        ck(MapScript.aLabel(24, 1).contains("tipe 0/8") && MapScript.aLabel(24, 1).contains("CC/HQ"),
                "aturan menang A=1 = entitas tipe 0/8 (CC/HQ)");
        ck(MapScript.aLabel(24, 101).contains("1 slot") && MapScript.aLabel(24, 102).contains("2 slot"),
                "aturan menang A=101/102 = 1/2 slot pertama (A-100)");
        ck(MapScript.aLabel(24, 51).contains("PERINGATAN") && MapScript.aLabel(24, 52).contains("PERINGATAN"),
                "op24 A=51/52 berlabel peringatan tidak ada syarat menang");
        ck(MapScript.aLabel(25, 52).contains("tidak berefek") && MapScript.aLabel(25, 52).contains("BUKAN aturan kalah"),
                "op25 A=52 jujur: warisan peta bawaan, tidak berefek");
        ck(MapScript.aLabel(25, 101).contains("salah satu dari 1 slot"), "aturan kalah A=101 = salah satu slot pertama");
        ck(MapScript.eventListLabel(0, new int[]{25, 50, 50, 52, 0, 0}).contains("kredit 500/500")
                && !MapScript.eventListLabel(0, new int[]{25, 50, 50, 52, 0, 0}).contains("(50,50)"),
                "daftar op25 tampil kredit 500/500, bukan (50,50)");
        String[] shortNames = {"AI atur produksi", "AI serangan berkala", "Label loop", "Ulang ke label",
                "Atur menang/skor", "Kredit/atur kalah", "AI titik kumpul", "Spawn unit", "Tampil pesan",
                "Pesan baku/tujuan", "AI hapus produksi", "AI stop serangan", "AI bangun ulang", "Multi-fungsi",
                "Teks kemenangan", "Gerakkan unit grup", "Pindah kamera", "Buka kabut", "Gerbang spawn",
                "Pesan tutorial"};
        boolean shortOk = true;
        for (int op = 20; op <= 39; op++)
            shortOk &= shortNames[op - 20].equals(MapScript.opShortName(op))
                    && MapScript.eventListLabel(0, new int[]{op, 1, 2, 3, 4, 0})
                            .endsWith(" — " + shortNames[op - 20]);
        ck(shortOk, "nama singkat op20-39 ada dan di akhir baris daftar script");
        ck(MapScript.eventListLabel(0, new int[]{24, 5, 50, 0, 0, 0})
                        .equals("#1  op 24  skor x=5 y=50  a=0  jeda=0  — Atur menang/skor")
                && MapScript.eventListLabel(4, new int[]{27, 37, 66, 11, 0, 3})
                        .equals("#5  op 27  (37,66)  a=11  jeda=0  grup=3  — Spawn unit")
                && MapScript.opShortName(19).equals("tidak dikenal")
                && MapScript.opShortName(40).equals("tidak dikenal"),
                "contoh baris Crater + op di luar 20-39 tampil tidak dikenal");

        System.out.println("[op32/38/23/26/33]");
        ck(valid(32, 0, 0, 2, 0) == null && valid(32, 0, 0, 1, 2) == null, "op32 A=1/2 grup 0-2 lolos");
        ck(valid(32, 0, 0, 4, 0) != null, "op32 A=4 ditolak");
        ck(valid(32, 0, 0, 0, 3) != null, "op32 grup 3 ditolak");
        ck(hasAll(32, 0, 1, 2, 3), "preset A op32 = 0-3");
        ck(MapScript.aLabel(32, 0).contains("tidak membangun ulang") && MapScript.aLabel(32, 1).contains("23")
                && MapScript.aLabel(32, 2).contains("15") && MapScript.aLabel(32, 3).contains("8, 9, 8"),
                "label preset op32: kosong/23/15/3 (8,9,8)");
        ck(!MapScript.opName(32).contains("gelombang"), "nama op32 bukan gelombang serang");
        ck(MapScript.aLabel(38, 3).contains("> 100") && !MapScript.aLabel(38, 3).contains("> 50")
                && MapScript.aLabel(38, 3).contains("TIDAK hangus"), "op38 ambang >100, izin tidak hangus bila terhalang");
        ck(hasAll(38, 1, 2, 3, 5, 10), "preset A op38 = 1,2,3,5,10");
        ck(MapScript.aLabel(23, 0).contains("tidak mengulang") && MapScript.aLabel(23, 2).contains("3 kali total")
                && hasAll(23, 15, 30, 255), "op23 A=0 tidak mengulang, badan A+1 kali, preset ada 15/30/255");
        ck(MapScript.aLabel(26, 1).contains("tidak menambah") && valid(26, 1, 1, 4, 0) != null && valid(26, 1, 1, 3, 3) != null,
                "op26 tidak menambah titik; A>3 dan grup>2 ditolak");
        ck(hasAll(33, 11, 12, 13, 14, 16, 220) && hasAll(33, 0, 1, 8, 9, 15, 17, 18, 19, 29, 80, 100, 150, 200),
                "preset A op33 memuat nilai asli 11,12,13,14,16,220 + yang lama");
        ck(MapScript.aLabel(33, 8).contains("bukan persis") && MapScript.aLabel(33, 12).contains("gw = A+1 = 13")
                && MapScript.aLabel(33, 29).contains("belum dirinci"), "label pengali op33 dilunakkan; A=29 belum dirinci");
        ck(valid(33, 0, 0, 0, 3) != null && valid(33, 0, 0, 220, 3) != null && valid(33, 0, 0, 29, 3) == null,
                "grup op33 divalidasi 0-2 hanya A=0,1,>=30 (A=29 grup tak terpakai lolos)");

        System.out.println("[preset + validasi crash lain]");
        ck(hasAll(34, 2, 3, 4, 6), "preset A op34 = 2,3,4,6");
        ck(hasAll(35, 0, 1, 68), "preset A op35 memuat 0");
        ck(hasAll(36, 0, 1, 4, 5, 32, 68) && MapScript.aLabel(36, 4).contains("diabaikan"),
                "preset A op36 = 0,1,4,5,32,68 dan A diabaikan game");
        ck(hasAll(37, 5, 6) && valid(37, 1, 1, 15, 0) == null && valid(37, 1, 1, 16, 0) != null,
                "preset A op37 = 5,6; radius A 0-15 divalidasi");
        ck(hasAll(39, 3, 5, 6, 7, 8, 9), "preset A op39 = 3,5,6,7,8,9");
        ck(valid(20, 0, 0, 71, 2) == null && valid(20, 0, 0, 90, 0) != null && valid(20, 0, 0, 0, 3) != null,
                "op20 A>=90 (crash iw) dan grup>2 ditolak");
        ck(valid(21, 0, 0, 200, 0) == null && MapScript.aLabel(21, 200).contains("tidak pernah menyerang"),
                "op21 A>=128 lolos dengan label tidak pernah menyerang");
        ck(valid(21, 0, 0, 1, 3) != null && valid(30, 0, 0, 3, 0) != null && valid(30, 0, 0, 2, 3) != null
                && valid(31, 0, 0, 0, 3) != null, "grup op21/31 dan A/grup op30 divalidasi");
        ck(valid(27, 40, 1, 0, 0) != null && valid(35, 1, 40, 0, 3) != null && valid(36, 40, 1, 4, 3) != null,
                "posisi op27/35/36 di luar peta ditolak");
        ck(valid(34, 0, 0, 6, 2) == null && valid(36, 1, 1, 68, 3) == null && valid(38, 0, 0, 3, 3) == null,
                "grup tak terpakai map asli (op34 grup2, op36/38 grup3) tidak ditolak");

        System.out.println("[field tak terpakai]");
        ck(MapScript.usesXY(24) && MapScript.usesXY(25) && MapScript.usesXY(26) && MapScript.usesXY(27)
                && MapScript.usesXY(35) && MapScript.usesXY(36) && MapScript.usesXY(37)
                && !MapScript.usesXY(20) && !MapScript.usesXY(33) && !MapScript.usesXY(38),
                "X/Y hanya op24/25/26/27/35/36/37");
        ck(MapScript.isPositional(26) && MapScript.isPositional(27) && MapScript.isPositional(35)
                && MapScript.isPositional(36) && MapScript.isPositional(37) && !MapScript.isPositional(20),
                "posisional (penanda + pilih dari peta) hanya 26/27/35/36/37");
        ck(MapScript.usesGroup(20, 0) && MapScript.usesGroup(21, 0) && MapScript.usesGroup(26, 0)
                && MapScript.usesGroup(27, 0) && MapScript.usesGroup(30, 0) && MapScript.usesGroup(31, 0)
                && MapScript.usesGroup(32, 0) && MapScript.usesGroup(35, 0)
                && MapScript.usesGroup(33, 0) && MapScript.usesGroup(33, 1) && MapScript.usesGroup(33, 220)
                && !MapScript.usesGroup(33, 8) && !MapScript.usesGroup(33, 29)
                && !MapScript.usesGroup(24, 0) && !MapScript.usesGroup(25, 0) && !MapScript.usesGroup(36, 0),
                "grup hanya op20,21,26,27,30,31,32,35 + op33 A=0,1,>=30");
        ck(MapScript.groupValues(20, 0).length == 3 && MapScript.groupValues(35, 0).length == 4
                && MapScript.groupValues(27, 0).length == 8,
                "daftar grup per op: AI 0-2, op35 +3, op27 penuh");
        ck(MapScript.xFieldLabel(20).contains("tidak dipakai") && MapScript.groupFieldLabel(24, 0).contains("tidak dipakai"),
                "label field tak terpakai menyatakan tidak dipakai");

        System.out.println("ScriptOpAuditTest: " + pass + " lulus, " + fail + " gagal");
        if (fail > 0) System.exit(1);
    }
}
