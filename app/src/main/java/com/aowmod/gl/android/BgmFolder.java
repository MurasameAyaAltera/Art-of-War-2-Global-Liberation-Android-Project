package com.aowmod.gl.android;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Custom BGM dari folder data: Android/data/com.aowmod.gl.android/files/bgm/
 * Berkas .mid/.midi/.mp3 di folder itu tampil di pengaturan ADVANCED SFX baris
 * Music sesudah BGM bawaan APK (s0..s9), dengan nama berkasnya, tanpa perlu
 * memasukkan lagu ke APK. Pilihan disimpan menurut NAMA berkas (bgm-pilihan.txt
 * di root data), jadi berkas terpilih yang dihapus/diganti jatuh aman ke BGM1.
 *
 * Indeks pilihan game (sfx.lv[22] / a.aj) tetap satu angka: 0..bawaan-1 =
 * s0.. di APK, sesudahnya berkas folder urut nama. Game membuka "/s"+indeks;
 * Res.open menyerahkan indeks folder ke streamForIndex() di sini.
 * Logika murni java.io (tanpa Android) supaya bisa diuji di harness desktop;
 * folder + berkas pilihan disuntikkan Host.initData (atau tes).
 */
public final class BgmFolder {
    public static final int MAX_FOLDER = 50;
    static final int LABEL_MAX = 16;

    private static File dir;
    private static File persistFile;
    private static int builtin = -1;
    private static List<File> tracks = new ArrayList<File>();
    /** Stream terakhir yang diserahkan Res.open adalah berkas folder (untuk fallback bila gagal prepare). */
    private static volatile boolean playingFolder;

    private BgmFolder() { }

    /** Host.log di Android; diam di harness desktop (kelas Host butuh Android). */
    private static void log(String msg) {
        try { Host.log(msg); } catch (Throwable ignored) { }
    }

    public static synchronized void init(File bgmDir, File persist) {
        dir = bgmDir;
        persistFile = persist;
        ensureFolder();
        refresh();
    }

    /** Buat folder bgm/ + README singkat sekali (game/editor pertama dibuka). */
    public static synchronized void ensureFolder() {
        if (dir == null) return;
        try {
            dir.mkdirs();
            File readme = new File(dir, "README.txt");
            if (!readme.isFile()) {
                FileOutputStream out = new FileOutputStream(readme);
                try {
                    out.write(("Custom BGM / BGM kustom\n"
                            + "Taruh berkas .mid, .midi, atau .mp3 di folder ini, lalu pilih di game:\n"
                            + "OPTIONS -> ADVANCED SFX -> baris Music (BGM), geser kiri/kanan.\n"
                            + "Put your .mid, .midi, or .mp3 files in this folder, then pick one in game:\n"
                            + "OPTIONS -> ADVANCED SFX -> Music (BGM) row, press left/right.\n").getBytes("UTF-8"));
                } finally { out.close(); }
            }
        } catch (Throwable t) { log("bgm folder FAIL " + t); }
    }

    /** Pindai ulang folder: .mid/.midi/.mp3 sah (cek magic), urut nama, maks MAX_FOLDER. */
    public static synchronized void refresh() {
        List<File> found = new ArrayList<File>();
        if (dir != null) {
            File[] fs = null;
            try { fs = dir.listFiles(); } catch (Throwable ignored) { }
            if (fs != null) for (File f : fs) if (f.isFile() && supported(f)) found.add(f);
        }
        Collections.sort(found, new Comparator<File>() {
            public int compare(File a, File b) {
                int c = a.getName().compareToIgnoreCase(b.getName());
                return c != 0 ? c : a.getName().compareTo(b.getName());
            }
        });
        if (found.size() > MAX_FOLDER) found = new ArrayList<File>(found.subList(0, MAX_FOLDER));
        tracks = found;
    }

