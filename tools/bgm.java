import com.aowmod.gl.android.BgmFolder;

/**
 * Jembatan Custom BGM folder data ke pengaturan ADVANCED SFX (sfx) di jar.
 * Dipasang tools/BgmFolderPatch.java SEKALI di atas s6r (jar s6s):
 *  - sfx.cnt()      -> cnt()   jumlah pilihan = BGM bawaan APK + berkas bgm/
 *  - sfx.lvText(22) -> label() nama berkas folder, BGM1.. untuk bawaan
 *  - sfx.op()/mu()  -> refresh() pindai ulang folder tiap pengaturan dibuka
 *  - sfx.sv()       -> persist() simpan pilihan menurut nama berkas
 *  - sfx.ld()       -> resolve() pilihan tersimpan dicari lagi; hilang -> BGM1
 *  - c.<init> loop 127 -> -1 (loop tanpa putus, MIDI dan MP3 sama)
 * Berkasnya sendiri dibaca host lewat Res.open("/s"+indeks).
 */
public class bgm {
    public static int cnt() {
        BgmFolder.refresh();
        return BgmFolder.count();
    }

    public static String label(int v) {
        return BgmFolder.label(v);
    }

    /** Pengaturan dibuka: pindai ulang, pilihan yang berkasnya hilang jatuh ke BGM1 dan langsung diganti bunyinya. */
    public static void refresh() {
        BgmFolder.refresh();
        sfx.nb = BgmFolder.count();
        int old = sfx.lv[22];
        int now = BgmFolder.resolveSelection(old);
        sfx.lv[22] = now;
        a.aj = (byte) now;
        if (now != old && sfx.cv instanceof a) {
            ((a) sfx.cv).x();
            ((a) sfx.cv).w();
        }
    }

    public static void persist() {
        BgmFolder.persistSelection(sfx.lv[22]);
    }

    /** Boot: pilihan tersimpan menurut nama mengalahkan indeks RMS lama. */
    public static void resolve() {
        BgmFolder.refresh();
        sfx.nb = BgmFolder.count();
        sfx.lv[22] = BgmFolder.resolveSelection(sfx.lv[22]);
        a.aj = (byte) sfx.lv[22];
    }
}
