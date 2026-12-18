/** Auto Siege unit pemain (default package, ikut jar game; dipasang oleh AutoSiegePatch).
 *  Offset array unit F: x=0, y=101, hp=1616, tujuan=1717/1818, target=1919, tipe=2323, flag=2929 (32=minta ganti mode, 64=sedang), jumlah waypoint=4545. */
public final class zs {
    private static final String STORE = "aow2siege";             // pilihan OPTIONS: 1 byte, 1 = Auto Siege
    private static boolean enabled = load();                      // bawaan: Manual Siege (seperti asli)

    private static boolean load() {
        try {
            javax.microedition.rms.RecordStore st = javax.microedition.rms.RecordStore.openRecordStore(STORE, true);
            try {
                if (st.getNumRecords() == 0) return false;
                byte[] b = st.getRecord(1);
                return b != null && b.length > 0 && b[0] == 1;
            } finally { st.closeRecordStore(); }
        } catch (Throwable t) { return false; }
    }

    public static String name() { return enabled ? "AUTO SIEGE" : "MANUAL SIEGE"; }

    /** Baris OPTIONS ditekan: ganti mode. Unit yang sedang siege tetap siege (dianggap manual). */
    public static void toggle() {
        enabled = !enabled;
        java.util.Arrays.fill(auto, false);
        java.util.Arrays.fill(ordered, false);
        try {
            javax.microedition.rms.RecordStore st = javax.microedition.rms.RecordStore.openRecordStore(STORE, true);
            try {
                byte[] b = { (byte) (enabled ? 1 : 0) };
                if (st.getNumRecords() == 0) st.addRecord(b, 0, 1); else st.setRecord(1, b, 0, 1);
            } finally { st.closeRecordStore(); }
        } catch (Throwable t) { }
    }

    private static final int LEAVE_TICKS = 30;   // tick tanpa musuh sebelum batal siege (~3 dtk)
    private static final int STUCK_TICKS = 30;   // perintah gerak dianggap selesai bila unit diam selama ini
    private static final boolean[] auto = new boolean[256];      // siege ini dibuat otomatis
    private static final boolean[] ordered = new boolean[256];   // sedang menjalankan perintah gerak pemain
    private static final int[] quiet = new int[256], still = new int[256], last = new int[256];
    public static int log;

    /** Jangkauan serang mode siege, 0 bila unit ini tidak perlu diperiksa. */
    public static int range(byte[] F, int u, byte[] r, short[] s, byte[][] Q) {
        if (!enabled) return 0;
        u &= 255;
        int t = F[2323 + u], g = r[s[52] + t];
        if (g < 0 || (F[2929 + u] & 96) != 0) return 0;
        if (g < t && !auto[u]) return 0;          // siege manual: jangan disentuh
        return Q[3][Math.max(t, g)];
    }

    public static void apply(byte[] F, int u, byte[] r, short[] s, boolean enemy) {
        u &= 255;
        int t = F[2323 + u];
        boolean mobile = r[s[52] + t] > t;
        if (ordered[u]) {
            int pos = (F[u] & 255) << 8 | (F[101 + u] & 255);
            still[u] = pos == last[u] ? still[u] + 1 : 0;
            last[u] = pos;
            if (F[4545 + u] == 0 && (F[u] == F[1717 + u] && F[101 + u] == F[1818 + u] || still[u] >= STUCK_TICKS)) ordered[u] = false;
        }
        boolean moving = ordered[u] || F[4545 + u] > 0;
        if (mobile) {
            auto[u] = false;
            if (enemy && !moving) { F[2929 + u] |= 32; auto[u] = true; quiet[u] = 0; log++; }
        } else {
            quiet[u] = enemy ? 0 : quiet[u] + 1;
            if (moving || quiet[u] >= LEAVE_TICKS) { F[2929 + u] |= 32; quiet[u] = 0; log++; }
        }
    }

    /** Tombol siege (cancel=0) / batal siege (cancel=1) untuk satu unit terseleksi: pemain mengambil alih. */
    public static void button(int u, int cancel) {
        u &= 255; auto[u] = false;
    }

    /** Perintah gerak/serang pemain. target == 0 berarti gerak ke tanah. */
    public static void order(int u, int target) {
        u &= 255;
        if (target == 0) { ordered[u] = true; still[u] = 0; last[u] = -1; }
        else if (target == 255) auto[u] = false;   // tembak misil: siege dianggap milik pemain
    }
}
