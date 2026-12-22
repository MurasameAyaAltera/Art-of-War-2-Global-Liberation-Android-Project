package com.aowmod.gl.android;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.CRC32;

/**
 * Pemilihan root data + migrasi RMS sekali jalan, murni Java (tanpa Android) supaya bisa
 * diuji desktop dengan folder sementara (tools/test/MapSyncTest.java). Host yang menentukan
 * folder internal/eksternal dan kelayakan eksternal; di sini hanya aturan datanya.
 *
 * Root normal = Android/data/com.aowmod.gl.android/files/ (getExternalFilesDir), supaya
 * save (rms/) dan map editor (maps/) bisa dilihat/disalin pemain. Fallback internal UTUH
 * (satu root per proses, bukan per berkas) bila eksternal tidak layak. Tanpa izin apa pun.
 *
 * Aturan migrasi (jangan dilonggarkan diam-diam):
 *  - Eksternal sudah berisi *.rms atau punya penanda .migrated -> eksternal MENANG, tidak
 *    ditimpa/digabung. Penanda itulah yang membuat store yang sengaja dihapus game
 *    (deleteRecordStore) tidak bangkit lagi dari internal lama.
 *  - Eksternal kosong + internal berisi -> salin SELURUH *.rms ke rms.tmp-<waktu>, verifikasi
 *    jumlah+ukuran+CRC32, rename jadi rms, tulis .migrated. Internal TIDAK dihapus
 *    (cadangan). Gagal di titik mana pun -> buang tmp, pakai internal sesi ini, coba lagi
 *    boot berikutnya (penanda belum ditulis).
 *  - Anti split-brain: penanda internal .root-state mencatat root terakhir. Eksternal pernah
 *    dipakai lalu tidak layak -> sesi itu jalan di internal dengan flag fallbackDirty
 *    (jangan crash, jangan blokir pemain). Eksternal layak lagi -> himpunan rms INTERNAL
 *    (yang terakhir dimainkan) menang UTUH: rms eksternal lama dipindah ke rms.bak-<waktu>
 *    dulu, tidak pernah digabung per berkas (profil<->slot<->save saling menunjuk; gabungan
 *    bisa menghidupkan save untuk peta yang sudah diganti). maps/ eksternal dibiarkan
 *    (editor di sesi fallback yang sangat jarang tidak menimpa map eksternal).
 */
public final class DataRoot {
    public interface Log { void log(String s); }

    private DataRoot() { }

    /** Pilih root untuk proses ini. external=null berarti tidak layak (tidak ada/tidak bisa ditulis). */
    public static File choose(File internal, File external, Log log) {
        internal.mkdirs();
        String state = readText(new File(internal, ".root-state"));
        boolean wasExternal = state != null && state.startsWith("external");
        boolean dirty = state != null && state.indexOf("fallbackDirty") >= 0;
        if (external == null) {
            if (wasExternal || dirty) {
                writeText(new File(internal, ".root-state"), "external fallbackDirty " + System.currentTimeMillis());
                log.log("data: eksternal tidak layak, sesi ini internal (fallbackDirty)");
            } else {
                writeText(new File(internal, ".root-state"), "internal " + System.currentTimeMillis());
                log.log("data: eksternal tidak layak, internal");
            }
            return internal;
        }
        external.mkdirs();
        File extRms = new File(external, "rms"), intRms = new File(internal, "rms");
        File marker = new File(external, ".migrated");
        try {
            if (dirty) {
                // Sesi fallback terakhir bermain di internal: himpunan itu yang menang, utuh.
                if (rmsFiles(intRms).length > 0) {
                    if (extRms.isDirectory() && rmsFiles(extRms).length > 0) {
                        File bak = new File(external, "rms.bak-" + System.currentTimeMillis());
                        if (!extRms.renameTo(bak)) throw new IOException("rename rms lama ke " + bak.getName() + " gagal");
                        log.log("data: rms eksternal lama -> " + bak.getName());
                    } else deleteTree(extRms);
                    copyRmsWhole(intRms, external);
                    log.log("data: fallback selesai, rms internal (terakhir dimainkan) dipakai utuh");
                }
                writeText(marker, "fallback " + System.currentTimeMillis());
            } else if (rmsFiles(extRms).length > 0 || marker.isFile()) {
                if (!marker.isFile()) writeText(marker, "external-wins " + System.currentTimeMillis());
            } else if (rmsFiles(intRms).length > 0) {
                deleteTree(extRms);   // kosong/sisa tmp; copyRmsWhole me-rename tmp jadi rms
                int n = copyRmsWhole(intRms, external);
                writeText(marker, "migrated " + n + " rms " + System.currentTimeMillis());
                log.log("data: migrasi " + n + " store RMS internal -> eksternal (internal ditinggal sebagai cadangan)");
            } else {
                writeText(marker, "fresh " + System.currentTimeMillis());
            }
        } catch (Exception e) {
            log.log("data: migrasi GAGAL (" + e + "), sesi ini internal, dicoba lagi boot berikutnya");
            return internal;   // .root-state tidak diubah: boot berikutnya mengulang dari keadaan yang sama
        }
        writeText(new File(internal, ".root-state"), "external " + System.currentTimeMillis());
        return external;
    }