    static boolean supported(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.US);
        boolean midi = n.endsWith(".mid") || n.endsWith(".midi");
        boolean mp3 = n.endsWith(".mp3");
        if (!midi && !mp3) return false;
        byte[] h = head(f);
        return midi ? isMidi(h) : isMp3(h);
    }

    private static byte[] head(File f) {
        byte[] h = new byte[4];
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                int off = 0, n;
                while (off < 4 && (n = in.read(h, off, 4 - off)) > 0) off += n;
                if (off < 4) return new byte[0];
            } finally { in.close(); }
        } catch (Throwable t) { return new byte[0]; }
        return h;
    }

    public static boolean isMidi(byte[] h) {
        return h != null && h.length >= 4 && h[0] == 'M' && h[1] == 'T' && h[2] == 'h' && h[3] == 'd';
    }

    public static boolean isMp3(byte[] h) {
        if (h == null || h.length < 3) return false;
        if (h[0] == 'I' && h[1] == 'D' && h[2] == '3') return true;
        return h.length >= 2 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xE0) == 0xE0;
    }

    /** Jumlah BGM bawaan APK: s0, s1, ... berurutan (maks 10), persis sfx.cnt lama. */
    public static synchronized int builtinCount() {
        if (builtin < 0) {
            builtin = 0;
            while (builtin < 10) {
                InputStream in = BgmFolder.class.getResourceAsStream("/s" + builtin);
                if (in == null) break;
                try { in.close(); } catch (Throwable ignored) { }
                builtin++;
            }
            if (builtin < 1) builtin = 1;
        }
        return builtin;
    }

    /** Tes harness: paksa jumlah bawaan (resource desktop beda). */
    static synchronized void setBuiltinForTest(int n) { builtin = n; }

    public static synchronized int count() { return builtinCount() + tracks.size(); }

    public static synchronized boolean isFolderIndex(int i) { return i >= builtinCount() && i < count(); }

    /** Label baris Music: BGM1.. untuk bawaan, nama berkas (tanpa ekstensi, dipotong rapi) untuk folder. */
    public static synchronized String label(int i) {
        if (i < builtinCount()) return "BGM" + (i + 1);
        int k = i - builtinCount();
        if (k < 0 || k >= tracks.size()) return "BGM1";
        String n = tracks.get(k).getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        if (n.length() > LABEL_MAX) n = n.substring(0, LABEL_MAX - 2) + "..";
        return n;
    }

    /** Stream berkas folder untuk indeks pilihan; null bila indeks bawaan/tidak ada. */
    public static synchronized InputStream streamForIndex(int i) {
        int k = i - builtinCount();
        if (k < 0 || k >= tracks.size()) { playingFolder = false; return null; }
        File f = tracks.get(k);
        try {
            byte[] data = Res.readAll(new FileInputStream(f));
            playingFolder = true;
            log("bgm folder: " + f.getName() + " (" + data.length + " byte)");
            return new ByteArrayInputStream(data);
        } catch (Throwable t) {
            log("bgm folder FAIL " + f.getName() + ": " + t);
            playingFolder = false;
            return null;
        }
    }

    static boolean playingFolder() { return playingFolder; }

    /** Simpan pilihan menurut nama: "s<indeks>" bawaan, "f:<nama berkas>" folder. */
    public static synchronized void persistSelection(int i) {
        if (persistFile == null) return;
        String v;
        int k = i - builtinCount();
        if (k >= 0 && k < tracks.size()) v = "f:" + tracks.get(k).getName();
        else v = "s" + Math.max(0, Math.min(i, builtinCount() - 1));
        try {
            FileOutputStream out = new FileOutputStream(persistFile);
            try { out.write(v.getBytes("UTF-8")); } finally { out.close(); }
        } catch (Throwable t) { log("bgm simpan pilihan FAIL " + t); }
    }

    /**
     * Indeks pilihan yang berlaku sekarang: nama tersimpan dicari di daftar
     * terbaru; berkas hilang/rusak -> BGM1 (0) dan pilihan dibersihkan.
     * Tanpa berkas pilihan, indeks lama (RMS) dipakai apa adanya ter-clamp.
     */
    public static synchronized int resolveSelection(int current) {
        String v = readPersist();
        if (v == null) return clamp(current);
        if (v.startsWith("f:")) {
            String name = v.substring(2);
            for (int k = 0; k < tracks.size(); k++)
                if (tracks.get(k).getName().equals(name)) return builtinCount() + k;
            persistSelection(0);
            return 0;
        }
        if (v.startsWith("s")) {
            try { return clamp(Integer.parseInt(v.substring(1))); }
            catch (NumberFormatException ignored) { return 0; }
        }
        return clamp(current);
    }

    private static int clamp(int i) { return i < 0 || i >= count() ? 0 : i; }

    private static String readPersist() {
        if (persistFile == null || !persistFile.isFile()) return null;
        try {
            String v = new String(Res.readAll(new FileInputStream(persistFile)), "UTF-8").trim();
            return v.length() == 0 ? null : v;
        } catch (Throwable t) { return null; }
    }

    /**
     * Berkas folder gagal diputar (prepare MediaPlayer gagal): jatuh ke BGM1
     * dan putar ulang, jangan diam selamanya. Dipanggil thread audio;
     * menyentuh field game lewat refleksi seperti Host.openEditor.
     */
    public static void onPrepareFailed() {
        if (!playingFolder) return;
        playingFolder = false;
        synchronized (BgmFolder.class) { persistSelection(0); }
        try {
            Class<?> sfx = Class.forName("sfx");
            int[] lv = (int[]) sfx.getDeclaredField("lv").get(null);
            lv[22] = 0;
            Class<?> a = Class.forName("a");
            a.getDeclaredField("aj").setByte(null, (byte) 0);
            Object cv = sfx.getDeclaredField("cv").get(null);
            if (cv != null && a.isInstance(cv)) {
                a.getDeclaredMethod("x").invoke(cv);
                a.getDeclaredMethod("w").invoke(cv);
            }
            log("bgm folder gagal diputar, jatuh ke BGM1");
        } catch (Throwable t) { log("bgm fallback FAIL " + t); }
    }
}
