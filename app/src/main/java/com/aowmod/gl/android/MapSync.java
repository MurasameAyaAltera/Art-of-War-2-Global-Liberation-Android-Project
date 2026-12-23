package com.aowmod.gl.android;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.microedition.lcdui.Bridge;
import javax.microedition.rms.RecordStore;

/**
 * Sinkronisasi maps/ (sumber kebenaran Map Editor) ke game yang hidup / RMS.
 *
 * Kenapa overlay Res.open saja tidak cukup: peta custom dimainkan dari cache RMS per slot
 * (aow21<slot>), daftar peta hidup di e.I/e.J + tabel profil aow212, crk.Maps.apply
 * berhenti di gerbang versi aow2mod, dan CCamp/Maps punya cache statis (idxLoaded sekali
 * seumur proses, template random tpl). Kelas ini menutup semua jalur basi itu dalam satu
 * tempat, jadi edit editor berlaku tanpa restart dan tanpa hapus data.
 *
 * Kontrak (dipanggil editor; editor TIDAK menulis .rms langsung):
 *  ensureSeeded()        salin himpunan editable APK -> maps/ + .seed + baseline .sync
 *  syncAfterEditorSave() sesudah editor menulis maps/ lengkap dan valid
 *  syncOnBoot()          sama, bila .seed ada (menangkap salinan manual saat app mati)
 *  resetToBundled()      buang isi maps/, seed ulang, sinkronkan terhadap baseline LAMA
 *
 * Deteksi perubahan: hash SHA-256 tiap berkas maps/ + pemetaan slot/misi/campaign
 * dibandingkan baseline maps/.sync. Versi maps.idx TIDAK dipakai mendeteksi perubahan
 * (itulah gerbang basi lama); aow2mod hanya diset = versi idx supaya Maps.apply no-op.
 *
 * Save yang dihapus HANYA yang petanya berubah isi (record save tidak menyimpan id peta;
 * identitas dibaca dari store pendamping):
 *  kampanye aow211   bila mi<q> atau base m* yang dipakainya berubah (q = profil e.q).
 *                    Progres r/t tidak disentuh.
 *  select   aow214   bila byte peta slot selU-7 (aow2sv) berubah/hilang. Ganti nama saja
 *                    (byte sama) TIDAK menghapus save.
 *  random   aow21r   bila map1..15 berubah: Load peta acak menggenerate ulang dari seed +
 *                    template itu, jadi save lama bisa korup di atas peta lain.
 *  CC       aow21c<k> bila peta misi cur (progres aow2cc*) campaign posisi k berubah,
 *                    misinya hilang, atau campaign-nya hilang. Edit misi LAIN di campaign
 *                    yang sama tidak menghapus save; progres aow2cc* selalu dipertahankan
 *                    (CCamp.readProg menjepit cur/max ke jumlah misi baru).
 * Tidak pernah disentuh: profil selain tabel slot + q/s di atas, aow213, aow2rec, setting
 * mod (sfx/sted/siege/lang/rset), crack21, slot 0 (random) dan 99 (stage CC, ditimpa
 * CCamp.stage tiap mulai). Slot idx 0/99 diabaikan: 0 milik random, 99 = e.u 106 yang
 * sudah milik Custom Campaign, jadi peta custom di sana memang tidak bisa dimainkan.
 *
 * Thread: berkas+RMS disinkronkan seketika (lewat API RecordStore, tidak pernah menghapus
 * .rms di belakang cache OPEN). State memori (e.I/J, e.al(), cache CCamp/Maps/rmn) diantrekan
 * lewat Bridge.postGame dan juga diterapkan MainActivity.onResume sebelum showNotify,
 * selagi thread game masih parkir di a.y() — jadi tidak ada celah input. Jebakan e.al():
 * profil ditulis ulang DARI MEMORI (delete+add), jadi mengubah aow212 di disk selagi game
 * hidup akan ditimpa; karena itu tabel yang sama selalu dipasang ke e.I/J dulu, divalidasi
 * (nama tidak null untuk I>=0), baru al() dipanggil.
 *
 * Murni Java + shim MIDP (tanpa import Android) supaya salinannya jalan di simulator dan
 * harness desktop tools/test/MapSyncTest.java.
 */
