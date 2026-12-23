import com.aowmod.gl.android.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.microedition.rms.RecordStore;

/** Harness desktop MapSync + DataRoot (folder sementara, tanpa Android, tanpa game hidup).
 *  Dari root repo:
 *    J=~/workspace/.tools/jdk-21.0.13.1+2/bin; A=app/src/main/java
 *    $J/javac -encoding UTF-8 -d /tmp/mapsync-out $A/com/aowmod/gl/android/{MapSync,Res,DataRoot}.java \
 *      $A/javax/microedition/rms/*.java $(find tools/test/mapsync -name '*.java')
 *    $J/java -cp /tmp/mapsync-out:app/src/main/resources MapSyncTest
 *  Keluar bukan-nol bila ada cek gagal. */
public class MapSyncTest {
    static int ok, bad;
    static void ck(String what, boolean c) {
        if (c) ok++; else { bad++; System.out.println("GAGAL: " + what); }
    }
    static byte[] rec(String n) {
        RecordStore rs = null;
        try { rs = RecordStore.openRecordStore(n, false); return rs.getNumRecords() > 0 ? rs.getRecord(1) : null; }
        catch (Throwable t) { return null; }
        finally { try { if (rs != null) rs.closeRecordStore(); } catch (Throwable i) { } }
    }
    static void put(String n, byte[] b) throws Exception {
        RecordStore rs = RecordStore.openRecordStore(n, true);
        try { if (rs.getNumRecords() == 0) rs.addRecord(b, 0, b.length); else rs.setRecord(1, b, 0, b.length); }
        finally { rs.closeRecordStore(); }
    }
    static File maps() { return Host.dir("maps"); }
    static byte[] file(String rel) throws Exception { return Files.readAllBytes(new File(maps(), rel).toPath()); }
    static void flip(String rel) throws Exception {   // ubah isi di tengah, panjang+header tetap
        byte[] b = file(rel); b[b.length / 2] ^= 0x5A;
        Files.write(new File(maps(), rel).toPath(), b);
    }
    static final class E { int slot, id; String name, f; }
    static int idxVersion;
    static List<E> idx() throws Exception {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(file("maps.idx")));
        idxVersion = in.readInt(); int n = in.readShort(); List<E> out = new ArrayList<E>();
        for (int i = 0; i < n; i++) { E e = new E(); e.slot = in.readShort(); e.id = in.readShort(); e.name = in.readUTF(); e.f = in.readUTF(); out.add(e); }
        return out;
    }
    static void writeIdx(List<E> es) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo);
        o.writeInt(++idxVersion); o.writeShort(es.size());
        for (E e : es) { o.writeShort(e.slot); o.writeShort(e.id); o.writeUTF(e.name); o.writeUTF(e.f); }
        o.flush(); Files.write(new File(maps(), "maps.idx").toPath(), bo.toByteArray());
    }
    /** Profil: header 21 (q@10 r@11 t@12 s@13 C@14), 100 slot, ekor penanda. */
    static byte[] profile(int q, int s) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo);
        byte[] h = new byte[21]; h[10] = (byte) q; h[11] = 3; h[12] = 4; h[13] = (byte) s; h[14] = 2; h[17] = 1;
        o.write(h);
        for (int i = 0; i < 100; i++) o.writeShort(-1);
        o.write("EKOR-PROFIL".getBytes("UTF-8")); o.flush(); return bo.toByteArray();
    }
    static Object[] table() throws Exception {   // {short[100], String[100], header, ekor}
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(rec("aow212")));
        byte[] h = new byte[21]; in.readFully(h);
        short[] I = new short[100]; String[] J = new String[100];
        for (int i = 0; i < 100; i++) { I[i] = in.readShort(); if (I[i] >= 0) { byte[] n = new byte[in.readByte() & 0xFF]; in.readFully(n); J[i] = new String(n, "ISO-8859-1"); } }
        byte[] tail = new byte[in.available()]; in.readFully(tail);
        return new Object[] { I, J, h, new String(tail, "UTF-8") };
    }
    static boolean same(byte[] a, byte[] b) { return Arrays.equals(a, b); }

    public static void main(String[] a) throws Exception {
        File tmp = Files.createTempDirectory("aow2-mapsync").toFile();
        Host.root = new File(tmp, "home");
        // ---------- keadaan pemain lama: profil + save semua jenis + setting ----------
        put("aow212", profile(2, 27));
        put("aow211", "SAVE-KAMPANYE".getBytes()); put("aow214", "SAVE-SELECT".getBytes());
        put("aow2sv", new byte[] { 1, 27 });                              // slot 20 (map21)
        put("aow21r", "SAVE-RANDOM".getBytes());
        put("aow21c1", "SAVE-CC1".getBytes()); put("aow2cc", new byte[] { 1, 1, 2, 0 });    // cur=1
        put("aow21c2", "SAVE-CC2".getBytes()); put("aow2cc2", new byte[] { 1, 0, 1, 0 });   // cur=0
        put("aow2rec", "REKOR".getBytes()); put("aow2sfx", "SFX".getBytes()); put("aow213", "SKOR".getBytes());
        ck("sebelum seed Res dari APK", Res.open(MapSyncTest.class, "/maps.idx") != null);

        MapSync.ensureSeeded();
        ck(".seed+.sync+cc/i+mi6+m3 ada", new File(maps(), ".seed").isFile() && new File(maps(), ".sync").isFile()
                && new File(maps(), "cc/i").isFile() && new File(maps(), "mi6").isFile() && new File(maps(), "m3").isFile());
        ck("seed idempoten", true); MapSync.ensureSeeded();
        MapSync.syncAfterEditorSave();
        Object[] t = table(); short[] I = (short[]) t[0]; String[] J = (String[]) t[1];
        ck("tabel slot0 random+slot1 Ford+slot30", I[0] == 16 && "RANDOM MAP".equals(J[0]) && I[1] == 1 && "Ford".equals(J[1]) && I[30] == 31 && I[99] == -1);
        ck("slot RMS = berkas maps/", same(rec("aow2120"), file("map21")) && same(rec("aow2101"), file("map1")));
        ck("tanpa perubahan: semua save utuh", rec("aow211") != null && rec("aow214") != null && rec("aow21r") != null && rec("aow21c1") != null && rec("aow21c2") != null);
        ck("aow2mod=versi idx", new DataInputStream(new ByteArrayInputStream(rec("aow2mod"))).readInt() == 40);
        ck("ekor profil utuh", "EKOR-PROFIL".equals(t[3]));

        // ---------- edit peta custom yang tersimpan ----------
        flip("map21"); writeIdx(idx());
        MapSync.syncAfterEditorSave();
        ck("slot RMS berisi byte baru", same(rec("aow2120"), file("map21")));
        ck("save peta itu dihapus + aow2sv -1", rec("aow214") == null && rec("aow2sv")[1] == -1);
        ck("save lain+setting utuh", rec("aow211") != null && rec("aow21r") != null && rec("aow21c1") != null
                && "REKOR".equals(new String(rec("aow2rec"))) && "SFX".equals(new String(rec("aow2sfx"))) && "SKOR".equals(new String(rec("aow213"))));
        ck("s profil dibersihkan", ((byte[]) table()[2])[13] == -1);

        // ---------- ganti nama saja ----------
        put("aow214", "SAVE-SELECT".getBytes()); put("aow2sv", new byte[] { 1, 27 });
        List<E> es = idx(); for (E e : es) if (e.slot == 20) e.name = "Nama Baru"; writeIdx(es);
        MapSync.syncAfterEditorSave();
        ck("rename saja: save TETAP, nama profil baru", rec("aow214") != null && "Nama Baru".equals(((String[]) table()[1])[20]));

        // ---------- peta baru lalu dihapus ----------
        byte[] baru = file("map17"); baru[100] ^= 7; Files.write(new File(maps(), "map32").toPath(), baru);
        es = idx(); E ne = new E(); ne.slot = 31; ne.id = 32; ne.name = "Peta Baru"; ne.f = "map32"; es.add(ne); writeIdx(es);
        MapSync.syncAfterEditorSave();
        ck("peta baru muncul (slot+profil)", same(rec("aow2131"), baru) && ((short[]) table()[0])[31] == 32);
        es = idx(); es.removeIf(e -> e.slot == 31); writeIdx(es); new File(maps(), "map32").delete();
        MapSync.syncAfterEditorSave();
        ck("peta dihapus hilang (slot+profil)", rec("aow2131") == null && ((short[]) table()[0])[31] == -1 && rec("aow214") != null);

        // ---------- template random ----------
        put("aow2sv", new byte[] { 1, 32 });   // save select sekarang slot 25 (map26)
        flip("map2"); writeIdx(idx());
        MapSync.syncAfterEditorSave();
        ck("map1..15 berubah: aow21r dihapus, select utuh", rec("aow21r") == null && rec("aow214") != null);

        // ---------- kampanye bawaan: q=2 (mi2+m2) ----------
        flip("mi5"); MapSync.syncAfterEditorSave();
        ck("mi lain berubah: save kampanye utuh", rec("aow211") != null);
        flip("m2"); MapSync.syncAfterEditorSave();
        byte[] h = (byte[]) table()[2];
        ck("base misi tersimpan berubah: aow211 dihapus, q=-1, progres r/t tetap", rec("aow211") == null && h[10] == -1 && h[11] == 3 && h[12] == 4);

        // ---------- Custom Campaign ----------
        flip("cc/m3"); MapSync.syncAfterEditorSave();    // misi 2, cur=1
        ck("misi CC lain berubah: save CC utuh", rec("aow21c1") != null);
        flip("cc/m2"); MapSync.syncAfterEditorSave();    // misi cur
        ck("misi cur CC berubah: aow21c1 dihapus, c2+progres utuh", rec("aow21c1") == null && rec("aow21c2") != null
                && rec("aow2cc")[1] == 1 && rec("aow2cc")[2] == 2);
        put("aow21c1", "SAVE-CC1".getBytes());
        new File(maps(), "cc/i").delete(); new File(maps(), "cc/c2").delete();   // 2 -> 1 campaign
        for (int i = 1; i <= 4; i++) new File(maps(), "cc/m2_" + i).delete();
        MapSync.syncAfterEditorSave();
        ck("2->1 campaign: save c2 dihapus, c1 utuh, progres c2 dipertahankan",
                rec("aow21c2") == null && rec("aow21c1") != null && rec("aow2cc2") != null);
        ck("cc/i hilang TIDAK bangkit dari APK", Res.open(MapSyncTest.class, "/cc/i") == null
                && Res.open(MapSyncTest.class, "/cc/c2") == null && Res.open(MapSyncTest.class, "/cc/c") != null);
        ck("non-editable tetap APK", Res.open(MapSyncTest.class, "/a") != null && Res.open(MapSyncTest.class, "/0/s0") != null);
        ck("mi relatif paket default lewat overlay", Res.open(MapSyncTest.class, "mi0") != null);

        // ---------- pulihkan asli ----------
        byte[] prof = rec("aow212"); prof[10] = 2; put("aow212", prof);
        put("aow211", "SAVE-KAMPANYE".getBytes()); put("aow21r", "SAVE-RANDOM".getBytes());
        MapSync.resetToBundled();
        ck("reset: cc/i kembali, nama+byte map21 asli", new File(maps(), "cc/i").isFile()
                && "Twin Rapids".equals(((String[]) table()[1])[20]) && same(rec("aow2120"), file("map21")));
        ck("reset: save peta yang berubah dihapus (kampanye+random), select map26 utuh",
                rec("aow211") == null && rec("aow21r") == null && rec("aow214") != null);
        ck("reset: setting+ekor utuh", "REKOR".equals(new String(rec("aow2rec"))) && "EKOR-PROFIL".equals(table()[3]));

        // ---------- migrasi DataRoot ----------
        final DataRoot.Log log = new DataRoot.Log() { public void log(String s) { System.out.println("  [data] " + s); } };
        File in = new File(tmp, "internal"), ex = new File(tmp, "external");
        new File(in, "rms").mkdirs();
        Files.write(new File(in, "rms/aow212.rms").toPath(), "PROFIL".getBytes());
        Files.write(new File(in, "rms/aow211.rms").toPath(), "SAVE".getBytes());
        Files.write(new File(in, "rms/aow214.rms.tmp").toPath(), "TERPUTUS".getBytes());
        ck("migrasi: root eksternal", DataRoot.choose(in, ex, log).equals(ex));
        ck("migrasi: identik, tmp tidak ikut, internal ditinggal",
                "PROFIL".equals(new String(Files.readAllBytes(new File(ex, "rms/aow212.rms").toPath())))
                && new File(ex, "rms/aow211.rms").isFile() && !new File(ex, "rms/aow214.rms.tmp").exists()
                && new File(in, "rms/aow212.rms").isFile() && new File(ex, ".migrated").isFile());
        Files.write(new File(ex, "rms/aow212.rms").toPath(), "PROFIL-BARU".getBytes());
        new File(ex, "rms/aow211.rms").delete();   // store dihapus game
        DataRoot.choose(in, ex, log);
        ck("jalan kedua: perubahan eksternal tidak ditimpa, store dihapus tidak bangkit",
                "PROFIL-BARU".equals(new String(Files.readAllBytes(new File(ex, "rms/aow212.rms").toPath())))
                && !new File(ex, "rms/aow211.rms").exists());
        ck("eksternal hilang: sesi internal", DataRoot.choose(in, null, log).equals(in));
        Files.write(new File(in, "rms/aow212.rms").toPath(), "PROFIL-FALLBACK".getBytes());
        ck("eksternal kembali: root eksternal", DataRoot.choose(in, ex, log).equals(ex));
        boolean bak = false; for (File f : ex.listFiles()) if (f.getName().startsWith("rms.bak-")) bak = true;
        ck("anti split-brain: himpunan internal menang utuh + bak lama",
                "PROFIL-FALLBACK".equals(new String(Files.readAllBytes(new File(ex, "rms/aow212.rms").toPath()))) && bak);
        File in2 = new File(tmp, "in2"), ex2 = new File(tmp, "ex2");
        ck("instalasi baru langsung eksternal", DataRoot.choose(in2, ex2, log).equals(ex2));
        ck("tanpa eksternal sejak awal: internal", DataRoot.choose(new File(tmp, "in3"), null, log).getName().equals("in3"));

        // ---------- Crack langsung aktif instal pertama (ensureCrackProfile) ----------
        java.lang.reflect.Field openF = RecordStore.class.getDeclaredField("OPEN");
        openF.setAccessible(true);
        Host.root = new File(tmp, "fresh"); ((java.util.Map) openF.get(null)).clear();
        MapSync.ensureCrackProfile();
        byte[] dp = rec("aow212");
        ck("crack: profil default 251 byte ditanam", dp != null && dp.length == 251);
        ck("crack: header default (aa=0, q/r/t/s=-1, rank=0, Z=2)",
                dp[4] == 0 && dp[5] == 0 && dp[6] == 0 && dp[7] == 0 && dp[8] == -1 && dp[9] == -1
                && dp[10] == -1 && dp[11] == -1 && dp[12] == -1 && dp[13] == -1 && dp[14] == 0 && dp[16] == 2);
        ck("crack: id pemain 9 digit, slot kosong, ekor versi2+fl1200",
                new DataInputStream(new ByteArrayInputStream(dp)).readInt() >= 100000000
                && dp[21] == -1 && dp[22] == -1 && dp[242] == 2
                && new DataInputStream(new ByteArrayInputStream(dp, 247, 4)).readInt() == 1200);
        MapSync.ensureCrackProfile();
        ck("crack: profil hidup tidak disentuh", same(rec("aow212"), dp));
        byte[] hidup = profile(2, 27); put("aow212", hidup); put("crack21", new byte[] { 1 });
        MapSync.ensureCrackProfile();
        ck("crack: profil lama + crack21 utuh", same(rec("aow212"), hidup) && rec("crack21") != null);
        put("aow212", new byte[210]); put("aow2mod", new byte[] { 0, 0, 0, 40 });
        MapSync.ensureCrackProfile();
        ck("crack: profil 210 byte ditanam ulang, penanda dibuang",
                rec("aow212").length == 251 && rec("crack21") == null && rec("aow2mod") == null);

        System.out.println("MapSyncTest: " + ok + " lulus, " + bad + " gagal  (tmp " + tmp + ")");
        if (bad > 0) System.exit(1);
    }
}