    static File[] rmsFiles(File dir) {
        File[] fs = dir == null ? null : dir.listFiles();
        if (fs == null) return new File[0];
        java.util.ArrayList<File> out = new java.util.ArrayList<File>();
        for (File f : fs) if (f.isFile() && f.getName().endsWith(".rms")) out.add(f);   // *.rms.tmp (tulisan terputus) tidak ikut
        return out.toArray(new File[0]);
    }

    /** Salin seluruh *.rms src ke rootDst/rms lewat folder tmp + verifikasi + rename. rootDst/rms harus belum ada. */
    private static int copyRmsWhole(File src, File rootDst) throws IOException {
        File[] fs = rmsFiles(src);
        File tmp = new File(rootDst, "rms.tmp-" + System.currentTimeMillis());
        try {
            if (!tmp.mkdirs()) throw new IOException("mkdir " + tmp);
            for (File f : fs) copyFile(f, new File(tmp, f.getName()));
            File[] got = rmsFiles(tmp);
            if (got.length != fs.length) throw new IOException("jumlah rms " + got.length + " != " + fs.length);
            for (File f : fs) {
                File g = new File(tmp, f.getName());
                if (g.length() != f.length() || crc(g) != crc(f)) throw new IOException("verifikasi " + f.getName() + " gagal");
            }
            File dst = new File(rootDst, "rms");
            if (!tmp.renameTo(dst)) throw new IOException("rename tmp -> rms gagal");
            return fs.length;
        } catch (IOException e) {
            deleteTree(tmp);
            throw e;
        }
    }

    static void copyFile(File a, File b) throws IOException {
        FileInputStream in = new FileInputStream(a);
        try {
            FileOutputStream out = new FileOutputStream(b);
            try {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.getFD().sync();
            } finally { out.close(); }
        } finally { in.close(); }
    }

    private static long crc(File f) throws IOException {
        CRC32 c = new CRC32();
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) c.update(buf, 0, n);
        } finally { in.close(); }
        return c.getValue();
    }

    static void deleteTree(File f) {
        if (f == null) return;
        File[] fs = f.listFiles();
        if (fs != null) for (File g : fs) deleteTree(g);
        f.delete();
    }

    private static String readText(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] b = new byte[(int) Math.min(f.length(), 4096)];
                int n = in.read(b);
                return n <= 0 ? "" : new String(b, 0, n, "UTF-8");
            } finally { in.close(); }
        } catch (Exception e) { return null; }
    }

    private static void writeText(File f, String s) {
        try {
            File tmp = new File(f.getPath() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try { out.write(s.getBytes("UTF-8")); out.getFD().sync(); } finally { out.close(); }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (Exception ignored) { }
    }
}
