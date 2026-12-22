package com.aowmaps.tool;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Model map AoW2: daftar map (K1..K7 + maps.idx) dari folder maps/ game (editor tertanam),
 * atau dari arsip JAR/APK yang diimpor (hanya untuk dipilih). Penulisan ke game lewat EditorStore;
 * kelas ini tidak lagi menulis JAR/APK atau mempatch bytecode. */
public class JarProject {
    public static class Entry {
        public int slot, id;
        public String name, file;
        public AowMap map;
        /** Campaign mission index 0..6 when this entry is a campaign mission edited in place (not a maps.idx custom map); else -1. */
        public int campaign = -1;
        public int origBase = -1;
    }

    static final String[] STOCK = {"Ford", "Encircled", "Crater", "Survive!", "Six Bridges", "Warpath", "Breakout",
            "Small Cross", "Two Shores", "Enemy Gates", "Op. Delta", "Save Rogers", "Spider Pass", "Skull Island", "Two Paths"};

    public static final int MAX_SLOTS = 100;

    private final LinkedHashMap<String, byte[]> files = new LinkedHashMap<String, byte[]>();
    /** True when the opened archive is an Android APK (classes.dex instead of .class files). */
    private boolean apk;
    public final List<Entry> maps = new ArrayList<Entry>();
    public int version = 0;
    private int fixedRandomSlot = Integer.MIN_VALUE; // >=-1: proyek game, slot acak dikunci

    /** Arsip impor (JAR J2ME / APK port): hanya dibaca untuk memilih map/campaign. */
    public JarProject(InputStream jar) throws IOException {
        ZipInputStream zi = new ZipInputStream(jar);
        ZipEntry e;
        byte[] buf = new byte[8192];
        while ((e = zi.getNextEntry()) != null) {
            if (e.isDirectory()) continue;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            int n;
            while ((n = zi.read(buf)) > 0) bo.write(buf, 0, n);
            files.put(e.getName(), bo.toByteArray());
        }
        apk = files.containsKey("classes.dex") && !files.containsKey("aow2.class");
        if (apk) {
            // Android port of the game: same resources as the jar (maps.idx, mapN, mN/miN, cc/*), classes are in classes.dex
            if (!files.containsKey("maps.idx") && !files.containsKey("map1"))
                throw new IOException("APK ini bukan port Android Art of War 2 GL (maps.idx / map1 tidak ditemukan)");
        } else if (!files.containsKey("aow2.class") || !files.containsKey("crk/canvas.class"))
            throw new IOException("Not an Art of War 2 GC jar with the crk/canvas loader");
        loadIndex();
    }

    /**
     * Proyek game tertanam: resource editable persis seperti di folder maps/ (maps.idx, mapN, miN, mN, cc/*).
     * Slot acak game ini dikunci (0), tidak ditebak dari indeks.
     */
    public JarProject(LinkedHashMap<String, byte[]> res, int randomSlot) throws IOException {
        files.putAll(res);
        apk = true;
        fixedRandomSlot = randomSlot;
        apkRandomSlot = randomSlot;
        if (!files.containsKey("maps.idx"))
            throw new IOException("maps.idx tidak ada di folder maps game");
        loadIndex();
    }

    /** True when the opened file is the Android APK of the game (edited in place, then re-signed on save). */
    public boolean isApk() {
        return apk;
    }

    private JarProject(boolean standalone) {
    }

    /**
     * Satu peta tanpa proyek (peta misi Custom Campaign yang sedang diedit di canvas).
     */
    public static JarProject single(String name, String file, AowMap map) {
        JarProject p = new JarProject(true);
        Entry e = new Entry();
        e.slot = 0; e.id = 1; e.name = name; e.file = file; e.map = map;
        p.maps.add(e);
        return p;
    }

    /** True when no game JAR is behind this project (see {@link #single}). */
    public boolean isStandalone() {
        return files.isEmpty();
    }

