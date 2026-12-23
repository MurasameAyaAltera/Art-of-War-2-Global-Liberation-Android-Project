package com.aowmaps.tool;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Store editor tertanam: area kerja editor (pengganti "proyek JAR/APK" editor lama).
 * Murni Java dan foldernya diberikan pemanggil, jadi bisa diuji di desktop.
 *
 * Sejak permintaan "Terapkan ke game" (2026-12-23) folder store ini adalah AREA KERJA
 * editor (Android: Host.dir("editor-maps")), BUKAN folder game. Save hanya menulis ke
 * sini; game tetap membaca maps/ yang terakhir diterapkan. Baru applyTo(gameDir)
 * mempublikasikan isi area kerja ke maps/ (byte persis, indeks terakhir), sesudah
 * memvalidasi semuanya; pemanggil lalu menjalankan MapSync. Migrasi: ensureStaging()
 * menginisialisasi area kerja dari maps/ saat pertama kali, jadi tidak ada data hilang.
 *
 * Dua domain, diterbitkan terpisah supaya keadaan antara yang invalid di satu domain (campaign
 * kosong yang baru dibuat) tidak menghalangi simpan domain lain, dan disk selalu berisi himpunan
 * lengkap yang valid:
 *   map      : maps.idx + mapN + miN + mN
 *   campaign : cc/i? + cc/c[k] + cc/m...
 * Commit membangun himpunan lengkap domain itu, memvalidasinya, lalu menyamakan disk dengannya:
 * file berubah ditulis atomik (tmp + rename, indeks terakhir di antara penulisan), file yang tidak
 * ada lagi dihapus sesudahnya (cc/i saat turun ke 1 campaign, mapN terhapus, cc/m lama — tidak ada
 * hantu). Invalid = tidak ada yang diterbitkan, pesan dikembalikan, pekerjaan in-memory utuh.
 * Versi maps.idx naik hanya bila daftar/isi slot custom berubah (edit K saja tidak memasang ulang
 * semua slot); deteksi perubahan untuk RMS adalah hash di MapSync, bukan versi ini.
 */
public final class EditorStore {
    /** Slot Random Map game ini (crk/Maps.RSLOT). */
    public static final int GAME_RANDOM_SLOT = 0;

    private final File dir;
    private final Passability pass;
    private final Runnable afterSave;

    public EditorStore(File dir, Passability pass, Runnable afterSave) {
        this.dir = dir;
        this.pass = pass;
        this.afterSave = afterSave;
    }

    public File dir() { return dir; }

    // ------------------------------------------------------------------ muat

