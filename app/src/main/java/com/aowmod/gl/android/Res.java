package com.aowmod.gl.android;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Pengganti Class.getResourceAsStream untuk kode game (dipasang lewat tools/RewriteResources.java).
 * Stream resource di Android bisa mengembalikan pembacaan parsial; game J2ME mengira
 * satu read(byte[]) selalu penuh, sehingga gambar/data terpotong dan game macet.
 * Di sini seluruh resource dibaca penuh ke memori, jadi read() dan available() akurat seperti di J2ME.
 *
 * Map Editor tertanam: sesudah maps/ di-seed (penanda .seed, MapSync.ensureSeeded), himpunan
 * yang bisa diedit (maps.idx, map[0-9]+, mi[0-9]+, m[0-9]+, cc/*) dibaca HANYA dari
 * Host.dir("maps") — otoritatif, bukan sparse+fallback. Fallback akan menghidupkan lagi
 * peta/campaign yang dihapus editor (jebakan paling nyata: satu custom campaign tidak
 * menulis cc/i, jadi fallback APK mengembalikan campaign kedua bawaan). Berkas tidak ada =
 * null, persis seperti resource tidak ada. Semua nama lain selalu dari APK. Sebelum .seed
 * ada, perilaku lama persis (semua dari APK), jadi instalasi yang tidak pernah membuka
 * editor tidak berubah sama sekali.
 */
public final class Res {
    private Res() { }

    public static InputStream open(Class<?> c, String name) {
        // Custom BGM folder data: game membuka "/s"+indeks pilihan; indeks
        // sesudah BGM bawaan APK (s0..) adalah berkas bgm/ (.mid/.mp3).
        if (name != null && name.length() >= 3 && name.startsWith("/s")) {
            try {
                int idx = Integer.parseInt(name.substring(2));
                InputStream bgm = BgmFolder.streamForIndex(idx);
                if (bgm != null) return bgm;
            } catch (NumberFormatException ignored) { }
        }
        String rel = editable(c, name);
        if (rel != null) {
            File maps = null;
            try { maps = Host.dir("maps"); } catch (Throwable ignored) { }   // host belum init: jalur APK lama
            if (maps != null && new File(maps, ".seed").isFile()) {
                File f = new File(maps, rel);
                if (!f.isFile()) return null;
                try { return new ByteArrayInputStream(readAll(new FileInputStream(f))); }
                catch (IOException e) {
                    Host.log("res overlay FAIL " + name + ": " + e);
                    return null;   // .seed ada tapi berkas tidak terbaca: jangan diam-diam kembali ke APK
                }
            }
        }
        InputStream in = c.getResourceAsStream(name);
        if (in == null) return null;
        try {
            return new ByteArrayInputStream(readAll(in));
        } catch (IOException e) {
            Host.log("res read FAIL " + name + ": " + e);
            return null;
        }
    }

    /** Byte resource APK apa adanya (melewati overlay), untuk seed/reset MapSync. rel tanpa slash awal. */
    static byte[] bundled(String rel) {
        InputStream in = Res.class.getResourceAsStream("/" + rel);
        if (in == null) return null;
        try { return readAll(in); } catch (IOException e) { Host.log("res bundled FAIL " + rel + ": " + e); return null; }
    }

    static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(1024, 8192));
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            try { in.close(); } catch (IOException ignored) { }
        }
    }

    /** Nama relatif overlay bila name termasuk himpunan editable yang bersih, selain itu null.
     *  Nama game ada yang absolut ("/maps.idx", "/cc/i") dan relatif paket default ("mi0", "m3"). */
    static String editable(Class<?> c, String name) {
        if (name == null) return null;
        String s = name;
        if (s.startsWith("/")) s = s.substring(1);
        else if (c != null && c.getPackage() != null && c.getPackage().getName().length() > 0)
            s = c.getPackage().getName().replace('.', '/') + "/" + s;
        return editableRel(s) ? s : null;
    }

    /** Sanitasi + keanggotaan himpunan editable untuk nama relatif (tanpa slash awal). */
    static boolean editableRel(String s) {
        if (s == null || s.length() == 0 || s.indexOf('\\') >= 0 || s.indexOf(':') >= 0
                || s.startsWith("/") || s.startsWith(".") || s.indexOf("/.") >= 0 || s.indexOf("..") >= 0)
            return false;
        if (s.equals("maps.idx")) return true;
        if (s.startsWith("cc/")) {
            String rest = s.substring(3);
            if (rest.length() == 0 || rest.indexOf('/') >= 0) return false;   // cc/ satu tingkat, seperti game sekarang
            for (int i = 0; i < rest.length(); i++) {
                char ch = rest.charAt(i);
                if (!(ch >= 'a' && ch <= 'z' || ch >= 'A' && ch <= 'Z' || ch >= '0' && ch <= '9' || ch == '_' || ch == '-' || ch == '.')) return false;
            }
            return true;
        }
        return digits(s, "map") || digits(s, "mi") || digits(s, "m");
    }

    private static boolean digits(String s, String prefix) {
        if (!s.startsWith(prefix) || s.length() == prefix.length()) return false;
        for (int i = prefix.length(); i < s.length(); i++) if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        return true;
    }
}