    /** Reads the slot/id/name/file rows of a maps.idx (the maps themselves are not loaded). */
    public static List<Entry> readIndex(byte[] idx) throws IOException {
        List<Entry> out = new ArrayList<Entry>();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(idx));
        in.readInt();
        int n = in.readShort();
        for (int i = 0; i < n; i++) {
            Entry e = new Entry();
            e.slot = in.readShort(); e.id = in.readShort(); e.name = in.readUTF(); e.file = in.readUTF();
            out.add(e);
        }
        return out;
    }

    private void loadIndex() throws IOException {
        byte[] idx = files.get("maps.idx");
        if (idx != null) {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(idx));
            version = in.readInt();
            int n = in.readShort();
            for (int i = 0; i < n; i++) {
                Entry e = new Entry();
                e.slot = in.readShort(); e.id = in.readShort(); e.name = in.readUTF(); e.file = in.readUTF();
                maps.add(e);
            }
        } else {
            for (int i = 1; i <= 15; i++) {
                if (!files.containsKey("map" + i)) continue;
                Entry e = new Entry();
                e.slot = i - 1; e.id = i; e.file = "map" + i;
                e.name = i <= STOCK.length ? STOCK[i - 1] : "Map " + i;
                maps.add(e);
            }
        }
        for (Entry e : maps) {
            byte[] f = files.get(e.file);
            if (f == null) throw new IOException("File map " + e.file + " (" + e.name + ") tidak ada");
            e.map = AowMap.parse(f);
        }
        if (apk && fixedRandomSlot == Integer.MIN_VALUE) detectApkRandomSlot();
        // campaign missions, edited in place: listed first, written back to mi(n) / m(base) (never into maps.idx)
        List<Entry> camp = new ArrayList<Entry>();
        for (int l = 0; l < CAMPAIGN.length; l++) {
            byte[] f = campaignMapFile(l);
            if (f == null) continue;
            try {
                Entry e = new Entry();
                e.slot = -1; e.id = 0; e.name = CAMPAIGN[l]; e.file = "mi" + l; e.campaign = l;
                e.origBase = files.get("mi" + l)[0] & 255;
                e.map = parseMapFile(f);
                camp.add(e);
            } catch (IOException ex) { /* leave this mission out */ }
        }
        maps.addAll(0, camp);
    }

    /** Raw bytes of any resource inside the opened jar (e.g. "i0", "d0", "ml"), or null. */
    public byte[] resource(String name) {
        return files.get(name);
    }

    /** Names of every resource in the opened jar (read-only copy, in jar order). */
    public List<String> resourceNames() {
        return new ArrayList<String>(files.keySet());
    }

    /** Default slot of the mod's random-map generator (crk.Maps.RSLOT) when the jar's loader does not say otherwise. */
    public static final int RANDOM_SLOT = 15;

    /**
     * Slot owned by the random-map generator: crk.Maps.RSLOT read from the jar's own loader (15 in older mod jars, 0 when the
     * random map is moved to the top of the list). The loader skips a normal map stored there and the game rewrites it at play time.
     */
    public int randomSlot() {
        // proyek game: dikunci; arsip impor APK: hasil deteksi indeks; JAR impor: slot acak tidak relevan
        // (hanya daftar untuk dipilih, tidak pernah ditambahi), pakai bawaan lama
        return apk ? apkRandomSlot : RANDOM_SLOT;
    }

    /** True when the jar carries the random-map generator, so {@link #RANDOM_SLOT} must stay free for it. */
    public boolean hasRandomGen() {
        return apk ? apkRandomSlot >= 0 : files.containsKey("crk/RGen.class");
    }

    /**
     * APK only: slot kept free for the random-map generator. The APK has no readable crk/Maps.class, so it is derived from
     * maps.idx: the first slot below 16 that no entry uses while the stock maps sit on the others (slot 0 in the current
     * mod, where the stock maps start at slot 1). -1 = none found (then no slot is reserved).
     */
    private int apkRandomSlot = -1;

    private void detectApkRandomSlot() {
        apkRandomSlot = -1;
        boolean[] used = new boolean[MAX_SLOTS];
        for (Entry e : maps) if (e.campaign < 0 && e.slot >= 0 && e.slot < MAX_SLOTS) used[e.slot] = true;
        int stock = 0;
        for (Entry e : maps) if (e.campaign < 0 && e.id >= 1 && e.id <= 15) stock++;
        if (stock < 15) return;
        // stock maps occupy 15 consecutive slots; the free one next to them (0 or 15) belongs to the random-map generator
        if (!used[0] && used[1]) apkRandomSlot = 0;
        else if (!used[15] && used[14]) apkRandomSlot = 15;
    }

    private boolean reserved(int slot) {
        // slot 99 = stage Custom Campaign di game (e.u 106), tidak boleh jadi map custom
        return slot == 99 || (slot == randomSlot() && hasRandomGen());
    }

    private int freeSlot() {
        boolean[] used = new boolean[MAX_SLOTS];
        for (Entry e : maps) if (e.slot >= 0 && e.slot < MAX_SLOTS) used[e.slot] = true;
        for (int i = 0; i < MAX_SLOTS; i++) if (!used[i] && !reserved(i)) return i;
        throw new IllegalStateException("All 100 map slots are used");
    }

    public Entry add(String name, AowMap map) {
        int slot = freeSlot();
        if (name.length() > 24) name = name.substring(0, 24);
        Entry e = new Entry();
        e.slot = slot; e.id = slot + 1; e.name = name; e.file = "map" + (slot + 1); e.map = map;
        maps.add(e);
        return e;
    }

    /** Resource files of maps deleted in the editor; dropped from the saved jar. */
    private final List<String> removed = new ArrayList<String>();

    /** Stock maps (ids 1..15, wherever their slot is) cannot be deleted: the game installs them itself from its own map1..map15 files. */
    public boolean canRemove(Entry e) {
        return e.id > 15;
    }

    /** Deletes a custom map: it leaves maps.idx and its mapN file is not written to the saved jar. */
    public void remove(Entry e) {
        if (!canRemove(e)) throw new IllegalStateException("Map bawaan tidak bisa dihapus");
        maps.remove(e);
        for (Entry x : maps) if (x.file.equals(e.file)) return;   // file still used by another entry
        removed.add(e.file);
    }

    // ------------------------------------------------------------------ campaign missions

    /** Names of the 7 campaign missions (mission n = resources "mi(n-1)" + the terrain file "m(base)"). */
    public static final String[] CAMPAIGN = {"Pucallpa", "Ucayali Bank", "Miguel Capture", "Outpost", "Slaughter",
            "Siege in Gorge", "The Last Battle"};

    /**
     * Builds a skirmish-format map file ([u16 length][0xFF][terrain+objects+fog of m(base)][mi(level) without its first byte])
     * from a campaign mission. Campaign data is split in two resources: mi(level) = base byte, building list, zones, script, briefing;
     * m(base) = width, height, tileset, terrain runs, objects, fog. A custom map is the same data in one file with base = 0xFF.
     * Returns null when the opened jar has no such mission.
     */
    public byte[] campaignMapFile(int level) {
        byte[] mi = files.get("mi" + level);
        if (mi == null || mi.length < 3) return null;
        int base = mi[0] & 255;
        byte[] m = files.get("m" + base);
        if (m == null || m.length < 5) return null;
        int len = 1 + m.length + (mi.length - 1);
        byte[] out = new byte[len + 2];
        out[0] = (byte) (len >> 8); out[1] = (byte) len;
        out[2] = (byte) 0xFF;
        System.arraycopy(m, 0, out, 3, m.length);
        System.arraycopy(mi, 1, out, 3 + m.length, mi.length - 1);
        return out;
    }

    /**
     * Writes edited campaign missions back: the merged map is split again into m(base) (terrain, objects, fog) and
     * mi(level) (base byte + buildings, zones, script, briefing). Several missions can share one m file (Outpost and
     * Slaughter both use m3); a mission whose terrain changed while another mission still uses the same m file gets
     * a new m file, so the other mission is not altered.
     */
    /** Base m tiap misi kampanye pada build terakhir; dipakai notePublishedMaps sesudah commit sukses. */
    private final HashMap<Integer, Integer> pendingBases = new HashMap<Integer, Integer>();

    private void writeCampaign(Map<String, byte[]> o) {
        pendingBases.clear();
        int nextM = 0;
        for (String k : files.keySet())
            if (k.matches("m[0-9]+")) nextM = Math.max(nextM, Integer.parseInt(k.substring(1)) + 1);
        for (Entry e : maps) {
            if (e.campaign < 0) continue;
            byte[] f = e.map.toBytes();
            int w = f[3] & 255, h = f[4] & 255;
            int nruns = ((f[6] & 255) << 8) | (f[7] & 255);
            int p = 8 + nruns * 2;
            int nobj = ((f[p] & 255) << 8) | (f[p + 1] & 255);
            p += 2 + nobj * 3;
            int end = p + h * ((w - 1) / 32 + 1) * 4;
            byte[] m = Arrays.copyOfRange(f, 3, end);
            byte[] origM = files.get("m" + e.origBase);
            int base = e.origBase;
            if (origM == null || !Arrays.equals(m, origM)) {
                boolean shared = false;
                for (Entry x : maps) if (x != e && x.campaign >= 0 && x.origBase == e.origBase) shared = true;
                if (shared) base = nextM++;
                o.put("m" + base, m);
            }
            byte[] mi = new byte[1 + f.length - end];
            mi[0] = (byte) base;
            System.arraycopy(f, end, mi, 1, f.length - end);
            o.put("mi" + e.campaign, mi);
            pendingBases.put(e.campaign, base);
        }
    }

    /** True when campaign mission {@code level} (0..6) can be read from the opened jar. */
    public boolean hasCampaign(int level) {
        return !isStandalone() && campaignMapFile(level) != null;
    }

    /** Copies campaign mission {@code level} (0..6) into a new custom map slot; the campaign itself is left untouched. */
    public Entry addCampaign(int level, String name) throws IOException {
        byte[] f = campaignMapFile(level);
        if (f == null) throw new IOException("Misi kampanye " + (level + 1) + " tidak ada");
        AowMap m = parseMapFile(f);
        return add(name, m);
    }

    /** Parses and sanity-checks a raw map file (the \"Ekspor map\" output / a mapN resource: [u16 length][map bytes]). */
    public static AowMap parseMapFile(byte[] file) throws IOException {
        if (file == null || file.length < 12) throw new IOException("File terlalu kecil untuk file map");
        AowMap m;
        try {
            m = AowMap.parse(file);
        } catch (RuntimeException ex) {
            throw new IOException("Bukan file map AoW2 yang valid (" + ex.getClass().getSimpleName() + ")");
        }
        if (!m.structured) throw new IOException("Struktur map tidak dikenali (blok bangunan tidak ditemukan)");
        if (m.width < 1 || m.height < 1) throw new IOException("Ukuran map tidak valid");
        return m;
    }

    /** True when any map holds a building with the owner-flip flag (player-owned red-type building). */
    public boolean hasFlippedBuildings() {
        for (Entry e : maps) for (int[] bl : e.map.buildings) if ((bl[3] & AowMap.OWNER_FLIP) != 0 && !AowMap.isWall(bl[0])) return true;
        return false;
    }

    /** Nama resource domain map: maps.idx, mapN, miN, mN. */
    public static boolean isMapRes(String n) {
        return n.equals("maps.idx") || n.matches("(map|mi|m)[0-9]+");
    }

    /**
     * Himpunan LENGKAP domain map seperti harus ada di folder maps/ game: maps.idx (versi idxVersion),
     * semua mapN di indeks, mi0..mi6, dan file mN (yang lama dipertahankan, yang terrain-nya berubah
     * ditulis ulang; misi berbagi base yang berubah dapat mN baru). File map yang dihapus tidak ikut,
     * jadi store bisa menghapusnya dari disk. syncPassability dijalankan ke semua map dulu, persis
     * jalur simpan editor lama. Melempar IOException berisi pesan untuk user bila ada yang tidak valid
     * untuk game (map melebihi batas byte, slot ganda, ...) — pemanggil JANGAN menerbitkan apa pun.
     */
    public LinkedHashMap<String, byte[]> buildMapResources(Passability pass, int idxVersion) throws IOException {
        // entri yang tertinggal di slot acak diabaikan game: pindah ke slot bebas (perilaku editor lama)
        for (Entry e : maps) {
            if (e.campaign >= 0 || !reserved(e.slot)) continue;
            e.slot = freeSlot(); e.id = e.slot + 1; e.file = "map" + (e.slot + 1);
        }
        boolean[] used = new boolean[MAX_SLOTS];
        HashSet<String> names = new HashSet<String>();
        for (Entry e : maps) {
            if (e.map == null) throw new IOException("Map \"" + e.name + "\" tidak terbaca");
            if (e.campaign >= 0) continue;
            if (e.slot < 0 || e.slot >= MAX_SLOTS) throw new IOException("Map \"" + e.name + "\": slot " + e.slot + " di luar 0.." + (MAX_SLOTS - 1));
            if (used[e.slot]) throw new IOException("Dua map memakai slot " + e.slot);
            used[e.slot] = true;
            if (!names.add(e.file)) throw new IOException("Dua map memakai file " + e.file);
            if (!e.file.matches("map[0-9]+")) throw new IOException("Nama file map tidak valid: " + e.file);
        }
        LinkedHashMap<String, byte[]> o = new LinkedHashMap<String, byte[]>();
        // file terrain kampanye yang sudah ada tetap ada (termasuk m lama yang jadi yatim sesudah pemisahan K4/K5)
        for (Map.Entry<String, byte[]> en : files.entrySet())
            if (en.getKey().matches("m[0-9]+")) o.put(en.getKey(), en.getValue());
        ByteArrayOutputStream ib = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(ib);
        d.writeInt(idxVersion);
        int nCustom = 0;
        for (Entry e : maps) if (e.campaign < 0) nCustom++;
        d.writeShort(nCustom);
        for (Entry e : maps) {
            e.map.syncPassability(pass);   // air -> darat (dan objek tambah/hapus) harus mengubah bit blokir juga
            if (e.campaign >= 0) continue;
            byte[] b = e.map.toBytes();
            if (b.length > AowMap.MAX_FILE_BYTES)
                throw new IOException("Map \"" + e.name + "\" " + b.length + " B melebihi batas game "
                        + AowMap.MAX_FILE_BYTES + " B. Kurangi objek/bangunan/skrip/teks dulu.");
            d.writeShort(e.slot); d.writeShort(e.id); d.writeUTF(e.name); d.writeUTF(e.file);
            o.put(e.file, b);
        }
        writeCampaign(o);
        for (Map.Entry<String, byte[]> en : o.entrySet())
            if ((en.getKey().matches("mi[0-9]+") || en.getKey().matches("m[0-9]+")) && en.getValue().length > AowMap.MAX_FILE_BYTES)
                throw new IOException("Misi kampanye (" + en.getKey() + ") " + en.getValue().length
                        + " B melebihi batas game " + AowMap.MAX_FILE_BYTES + " B. Kurangi objek/bangunan/skrip/teks dulu.");
        d.flush();
        o.put("maps.idx", ib.toByteArray());
        return o;
    }

    /**
     * Sesudah domain map berhasil diterbitkan ke disk: baseline in-memory disamakan dengan disk.
     * Wajib, kalau tidak commit kedua dalam sesi yang sama salah (K4 yang dapat m6 akan dapat m7, m8, ...
     * tiap simpan, dan file terhapus bisa bangkit lagi).
     */
    public void notePublishedMaps(Map<String, byte[]> domain, int idxVersion) {
        for (Iterator<String> it = files.keySet().iterator(); it.hasNext();)
            if (isMapRes(it.next())) it.remove();
        files.putAll(domain);
        version = idxVersion;
        removed.clear();
        for (Entry e : maps) {
            Integer b = e.campaign >= 0 ? pendingBases.get(e.campaign) : null;
            if (b != null) e.origBase = b;
        }
    }

    /** Idem untuk cc/*: baseline campaign disamakan dengan yang diterbitkan. */
    public void notePublishedCampaigns(Map<String, byte[]> domain) {
        for (Iterator<String> it = files.keySet().iterator(); it.hasNext();)
            if (CampaignSet.isCampaignRes(it.next())) it.remove();
        files.putAll(domain);
    }
}