public final class MapSync {
    /** Kesalahan sinkronisasi terakhir (null = bersih), untuk ditampilkan editor bila perlu. */
    public static volatile String lastError;

    private MapSync() { }

    // ------------------------------------------------------------------ API publik

    public static synchronized void ensureSeeded() {
        File maps = Host.dir("maps");
        if (new File(maps, ".seed").isFile()) return;
        try {
            seed(maps);
            Host.log("mapsync: maps/ di-seed dari APK");
        } catch (Exception e) {
            lastError = "seed: " + e;
            Host.log("mapsync seed GAGAL: " + e);
        }
    }

    public static synchronized void syncAfterEditorSave() {
        if (!new File(Host.dir("maps"), ".seed").isFile()) {
            lastError = "maps/ belum di-seed";
            Host.log("mapsync: syncAfterEditorSave tanpa .seed, dilewati");
            return;
        }
        sync("editor");
    }

    public static synchronized void syncOnBoot() {
        if (!new File(Host.dir("maps"), ".seed").isFile()) return;   // belum pernah buka editor: perilaku lama persis
        sync("boot");
    }

    /**
     * Crack langsung aktif sejak instal pertama. MIDlet Crack lama (crk/canvas.start,
     * kini dipanggil crk.Maps.run dari aow2.startApp sebelum canvas game dibuat)
     * memasang 15 map + rank General of Army (profil[14]=2) ke profil aow212 dan
     * menandai crack21; crk.Maps.apply lalu memasang 30 map maps.idx. Keduanya
     * membaca record 1 aow212, jadi pada instal baru (profil belum ada) keduanya
     * gagal, game membuat profil default belakangan, dan Crack baru aktif boot
     * berikutnya (dulu: main 1 stage -> MIDlet Crack -> game lagi).
     *
     * Perbaikan: tanam profil default PERSIS seperti yang ditulis game (e.i/al,
     * 251 byte) sebelum startApp, hanya bila profil belum ada/kosong atau terlalu
     * pendek untuk diparse game (<221 byte; game sendiri akan meresetnya, dan
     * 201-220 byte adalah jebakan: crack21/aow2mod terlanjur dibuat lalu tabel
     * dihapus e.i). Profil yang sudah ada tidak disentuh sama sekali.
     * Bila profil ditanam ulang padahal crack21/aow2mod sudah ada (profil terhapus),
     * kedua penanda itu dibuang supaya pemasangan map jalan lagi boot ini juga.
     * f.aa (offset 4-7) harus 0: sidik perangkat dari microedition.platform +
     * video.encodings, keduanya tidak dipasang host ini; nilai lain membuat e.i
     * menganggap profil tidak valid dan mengosongkan tabel crack.
     */
    public static synchronized void ensureCrackProfile() {
        try {
            byte[] profile = readRecord("aow212");
            if (profile != null && profile.length >= 221) return;   // profil hidup: jangan sentuh
            writeRecord("aow212", defaultProfile());
            boolean rearm = deleteStore("crack21") | deleteStore("aow2mod");
            Host.log("mapsync: profil default ditanam sebelum startApp, Crack aktif boot ini"
                    + (rearm ? " (penanda crack21/aow2mod dibuang, map dipasang ulang)" : ""));
        } catch (Exception e) {
            lastError = "crack profile: " + e;
            Host.log("mapsync ensureCrackProfile GAGAL: " + e);
        }
    }

