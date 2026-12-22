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
 * Store editor tertanam: folder maps/ game yang otoritatif (pengganti "proyek JAR/APK" editor lama).
 * Murni Java dan foldernya diberikan pemanggil, jadi bisa diuji di desktop; di Android foldernya
 * Host.dir("maps") dan {@code afterSave} memanggil MapSync.syncAfterEditorSave() sisi game.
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
     * Terbitkan domain map + sinkronkan ke game. Mengembalikan null bila berlaku di game
     * (termasuk "tidak ada yang berubah"), selain itu pesan untuk user dan TIDAK ada yang diterbitkan.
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
     * Terbitkan cc/* + sinkronkan. Campaign kosong / misi tanpa peta / peta kebesaran / tidak ada
     * campaign sama sekali = belum berlaku di game (cc/* lama di disk tetap yang dimainkan),
     * pesan dikembalikan, in-memory tidak dibuang. Begitu valid, commit berikutnya menerbitkannya.
     */
    public String commitCampaigns(JarProject p, CampaignSet cs) {
        if (cs == null || cs.items.isEmpty())
            return "Belum ada Custom Campaign, jadi belum ada yang berlaku di game (campaign lama di game tetap ada).";
        List<String> err = cs.errors();
        if (!err.isEmpty())
            return "Belum berlaku di game: " + err.get(0) + (err.size() > 1 ? " (+" + (err.size() - 1) + " masalah lain)" : "");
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
