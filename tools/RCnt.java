package crk;

/** Jumlah bangunan musuh Random Map (setting 1..100). Sampai 50 = perilaku lama. */
public final class RCnt {
    private RCnt() {}

    public static int cnt(int area, int want) {
        int base = Math.max(12, Math.min(46, area / 110));
        if (want <= 50) return base;
        int t = 46 + (want - 50) * 54 / 50;      // 51..100 -> 47..100
        int fit = Math.min(100, area / 80);      // kepadatan maks per peta
        return Math.max(base, Math.min(t, fit));
    }
}