    /** Semua resource editable di folder (maps.idx, mapN, miN, mN, cc/* satu tingkat); .seed/.sync/tmp diabaikan. */
    public LinkedHashMap<String, byte[]> readAll() throws IOException {
        LinkedHashMap<String, byte[]> out = new LinkedHashMap<String, byte[]>();
        File[] fs = dir.listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) {
                if (f.isFile() && JarProject.isMapRes(f.getName())) out.put(f.getName(), read(f));
            }
        }
        File cc = new File(dir, "cc");
        File[] cs = cc.listFiles();
        if (cs != null) {
            Arrays.sort(cs);
            for (File f : cs)
                if (f.isFile() && f.getName().matches("[A-Za-z0-9_]+")) out.put("cc/" + f.getName(), read(f));
        }
        return out;
    }

    /** Proyek game dari folder maps/ (pemanggil sudah memastikan ter-seed). */
    public JarProject load() throws IOException {
        return new JarProject(readAll(), GAME_RANDOM_SLOT);
    }

    // ------------------------------------------------------------------ commit

    /**
     * Simpan domain map ke area kerja editor. Mengembalikan null bila tersimpan
     * (termasuk "tidak ada yang berubah"), selain itu pesan untuk user dan TIDAK ada yang
     * ditulis. Belum berlaku di game sampai applyTo().
     */
    public String commitMaps(JarProject p) {
        try {
            LinkedHashMap<String, byte[]> want = p.buildMapResources(pass, p.version);
            LinkedHashMap<String, byte[]> disk = domain(readAll(), true);
            if (same(want, disk)) return null;                 // tidak berubah: jangan sentuh disk/RMS
            int v = p.version;
            if (customChanged(want, disk)) {                   // daftar/isi slot berubah -> versi naik
                v = p.version + 1;
                byte[] idx = want.get("maps.idx").clone();
                idx[0] = (byte) (v >> 24); idx[1] = (byte) (v >> 16); idx[2] = (byte) (v >> 8); idx[3] = (byte) v;
                want.put("maps.idx", idx);
            }
            publish(want, disk, "maps.idx");
            p.notePublishedMaps(want, v);
            sync();
            return null;
        } catch (IOException e) {
            return msg(e);
        } catch (RuntimeException e) {
            return "Gagal menyimpan map: " + e;
        }
    }

    /**
     * Simpan cc/* ke area kerja editor. Campaign kosong / misi tanpa peta / peta kebesaran /
     * tidak ada campaign sama sekali = belum bisa disimpan (cc/* lama di area kerja tetap),
     * pesan dikembalikan, in-memory tidak dibuang. Begitu valid, commit berikutnya menyimpannya;
     * berlaku di game baru sesudah applyTo().
     */
    public String commitCampaigns(JarProject p, CampaignSet cs) {
        if (cs == null || cs.items.isEmpty())
            return "Belum ada Custom Campaign, jadi belum ada yang bisa disimpan/diterapkan (campaign lama tetap ada).";
        List<String> err = cs.errors();
        if (!err.isEmpty())
            return "Belum bisa disimpan/diterapkan: " + err.get(0) + (err.size() > 1 ? " (+" + (err.size() - 1) + " masalah lain)" : "");
        try {
            LinkedHashMap<String, byte[]> want = cs.toResources();
            LinkedHashMap<String, byte[]> disk = domain(readAll(), false);
            if (same(want, disk)) return null;
            publish(want, disk, CampaignSet.INDEX);
            if (p != null) p.notePublishedCampaigns(want);
            sync();
            return null;
        } catch (IOException e) {
            return msg(e);
        } catch (RuntimeException e) {
            return "Gagal menyimpan campaign: " + e;
        }
    }

    private void sync() {
        if (afterSave != null) afterSave.run();
    }

    private static String msg(IOException e) {
        return e.getMessage() != null ? e.getMessage() : ("Gagal menulis: " + e);
    }

    // ------------------------------------------------------------------ area kerja / Terapkan

    /** Penanda area kerja sudah diinisialisasi dari maps/ game. */
    public static final String STAGING_MARKER = ".staging";

    /**
     * Inisialisasi area kerja dari folder game bila belum pernah (migrasi dari alur lama
     * "simpan langsung berlaku"): salin semua resource editable maps/ -> editor-maps/.
     * Sesudah itu area kerja berdiri sendiri; perubahan pending tidak ditimpa data game.
     */
    public static void ensureStaging(File gameDir, File stagingDir) throws IOException {
        if (new File(stagingDir, STAGING_MARKER).isFile()) return;
        // Terputus di tengah (app ditutup/ANR saat migrasi pertama): berkas yang sudah
        // tersalin persis dilewati, jadi pengulangan melanjutkan, bukan mulai dari nol.
        copyResources(gameDir, stagingDir);
        writeAtomicTo(new File(stagingDir, STAGING_MARKER),
                ("dari maps/ " + System.currentTimeMillis() + "\n").getBytes("UTF-8"), true);
    }

    /** Hasil muat area kerja: proyek + store-nya + peringatan bila area kerja harus diperbaiki. */
    public static final class LoadResult {
        public final EditorStore store;
        public final JarProject project;
        /** Null = bersih; selain itu area kerja lama rusak dan sudah diganti salinan data game. */
        public final String warning;
        LoadResult(EditorStore s, JarProject p, String w) { store = s; project = p; warning = w; }
    }

    /**
     * Muat area kerja, dengan perbaikan diri sekali jalan. Bila area kerja tidak terbaca
     * (mis. migrasi pertama terputus ANR di tengah penulisan, berkas terpotong) TAPI data
     * game di maps/ terbaca, area kerja lama dipindah utuh ke folder saudara
     * "<nama>-rusak-<waktu>" (tidak dihapus, perubahan pending di dalamnya bisa diselamatkan
     * manual) lalu area kerja diinisialisasi ulang dari data game dan dimuat. Tanpa ini,
     * satu berkas area kerja yang rusak membuat editor tidak bisa dibuka selamanya walau
     * data game sehat. Bila data game juga tidak terbaca, kesalahan aslinya dilempar dan
     * tidak ada folder yang disentuh.
     */
    public static LoadResult loadStagingOrRepair(File gameDir, File stagingDir, Passability pass)
            throws IOException {
        ensureStaging(gameDir, stagingDir);
        EditorStore store = new EditorStore(stagingDir, pass, null);
        try {
            return new LoadResult(store, store.load(), null);
        } catch (Throwable stagingError) {
            // Buktikan dulu data game sehat; kalau tidak, jangan sentuh apa pun.
            JarProject gameProject;
            try {
                gameProject = new EditorStore(gameDir, pass, null).load();
            } catch (Throwable gameError) {
                if (stagingError instanceof IOException) throw (IOException) stagingError;
                throw new IOException("Area kerja editor tidak terbaca: " + stagingError);
            }
            File parent = stagingDir.getParentFile();
            File rusak = new File(parent, stagingDir.getName() + "-rusak-" + System.currentTimeMillis());
            if (!stagingDir.renameTo(rusak)) {
                // Rename ditolak (FUSE): salin yang masih bisa dibaca lalu kosongkan area kerja.
                rusak.mkdirs();
                try {
                    for (Map.Entry<String, byte[]> e : store.readAll().entrySet())
                        writeAtomicTo(new File(rusak, e.getKey()), e.getValue(), false);
                } catch (Throwable ignored) { }
                deleteResources(stagingDir);
                new File(stagingDir, STAGING_MARKER).delete();
            }
            ensureStaging(gameDir, stagingDir);
            EditorStore fresh = new EditorStore(stagingDir, pass, null);
            JarProject p;
            try {
                p = fresh.load();
            } catch (Throwable t) {
                p = gameProject;   // salinan baru pun gagal dibaca: pakai proyek game yang terbukti sehat
            }
            return new LoadResult(fresh, p,
                    "Area kerja editor lama tidak terbaca (" + stagingError + "), sudah dipindah ke "
                            + rusak.getName() + " dan diganti salinan data game. "
                            + "Perubahan yang belum diterapkan di area kerja lama tidak ikut.");
        }
    }

    /** Buang perubahan pending: area kerja disamakan lagi dengan folder game saat ini. */
    public static void discardStaging(File gameDir, File stagingDir) throws IOException {
        deleteResources(stagingDir);
        copyResources(gameDir, stagingDir);
        writeAtomicTo(new File(stagingDir, STAGING_MARKER),
                ("buang pending " + System.currentTimeMillis() + "\n").getBytes("UTF-8"), true);
    }

    /** Daftar resource yang beda antara area kerja dan folder game (pending Terapkan).
     *  Ukuran beda = beda tanpa membaca isi; isi hanya dibaca bila ukuran sama. */
    public List<String> pendingDiff(File gameDir) throws IOException {
        LinkedHashMap<String, File> want = listAll(dir);
        LinkedHashMap<String, File> disk = listAll(gameDir);
        List<String> keys = new ArrayList<String>(want.keySet());
        for (String k : disk.keySet()) if (!keys.contains(k)) keys.add(k);
        Collections.sort(keys);
        List<String> out = new ArrayList<String>();
        for (String k : keys) {
            File a = want.get(k), b = disk.get(k);
            if (a == null || b == null || a.length() != b.length()
                    || !Arrays.equals(read(a), read(b))) out.add(k);
        }
        return out;
    }

    /** Peta nama resource -> berkas di folder (tanpa membaca isi), aturan sama readAll(). */
    private static LinkedHashMap<String, File> listAll(File dir) {
        LinkedHashMap<String, File> out = new LinkedHashMap<String, File>();
        File[] fs = dir.listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs)
                if (f.isFile() && JarProject.isMapRes(f.getName())) out.put(f.getName(), f);
        }
        File[] cs = new File(dir, "cc").listFiles();
        if (cs != null) {
            Arrays.sort(cs);
            for (File f : cs)
                if (f.isFile() && f.getName().matches("[A-Za-z0-9_]+")) out.put("cc/" + f.getName(), f);
        }
        return out;
    }

    /**
     * Validasi area kerja untuk Terapkan tanpa menulis apa pun: proyek terbaca, semua map
     * muat batas game, campaign valid (atau memang tidak ada cc/* di kedua folder).
     * Null = siap; selain itu pesan penolakan dan game tidak disentuh.
     */
    public String validateForApply(File gameDir) {
        try {
            JarProject p = load();
            p.buildMapResources(pass, p.version);   // melempar bila map kebesaran/tidak terbaca
            String[] err = new String[1];
            CampaignSet cs = CampaignSet.fromJar(p, err);
            if (cs == null) {
                boolean gameHasCc = false;
                for (String k : new EditorStore(gameDir, pass, null).readAll().keySet())
                    if (CampaignSet.isCampaignRes(k)) { gameHasCc = true; break; }
                if (gameHasCc) return "Custom Campaign di area kerja hilang/rusak"
                        + (err[0] != null ? " (" + err[0] + ")" : "") + "; Terapkan dibatalkan.";
            } else {
                if (cs.items.isEmpty()) return "Belum ada Custom Campaign; Terapkan dibatalkan.";
                List<String> e = cs.errors();
                if (!e.isEmpty()) return "Campaign belum valid: " + e.get(0)
                        + (e.size() > 1 ? " (+" + (e.size() - 1) + " masalah lain)" : "")
                        + "; Terapkan dibatalkan.";
            }
            return null;
        } catch (IOException e) {
            return "Area kerja editor tidak valid: " + msg(e) + "; Terapkan dibatalkan.";
        } catch (RuntimeException e) {
            return "Area kerja editor tidak valid: " + e + "; Terapkan dibatalkan.";
        }
    }

    /**
     * Terapkan ke game: validasi dulu semua, lalu publikasikan byte area kerja persis ke
     * folder game (file isi dulu, maps.idx + cc/i terakhir, penghapusan sesudahnya).
     * Mengembalikan daftar file yang berubah; melempar IOException berisi pesan penolakan
     * bila validasi gagal (game tidak disentuh) atau penulisan gagal di tengah.
     * Sinkronisasi RMS/cache (MapSync) tanggung jawab pemanggil sesudah ini berhasil.
     */
    public List<String> applyTo(File gameDir) throws IOException {
        String err = validateForApply(gameDir);
        if (err != null) throw new IOException(err);
        LinkedHashMap<String, byte[]> want = readAll();
        EditorStore game = new EditorStore(gameDir, pass, null);
        LinkedHashMap<String, byte[]> disk = game.readAll();
        List<String> changed = pendingDiff(gameDir);
        if (changed.isEmpty()) return changed;
        // dua domain, indeks masing-masing terakhir di antara penulisan domainnya
        game.publish(domain(want, true), domain(disk, true), "maps.idx");
        game.publish(domain(want, false), domain(disk, false), CampaignSet.INDEX);
        return changed;
    }

    private static void copyResources(File from, File to) throws IOException {
        LinkedHashMap<String, byte[]> all = new EditorStore(from, null, null).readAll();
        for (Map.Entry<String, byte[]> e : all.entrySet()) {
            File dest = new File(to, e.getKey());
            // Sudah tersalin persis (migrasi terputus lalu dilanjutkan): lewati.
            if (dest.isFile() && dest.length() == e.getValue().length
                    && Arrays.equals(read(dest), e.getValue())) continue;
            // Tanpa fsync per berkas: 61 berkas di Android/data (FUSE) dengan
            // getFD().sync() satu-satu di main thread membuat buka editor pertama
            // sesudah update ANR di HP (2026-12-23). Rename tmp tetap atomik;
            // penanda .staging ditulis terakhir DENGAN fsync, jadi migrasi yang
            // belum tuntas tidak pernah dianggap selesai.
            writeAtomicTo(dest, e.getValue(), false);
        }
    }

    private static void deleteResources(File dir) {
        List<File> fs = new ArrayList<File>();
        File[] a = dir.listFiles(); if (a != null) Collections.addAll(fs, a);
        File[] b = new File(dir, "cc").listFiles(); if (b != null) Collections.addAll(fs, b);
        for (File f : fs) {
            String rel = f.getParentFile().equals(dir) ? f.getName() : "cc/" + f.getName();
            if (f.isFile() && (JarProject.isMapRes(rel) || CampaignSet.isCampaignRes(rel))) f.delete();
        }
    }

    private static void writeAtomicTo(File f, byte[] bytes, boolean sync) throws IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs())
            throw new IOException("Tidak bisa membuat folder " + parent);
        File tmp = new File(parent, f.getName() + ".tmp");
        FileOutputStream o = new FileOutputStream(tmp);
        try { o.write(bytes); o.flush(); if (sync) o.getFD().sync(); } finally { o.close(); }
        if (!tmp.renameTo(f)) {
            if (f.exists() && !f.delete()) { tmp.delete(); throw new IOException("Tidak bisa menulis " + f.getName()); }
            if (!tmp.renameTo(f)) { tmp.delete(); throw new IOException("Tidak bisa menulis " + f.getName()); }
        }
    }

    // ------------------------------------------------------------------ disk

    private static LinkedHashMap<String, byte[]> domain(LinkedHashMap<String, byte[]> all, boolean maps) {
        LinkedHashMap<String, byte[]> out = new LinkedHashMap<String, byte[]>();
        for (Map.Entry<String, byte[]> e : all.entrySet())
            if (maps ? JarProject.isMapRes(e.getKey()) : CampaignSet.isCampaignRes(e.getKey()))
                out.put(e.getKey(), e.getValue());
        return out;
    }

    private static boolean same(Map<String, byte[]> a, Map<String, byte[]> b) {
        if (!a.keySet().equals(b.keySet())) return false;
        for (Map.Entry<String, byte[]> e : a.entrySet())
            if (!Arrays.equals(e.getValue(), b.get(e.getKey()))) return false;
        return true;
    }

    /** True bila maps.idx (selain versi) atau file mapN mana pun beda — edit K1..K7 saja tidak dihitung. */
    private static boolean customChanged(Map<String, byte[]> want, Map<String, byte[]> disk) {
        List<String> keys = new ArrayList<String>(want.keySet());
        for (String k : disk.keySet()) if (!keys.contains(k)) keys.add(k);
        for (String k : keys) {
            if (!k.equals("maps.idx") && !k.matches("map[0-9]+")) continue;
            if (!Arrays.equals(want.get(k), disk.get(k))) return true;
        }
        return false;
    }

    /**
     * Samakan disk dengan {@code want} untuk domain ini. Urutan: file isi dulu, indeks terakhir
     * di antara penulisan, penghapusan sesudah indeks (indeks baru tidak pernah menunjuk file yang
     * sudah dihapus; cc/i dihapus pertama di antara penghapusan supaya game tidak membaca daftar
     * lama yang metanya hilang). File yang byte-nya sama tidak ditulis ulang.
     */
    private void publish(LinkedHashMap<String, byte[]> want, LinkedHashMap<String, byte[]> disk,
                         String index) throws IOException {
        List<String> writes = new ArrayList<String>();
        for (String k : want.keySet())
            if (!k.equals(index) && !Arrays.equals(want.get(k), disk.get(k))) writes.add(k);
        Collections.sort(writes);
        if (want.containsKey(index) && !Arrays.equals(want.get(index), disk.get(index))) writes.add(index);
        for (String k : writes) writeAtomic(k, want.get(k));
        List<String> deletes = new ArrayList<String>();
        for (String k : disk.keySet()) if (!want.containsKey(k)) deletes.add(k);
        Collections.sort(deletes);
        if (deletes.remove(index)) deletes.add(0, index);
        for (String k : deletes) {
            File f = new File(dir, k);
            if (f.exists() && !f.delete()) throw new IOException("Tidak bisa menghapus " + k + " lama");
        }
    }

    private void writeAtomic(String name, byte[] bytes) throws IOException {
        File f = new File(dir, name);
        File parent = f.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs())
            throw new IOException("Tidak bisa membuat folder " + parent);
        File tmp = new File(parent, f.getName() + ".tmp");
        FileOutputStream o = new FileOutputStream(tmp);
        try {
            o.write(bytes);
            o.flush();
            o.getFD().sync();
        } finally {
            o.close();
        }
        if (!tmp.renameTo(f)) {                 // rename menimpa di Linux/Android; cadangan bila ditolak
            if (f.exists() && !f.delete()) { tmp.delete(); throw new IOException("Tidak bisa menulis " + name); }
            if (!tmp.renameTo(f)) { tmp.delete(); throw new IOException("Tidak bisa menulis " + name); }
        }
    }

    private static byte[] read(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream((int) Math.min(f.length(), 1 << 20));
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            in.close();
        }
    }
}
