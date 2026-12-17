package com.aowmod.gl.android;

import java.lang.reflect.Field;

import javax.microedition.lcdui.Bridge;

/**
 * Interpolasi posisi unit untuk animasi gerak 60 fps. Hanya posisi GAMBAR yang diubah; state game tidak disentuh.
 *
 * Game memindahkan unit sekali per tick (~100 ms, beberapa piksel sekali lompat). e.d(III)V (gambar satu unit) memanggil
 * {@link #x}/{@link #y} (lewat Bridge, dipasang tools/UnitSmoothPatch): posisi dunia = petak*30 + offset. Bila posisinya
 * berubah, gambar meluncur dari posisi yang sedang tampil ke posisi baru selama kira-kira satu tick (tertinggal maksimum
 * satu tick dari logika). Hanya di layar peta tanpa popup, atau dengan menu perintah unit (e.aL=145) / menu bangunan (e.aL=135..137) / konfirmasi demolish (e.aL=139) terbuka
 * (eQ=1) dan bila opsi grafis halus game (a.bi) aktif.
 * Semua dipanggil dari thread game.
 */
public final class UnitSmooth {
    private static final int CMD_MENU = 145;     // e.aL menu perintah unit
    private static final int DEMOLISH_DLG = 139;   // e.aL dialog "Demolish this building?" (digambar game lewat jalur popup yang sama)
    private static final int BLD_MENU_LO = 135, BLD_MENU_HI = 137;   // e.aL menu bangunan (produksi unit, bangun gedung, upgrade)
    private static final int N = 128;            // id unit 1..100
    private static final long MIN_MS = 60, MAX_MS = 200, DEF_MS = 100;
    private static final long STALE_MS = 300;    // lama tidak digambar (di luar layar, pause): langsung ke posisi asli
    private static final int SNAP_PX = 24;       // lompatan lebih besar (id dipakai unit lain): tanpa interpolasi

    /** Satu sumbu (x atau y) untuk semua unit. */
    static final class Axis {
        private final int[] from = new int[N], to = new int[N];
        private final long[] start = new long[N], dur = new long[N], seen = new long[N];

        /** Posisi dunia yang ditampilkan untuk unit id yang posisi aslinya w pada waktu now (ms). */
        int at(int id, int w, long now) {
            if (seen[id] == 0 || now - seen[id] > STALE_MS || Math.abs(w - to[id]) > SNAP_PX) {
                from[id] = to[id] = w; start[id] = now; dur[id] = DEF_MS;
            } else if (w != to[id]) {
                long gap = now - start[id];                       // jarak ke perubahan sebelumnya = lama satu langkah
                from[id] = shown(id, now);
                dur[id] = from[id] == to[id] && gap > MAX_MS ? DEF_MS : Math.max(MIN_MS, Math.min(MAX_MS, gap));
                to[id] = w; start[id] = now;
            }
            seen[id] = now;
            int v = shown(id, now);
            if (v != to[id]) movingUntil = now + dur[id];
            return v;
        }

        private int shown(int id, long now) {
            long t = now - start[id];
            if (t >= dur[id]) return to[id];
            return from[id] + Math.round((to[id] - from[id]) * (float) t / dur[id]);
        }
    }

    private static final Axis AX = new Axis(), AY = new Axis();
    private static volatile long movingUntil;

    private static Class<?> cls;
    private static Field fA, fEQ, fBI, fAL, fH, fHI, fHJ;

    private static long now() { return System.nanoTime() / 1000000L; }

    /** True selama masih ada unit yang gambarnya sedang meluncur (dipakai untuk meminta frame tambahan). */
    static boolean moving() { return now() < movingUntil && state() != null; }

    /** Objek peta (e.i) bila interpolasi boleh jalan, selain itu null. */
    private static Object state() {
        try {
            Object a = Bridge.current();
            if (a == null) return null;
            if (a.getClass() != cls) {
                Class<?> c = a.getClass();
                fA = field(c, "A"); fEQ = field(c, "eQ"); fBI = field(c, "bi");
                Class<?> ec = fA.getType();
                fAL = field(ec, "aL"); fH = field(ec, "i");
                fHI = field(fH.getType(), "i"); fHJ = field(fH.getType(), "j");
                cls = c;
            }
            if (fEQ.getByte(a) != 1 || !fBI.getBoolean(a)) return null;
            Object e = fA.get(a);
            if (e == null) return null;
            short al = fAL.getShort(e);
            // -1 = tanpa popup; 145 = menu perintah unit 1/3/7/9 (dipindah ke HUD oleh Touch); 135..137 = menu bangunan (produksi/bangun/upgrade).
            // Pada semuanya game menggambar ulang dunia (e.U) DAN popup (e.o) di setiap e.a(true), termasuk frame tambahan PanCam.idleFrame,
            // jadi unit di belakang popup boleh diinterpolasi (diukur di simulator: e.U 20x/dtk dengan aL=136 sama seperti aL=-1).
            // Dialog lain (mis. pesan, konfirmasi) tetap dikecualikan.
            return al != -1 && al != CMD_MENU && al != DEMOLISH_DLG && (al < BLD_MENU_LO || al > BLD_MENU_HI) ? null : fH.get(e);
        } catch (Throwable t) { return null; }
    }

    private static Field field(Class<?> c, String n) throws Exception {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    /** Koordinat gambar x unit id: sx = posisi petak di layar, off = geseran piksel milik game. Hasil asli = sx + off. */
    public static int x(int sx, int off, int id) {
        Object h = state();
        if (h == null || id < 0 || id >= N) return sx + off;
        try {
            int cam = fHI.getByte(h) * 30;
            return AX.at(id, cam + sx + off, now()) - cam;
        } catch (Throwable t) { return sx + off; }
    }

    public static int y(int sy, int off, int id) {
        Object h = state();
        if (h == null || id < 0 || id >= N) return sy + off;
        try {
            int cam = fHJ.getByte(h) * 20;
            return AY.at(id, cam + sy + off, now()) - cam;
        } catch (Throwable t) { return sy + off; }
    }
}