    /** Profil default e.i/al: header 21 + 100 slot kosong + ekor 30 = 251 byte. */
    static byte[] defaultProfile() throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bo);
        o.writeInt(100000000 + (int) ((new java.util.Random().nextInt() & 0x7fffffffL) % 900000000)); // e.p
        o.writeInt(0);            // f.aa sidik perangkat (properti platform tidak dipasang host)
        o.writeByte(-1);          // a.fw
        o.writeByte(-1);          // a.fv
        o.writeByte(-1);          // e.q
        o.writeByte(-1);          // e.r
        o.writeByte(-1);          // e.t
        o.writeByte(-1);          // e.s
        o.writeByte(0);           // e.C rank (crack menaikkan jadi 2)
        o.writeByte(0);           // e.P
        o.writeByte(2);           // a.Z
        o.writeByte(0);           // e.v
        o.writeByte(0);           // e.w
        o.writeShort(0);          // a.eM[fg][10]
        for (int i = 0; i < 100; i++) o.writeShort(-1);   // tabel slot CUSTOM MAP kosong
        o.write(new byte[12]);    // e.fF
        o.writeByte(0);           // e.fG
        o.writeLong(System.currentTimeMillis());          // e.m
        o.writeByte(2);           // versi ekor profil
        o.writeByte(0);           // jumlah entri a.fz > 0
        o.writeByte(0);           // e.S
        o.writeShort(0);          // a.eM[fg][9]
        o.writeInt(1200);         // a.fl dari MIDlet-Version 1.2.00
        o.flush();
        return bo.toByteArray();
    }

    /**
     * Pulihkan AREA KERJA editor (editor-maps/) ke map asli APK, TANPA menyentuh game:
     * berlaku baru sesudah user menekan Terapkan ke game di menu awal editor.
     */
    public static synchronized void resetStagingToBundled() {
        File staging = Host.dir("editor-maps");
        try {
            File[] fs = staging.listFiles();
            if (fs != null) for (File f : fs) DataRoot.deleteTree(f);
            seed(staging, false);
            new File(staging, ".seed").delete();   // .seed hanya penanda maps/ game
            writeAtomic(new File(staging, ".staging"),
                    ("pulihkan asli " + System.currentTimeMillis() + "\n").getBytes("UTF-8"));
            Host.log("mapsync: editor-maps/ dipulihkan ke asli APK (menunggu Terapkan)");
        } catch (Exception e) {
            lastError = "reset editor: " + e;
            Host.log("mapsync reset editor GAGAL: " + e);
        }
    }

    public static synchronized void resetToBundled() {
        File maps = Host.dir("maps");
        Snap old = readSync(maps);
        if (old == null && new File(maps, ".seed").isFile()) old = snapshot(maps);
        try {
            File[] fs = maps.listFiles();
            if (fs != null) for (File f : fs) DataRoot.deleteTree(f);
            seed(maps);
            // Diff harus terhadap baseline SEBELUM reset, supaya save peta yang isinya
            // berubah karena dipulihkan ikut terhapus (bukan dianggap tidak berubah).
            if (old != null) writeSync(maps, old);
            Host.log("mapsync: maps/ dipulihkan ke asli APK");
        } catch (Exception e) {
            lastError = "reset: " + e;
            Host.log("mapsync reset GAGAL: " + e);
            return;
        }
        sync("reset");
    }

    // ------------------------------------------------------------------ seed

    private static void seed(File maps) throws IOException { seed(maps, true); }

    private static void seed(File maps, boolean baseline) throws IOException {
        byte[] idx = Res.bundled("maps.idx");
        if (idx == null) throw new IOException("maps.idx APK tidak ada");
        LinkedHashSet<String> rels = new LinkedHashSet<String>();
        rels.add("maps.idx");
        for (Entry e : parseIdx(idx).entries) rels.add(e.file);
        for (int i = 1; i <= 15; i++) rels.add("map" + i);            // template random, walau kelak keluar dari idx
        for (int i = 0; i <= 6; i++) rels.add("mi" + i);
        for (int i = 0; i <= 15; i++) rels.add("m" + i);              // yang tidak ada di APK dilewati di bawah
        // cc/* diturunkan dari cc/i + meta (resource APK tidak bisa di-list andal)
        List<String> metas = new ArrayList<String>();
        byte[] cci = Res.bundled("cc/i");
        if (cci != null) { rels.add("cc/i"); metas = parseCcIndex(cci); }
        else metas.add("cc/c");
        for (String meta : metas) {
            byte[] b = Res.bundled(meta);
            if (b == null) continue;
            rels.add(meta);
            for (String f : parseCcMeta(b)) rels.add(f);
        }
        int n = 0;
        for (String rel : rels) {
            if (!Res.editableRel(rel)) continue;
            byte[] b = Res.bundled(rel);
            if (b == null) continue;
            writeAtomic(new File(maps, rel), b);
            n++;
        }
        Snap s = snapshot(maps);
        if (baseline) writeSync(maps, s);
        writeAtomic(new File(maps, ".seed"),
                ("idxVersion=" + s.version + " files=" + n + " " + System.currentTimeMillis() + "\n").getBytes("UTF-8"));
    }

    // ------------------------------------------------------------------ sinkronisasi

    private static void sync(String why) {
        File maps = Host.dir("maps");
        try {
            Snap now = snapshot(maps);
            for (String w : now.warnings) Host.log("mapsync: " + w);
            if (!now.idxOk) {
                lastError = "maps.idx tidak ada/rusak";
                Host.log("mapsync(" + why + "): maps.idx tidak ada/rusak, slot+save TIDAK disentuh");
                return;
            }
            byte[] profile = readRecord("aow212");
            if (profile == null) {
                // Profil belum ada (instalasi baru): crack+Maps memasang dari overlay lewat Res,
                // dan .sync sengaja TIDAK diperbarui supaya boot berikutnya merapikan dengan diff utuh.
                Host.log("mapsync(" + why + "): profil belum ada, dilewati");
                return;
            }
            Snap old = readSync(maps);
            if (old == null) old = new Snap();   // baseline hilang: anggap berubah (save lebih aman dihapus)
            Pending p = new Pending();
            List<String> dropped = new ArrayList<String>();

            // 1) save terdampak dulu (sebelum slot ditimpa)
            int q = profile.length > 10 ? profile[10] : -1;
            if (q >= 0 && q <= 6 && readRecord("aow211") != null && missionChanged(old, now, q)) {
                deleteStore("aow211"); dropped.add("aow211(mi" + q + ")"); p.qClear = true;
            }
            byte[] sv = readRecord("aow2sv");
            int selU = sv != null && sv.length >= 2 && sv[0] == 1 ? sv[1] : -1;
            if (selU >= 8 && selU < 106 && readRecord("aow214") != null) {
                int slot = selU - 7;
                String a = old.slots[slot] == null ? null : old.slots[slot].hash;
                String b = now.slots[slot] == null ? null : now.slots[slot].hash;
                if (b == null || !b.equals(a)) {
                    deleteStore("aow214"); dropped.add("aow214(slot" + slot + ")");
                    writeRecord("aow2sv", new byte[] { 1, -1 });
                    p.selClear = true; p.sClearU = selU;
                }
            }
            if (readRecord("aow21r") != null) {
                for (int i = 1; i <= 15; i++)
                    if (!eq(old.files.get("map" + i), now.files.get("map" + i))) {
                        deleteStore("aow21r"); dropped.add("aow21r(template map" + i + ")"); break;
                    }
            }
            for (int k = 1; k <= 8; k++) {
                if (readRecord("aow21c" + k) == null) continue;
                byte[] prog = readRecord(k == 1 ? "aow2cc" : "aow2cc" + k);
                int cur = prog != null && prog.length >= 3 && prog[0] == 1 ? prog[1] & 0xFF : 0;
                String a = ccHash(old, k - 1, cur), b = ccHash(now, k - 1, cur);
                if (b == null || b.equals("-") || !b.equals(a)) {
                    deleteStore("aow21c" + k); dropped.add("aow21c" + k + "(misi" + cur + ")");
                }
            }

            // 2) slot RMS custom: tulis yang terdaftar, hapus yang hilang dari idx
            int wrote = 0, removed = 0;
            for (int s = 1; s <= 98; s++) {
                if (now.slots[s] != null) {
                    byte[] b = readFile(new File(maps, now.slots[s].file));
                    if (b != null) { writeRecord(slotStore(s), b); wrote++; }
                } else if (deleteStore(slotStore(s))) removed++;
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            new DataOutputStream(bo).writeInt(now.version);
            writeRecord("aow2mod", bo.toByteArray());

            // 3) tabel profil di disk (+ q/s), tabel yang sama diantrekan ke memori
            p.I = new short[100]; p.J = new String[100];
            for (int s = 0; s < 100; s++) p.I[s] = -1;
            p.I[0] = 16; p.J[0] = "RANDOM MAP";
            for (int s = 1; s <= 98; s++) if (now.slots[s] != null) { p.I[s] = (short) now.slots[s].id; p.J[s] = now.slots[s].name; }
            writeRecord("aow212", rewriteProfile(profile, p));

            writeSync(maps, now);
            lastError = now.warnings.isEmpty() ? null : now.warnings.get(0);
            Host.log("mapsync(" + why + "): " + wrote + " slot ditulis, " + removed + " slot dihapus, save dihapus " + dropped);
            if (Bridge.current() != null) {
                synchronized (MapSync.class) { pending = p; }
                Bridge.postGame(new Runnable() { public void run() { applyPendingMemory(); } });
            }
        } catch (Exception e) {
            lastError = why + ": " + e;
            Host.log("mapsync(" + why + ") GAGAL: " + e);
        }
    }

    private static boolean missionChanged(Snap old, Snap now, int k) {
        return !eq(old.mi[k], now.mi[k]) || !eq(old.baseHash[k], now.baseHash[k]) || now.mi[k] == null;
    }

    private static String ccHash(Snap s, int camp, int mission) {
        if (camp < 0 || camp >= s.cc.size()) return null;
        List<String> m = s.cc.get(camp).hashes;
        return mission < 0 || mission >= m.size() ? null : m.get(mission);
    }

    private static boolean eq(String a, String b) { return a == null ? b == null : a.equals(b); }

    /** Profil aow212: header 21 byte (q@10, s@13) + 100 slot + ekor; hanya tabel + q/s yang diganti. */
    private static byte[] rewriteProfile(byte[] profile, Pending p) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(profile));
        byte[] head = new byte[21];
        in.readFully(head);
        for (int s = 0; s < 100; s++) {
            if (in.readShort() >= 0) { byte[] nm = new byte[in.readByte() & 0xFF]; in.readFully(nm); }
        }
        byte[] tail = new byte[in.available()];
        in.readFully(tail);
        if (p.qClear) head[10] = -1;
        if (p.sClearU >= 0 && head[13] == (byte) p.sClearU) head[13] = -1;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bo);
        out.write(head);
        for (int s = 0; s < 100; s++) {
            out.writeShort(p.I[s]);
            if (p.I[s] >= 0) {
                out.writeByte(p.J[s].length());
                for (int i = 0; i < p.J[s].length(); i++) out.writeByte(p.J[s].charAt(i));
            }
        }
        out.write(tail);
        out.flush();
        return bo.toByteArray();
    }

    // ------------------------------------------------------------------ memori game

    private static final class Pending {
        short[] I; String[] J; boolean qClear, selClear; int sClearU = -1;
    }
    private static Pending pending;

    /** Terapkan tabel/cache ke game yang hidup. Dipanggil thread game (postGame) dan
     *  MainActivity.onResume selagi game parkir, sebelum input pertama. Idempoten. */
    public static void applyPendingMemory() {
        Pending p;
        synchronized (MapSync.class) { p = pending; pending = null; }
        if (p == null) return;
        try {
            Object canvas = Bridge.current();
            if (canvas == null) return;
            Object e = field(canvas.getClass(), "A").get(canvas);
            if (e == null) return;
            java.lang.reflect.Field fI = field(e.getClass(), "I"), fJ = field(e.getClass(), "J");
            short[] I = (short[]) fI.get(e);
            String[] J = (String[]) fJ.get(e);
            if (I == null || J == null || I.length < 100 || J.length < 100) {
                Host.log("mapsync: e.I/J belum siap, memori dilewati (profil di disk sudah benar)");
                return;
            }
            for (int s = 0; s < 100; s++) {
                if (p.I[s] >= 0 && (p.J[s] == null || p.J[s].length() == 0)) p.J[s] = "MAP " + s;   // e.al() NPE sesudah delete = profil hilang
                I[s] = p.I[s]; J[s] = p.J[s];
            }
            if (p.qClear) field(e.getClass(), "q").setInt(e, -1);
            if (p.sClearU >= 0 && field(e.getClass(), "s").getInt(e) == p.sClearU) field(e.getClass(), "s").setInt(e, -1);
            ClassLoader cl = canvas.getClass().getClassLoader();
            try {   // slot 0 kembali terlihat; rmn.hide() berikutnya (tiap tombol di CUSTOM GAME) menyembunyikannya lagi
                Class<?> rmn = Class.forName("rmn", false, cl);
                field(rmn, "hid").setBoolean(null, false);
                field(rmn, "orig").setShort(null, (short) 16);
                if (p.selClear) field(rmn, "selU").setInt(null, -1);
            } catch (Throwable t) { Host.log("mapsync: reset rmn gagal " + t); }
            try {
                Class<?> cc = Class.forName("crk.CCamp", false, cl);
                field(cc, "idxLoaded").setBoolean(null, false);
                field(cc, "loadedIdx").setInt(null, -1);
            } catch (Throwable t) { Host.log("mapsync: reset CCamp gagal " + t); }
            try {
                field(Class.forName("crk.Maps", false, cl), "tpl").set(null, null);
            } catch (Throwable t) { Host.log("mapsync: reset Maps.tpl gagal " + t); }
            java.lang.reflect.Method al = e.getClass().getDeclaredMethod("al");
            al.setAccessible(true);
            al.invoke(e);
            Host.log("mapsync: memori game diperbarui (I/J, cache CCamp/Maps/rmn)");
        } catch (Throwable t) {
            lastError = "memori: " + t;
            Host.log("mapsync: memori GAGAL " + t);
        }
    }

    private static java.lang.reflect.Field field(Class<?> c, String n) throws Exception {
        java.lang.reflect.Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    // ------------------------------------------------------------------ snapshot / .sync

    static final class Entry { int slot, id; String name, file, hash; }
    static final class Camp { String meta; List<String> files = new ArrayList<String>(), hashes = new ArrayList<String>(); }
    static final class Snap {
        boolean idxOk; int version;
        Map<String, String> files = new TreeMap<String, String>();
        Entry[] slots = new Entry[100];
        String[] mi = new String[7], base = new String[7], baseHash = new String[7];
        List<Camp> cc = new ArrayList<Camp>();
        List<String> warnings = new ArrayList<String>();
        List<Entry> entries = new ArrayList<Entry>();
    }

    static Snap snapshot(File maps) {
        Snap s = new Snap();
        Map<String, byte[]> bytes = new LinkedHashMap<String, byte[]>();
        List<File> dirs = new ArrayList<File>();
        dirs.add(maps); dirs.add(new File(maps, "cc"));
        for (File d : dirs) {
            File[] fs = d.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                if (!f.isFile()) continue;
                String rel = d == maps ? f.getName() : "cc/" + f.getName();
                if (!Res.editableRel(rel)) continue;
                byte[] b = readFile(f);
                if (b == null) continue;
                bytes.put(rel, b);
                s.files.put(rel, sha(b));
            }
        }
        byte[] idx = bytes.get("maps.idx");
        if (idx != null) {
            Snap parsed = parseIdx(idx);
            s.idxOk = parsed.idxOk; s.version = parsed.version; s.entries = parsed.entries;
            for (Entry e : s.entries) {
                if (e.slot == 0 || e.slot == 99) { s.warnings.add("slot " + e.slot + " (" + e.file + ") diabaikan: 0=random, 99=stage CC"); continue; }
                if (e.slot < 1 || e.slot > 98) { s.warnings.add("slot " + e.slot + " di luar 1..98 diabaikan"); continue; }
                byte[] b = bytes.get(e.file);
                if (b == null) { s.warnings.add("peta " + e.file + " (slot " + e.slot + ") tidak ada di maps/"); continue; }
                // a.fe = byte[20000], berkas = [u16][isi]; map12 bawaan sendiri 19953 byte
                if (b.length < 2 || b.length > 20002 || ((b[0] & 0xFF) << 8 | b[1] & 0xFF) > 20000) {
                    s.warnings.add("peta " + e.file + " " + b.length + " byte melebihi batas game, slot " + e.slot + " dilewati");
                    continue;
                }
                e.hash = s.files.get(e.file);
                e.name = cleanName(e.name, e.slot);
                s.slots[e.slot] = e;
            }
        }
        for (int k = 0; k <= 6; k++) {
            s.mi[k] = s.files.get("mi" + k);
            byte[] b = bytes.get("mi" + k);
            if (b != null && b.length > 0 && (b[0] & 0xFF) != 255) {
                s.base[k] = "m" + (b[0] & 0xFF);
                s.baseHash[k] = s.files.get(s.base[k]);
            }
        }
        List<String> metas = new ArrayList<String>();
        if (bytes.containsKey("cc/i")) metas = parseCcIndex(bytes.get("cc/i"));
        else if (bytes.containsKey("cc/c")) metas.add("cc/c");
        for (String meta : metas) {
            byte[] b = bytes.get(meta);
            if (b == null) continue;   // sama seperti CCamp.loadIndex: meta tidak ada dilewati
            Camp c = new Camp();
            c.meta = meta;
            for (String f : parseCcMeta(b)) {
                c.files.add(f);
                String h = s.files.get(f);
                c.hashes.add(h == null ? "-" : h);
            }
            s.cc.add(c);
        }
        return s;
    }

    static Snap parseIdx(byte[] b) {
        Snap s = new Snap();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
            s.version = in.readInt();
            int n = in.readShort();
            for (int i = 0; i < n; i++) {
                Entry e = new Entry();
                e.slot = in.readShort(); e.id = in.readShort();
                e.name = in.readUTF(); e.file = strip(in.readUTF());
                s.entries.add(e);
            }
            s.idxOk = true;
        } catch (Exception ignored) { s.idxOk = false; }
        return s;
    }

    static List<String> parseCcIndex(byte[] b) {
        List<String> out = new ArrayList<String>();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
            if (in.readUnsignedByte() != 1) return out;
            int n = Math.min(in.readUnsignedByte(), 8);
            for (int i = 0; i < n; i++) { in.readUTF(); out.add(strip(in.readUTF())); }
        } catch (Exception ignored) { }
        return out;
    }

    static List<String> parseCcMeta(byte[] b) {
        List<String> out = new ArrayList<String>();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
            if (in.readUnsignedByte() != 1) return out;
            int n = Math.min(in.readUnsignedByte(), 20);
            in.readUTF();
            for (int i = 0; i < n; i++) { in.readUTF(); in.readUTF(); out.add(strip(in.readUTF())); }
        } catch (Exception ignored) { }
        return out;
    }

    private static String strip(String s) { return s != null && s.startsWith("/") ? s.substring(1) : s; }

    private static String cleanName(String n, int slot) {
        if (n == null) n = "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n.length() && sb.length() < 24; i++) {
            char c = n.charAt(i);
            sb.append(c >= 32 && c < 127 ? c : '?');
        }
        String s = sb.toString().trim();
        return s.length() == 0 ? "MAP " + slot : s;
    }

    private static void writeSync(File maps, Snap s) throws IOException {
        StringBuilder sb = new StringBuilder("1\nV ").append(s.version).append('\n');
        for (Map.Entry<String, String> e : s.files.entrySet())
            sb.append("F ").append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        for (int i = 0; i < 100; i++) if (s.slots[i] != null)
            sb.append("S ").append(i).append(' ').append(s.slots[i].id).append(' ')
              .append(s.slots[i].file).append(' ').append(s.slots[i].hash).append('\n');
        for (int k = 0; k <= 6; k++)
            sb.append("K ").append(k).append(' ').append(dash(s.mi[k])).append(' ')
              .append(dash(s.base[k])).append(' ').append(dash(s.baseHash[k])).append('\n');
        for (int i = 0; i < s.cc.size(); i++) {
            sb.append("P ").append(i + 1).append(' ').append(s.cc.get(i).meta).append('\n');
            for (int m = 0; m < s.cc.get(i).files.size(); m++)
                sb.append("Q ").append(i + 1).append(' ').append(m).append(' ')
                  .append(s.cc.get(i).files.get(m)).append(' ').append(s.cc.get(i).hashes.get(m)).append('\n');
        }
        writeAtomic(new File(maps, ".sync"), sb.toString().getBytes("UTF-8"));
    }

    private static String dash(String s) { return s == null ? "-" : s; }
    private static String undash(String s) { return "-".equals(s) ? null : s; }

    static Snap readSync(File maps) {
        byte[] b = readFile(new File(maps, ".sync"));
        if (b == null) return null;
        try {
            Snap s = new Snap();
            s.idxOk = true;
            for (String line : new String(b, "UTF-8").split("\n")) {
                String[] t = line.trim().split(" ");
                if (t[0].equals("V") && t.length > 1) s.version = Integer.parseInt(t[1]);
                else if (t[0].equals("F") && t.length > 2) s.files.put(t[1], t[2]);
                else if (t[0].equals("S") && t.length > 4) {
                    Entry e = new Entry();
                    e.slot = Integer.parseInt(t[1]); e.id = Integer.parseInt(t[2]); e.file = t[3]; e.hash = t[4];
                    if (e.slot >= 0 && e.slot < 100) s.slots[e.slot] = e;
                } else if (t[0].equals("K") && t.length > 4) {
                    int k = Integer.parseInt(t[1]);
                    if (k >= 0 && k <= 6) { s.mi[k] = undash(t[2]); s.base[k] = undash(t[3]); s.baseHash[k] = undash(t[4]); }
                } else if (t[0].equals("P") && t.length > 2) {
                    Camp c = new Camp(); c.meta = t[2];
                    while (s.cc.size() < Integer.parseInt(t[1]) - 1) s.cc.add(new Camp());
                    s.cc.add(c);
                } else if (t[0].equals("Q") && t.length > 4) {
                    int i = Integer.parseInt(t[1]) - 1;
                    if (i >= 0 && i < s.cc.size()) { s.cc.get(i).files.add(t[3]); s.cc.get(i).hashes.add(t[4]); }
                }
            }
            return s;
        } catch (Exception e) {
            Host.log("mapsync: .sync rusak (" + e + "), dianggap tidak ada");
            return null;
        }
    }

    // ------------------------------------------------------------------ berkas & RMS

    static String slotStore(int s) { return "aow21" + (s < 10 ? "0" : "") + s; }

    static byte[] readFile(File f) {
        if (f == null || !f.isFile()) return null;
        try { return Res.readAll(new FileInputStream(f)); } catch (IOException e) { return null; }
    }

    static void writeAtomic(File f, byte[] b) throws IOException {
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try { out.write(b); out.getFD().sync(); } finally { out.close(); }
        if (!tmp.renameTo(f)) {
            f.delete();
            if (!tmp.renameTo(f)) throw new IOException("rename " + f.getName() + " gagal");
        }
    }

    private static String sha(byte[] b) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(b);
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append("0123456789abcdef".charAt((x >> 4) & 15)).append("0123456789abcdef".charAt(x & 15));
            return sb.toString();
        } catch (Exception e) { return "len" + b.length; }
    }

    static byte[] readRecord(String name) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(name, false);
            return rs.getNumRecords() > 0 ? rs.getRecord(1) : null;
        } catch (Throwable t) { return null; }
        finally { try { if (rs != null) rs.closeRecordStore(); } catch (Throwable ignored) { } }
    }

    static void writeRecord(String name, byte[] b) throws Exception {
        RecordStore rs = RecordStore.openRecordStore(name, true);
        try {
            if (rs.getNumRecords() == 0) rs.addRecord(b, 0, b.length);
            else rs.setRecord(1, b, 0, b.length);
        } finally { rs.closeRecordStore(); }
    }

    static boolean deleteStore(String name) {
        try { RecordStore.deleteRecordStore(name); return true; } catch (Throwable t) { return false; }
    }
}
