package com.aowmod.gl.android;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Canvas;

/**
 * Pan kamera peta per piksel (bukan per petak), tanpa mengubah game.
 *
 * Cara kerja game: dunia digambar ke buffer 270x340 (margin 15 px kiri/kanan, 10 px atas/bawah dari layar 240x320),
 * lalu a.paint() menampilkannya di (-15+Q, -10+R) dan mereset Q/R ke 0. HUD digambar dengan kompensasi -Q/-R, sehingga
 * Q/R harus sudah terpasang SEBELUM game menggambar frame, bukan hanya saat paint.
 *
 * Posisi kamera dalam piksel dunia: X = hi*30 - Q, Y = hj*20 - R. Untuk posisi X tertentu: hi = round(X/30) (digeser lewat
 * rutin scroll asli game e.u/v/w/x, supaya cache objek dan buffer terrain ikut benar) dan sisanya (-15..15 px) masuk ke Q.
 * Vertikal sama, sisa -10..10 px masuk ke R. Selama sisa berada dalam margin buffer, isi layar selalu gambar asli (tanpa strip hitam).
 *
 * Setelah jari diangkat (atau luncuran habis) kamera BERHENTI di posisi piksel terakhirnya (mode M_REST): sisa Q/R tetap
 * dipasang tiap frame, kamera tidak ditarik ke petak terdekat. Mode ini berakhir bila sentuhan baru menggeser lagi, bila layar
 * bukan peta lagi (popup/menu), atau bila game menggeser kamera sendiri (tombol arah, tepi kotak seleksi).
 *
 * Semua perhitungan berjalan di thread game lewat {@link #frameHook}: dipanggil setelah paint frame sebelumnya selesai dan
 * sebelum game menggambar frame berikutnya (lihat Display.repaintFromGame). Bila Idle aktif, waktu tidur game diisi frame
 * tambahan (e.a(true) + a.p()) sehingga gerak kamera 60 fps; fungsi gambar game tidak mengubah state, dan total waktu tidur
 * tidak berubah, jadi kecepatan logika game tetap.
 */
public final class PanCam {
    private static final double FLING_TAU = 240.0;   // ms: peluruhan kecepatan luncur
    private static final double FLING_MIN = 0.02;    // px/ms: di bawah ini luncuran berhenti (kamera diam di posisinya)
    private static final double FLING_START = 0.09;  // px/ms: kecepatan angkat jari minimum agar kamera meluncur
    private static final double FLING_MAX = 4.0;     // px/ms
    private static final double FRAME_NS = 16666667.0;  // jarak frame tambahan (~60 fps)
    // Pembatas kecepatan tampilan (hanya landscape, mapCols > 8): gambar e.a(true) membesar bersama jumlah langkah petak per frame
    // (HP: langkah <= 22 -> 3-7 ms, >= 30 -> 9-13 ms), sehingga geser cepat jatuh ke 41-50 fps. Posisi yang DITAMPILKAN mengejar posisi
    // jari/luncuran paling cepat sebesar ini (px/ms, bebas frame rate): 1,5 px/ms x 16,7 ms = 25 px = <= 1 langkah petak (30 px) per frame.
    private static final double V_LIM_X = 1.5, V_LIM_Y = 1.0;   // px/ms; vertikal petak 20 px
    private static final int MAX_STEPS = 8;          // maksimum langkah petak per frame
    private static final long LEAD_MAX_NS = 14000000L;  // frame tambahan mulai paling awal sebesar ini sebelum slot tampilnya

    private static final int M_IDLE = 0, M_DRAG = 1, M_FLING = 2, M_REST = 3;

    /** Kamera sedang dikendalikan (jari menggeser, meluncur, atau diam di posisi piksel yang bukan kelipatan petak). */
    volatile boolean active;
    /** Kamera diam (tanpa gerak): tidak perlu frame tambahan, cukup frame game biasa dengan Q/R terpasang. */
    private volatile boolean resting;
    /** Sisa pergeseran piksel yang terpasang pada frame terakhir (0 saat diam). */
    volatile int curQ, curR;
    /** Sedang meluncur: sentuhan baru hanya menghentikan luncuran, bukan tap. */
    volatile boolean flinging;
    private volatile boolean smooth = true;

    // ---- masukan jari (thread render) ----
    private final Object lock = new Object();
    private boolean pDrag, pRelease, pStop;
    private double pendX, pendY;

    // ---- state thread game ----
    private int mode;
    private double X, Y, VX, VY;
    private double DX, DY;            // posisi yang ditampilkan (mengejar X/Y dengan batas kecepatan di landscape; sama dengan X/Y bila tanpa batas)
    private boolean clampPending;     // kursor dijepit ke area terlihat setelah kamera selesai mengejar posisi akhir
    private long lastNs;
    private int expHi, expHj;
    private int statSteps, statFrames, statExtra, statSlots, statDrop;
    private long statStartNs;
    private static final int HN = 12;
    private final double[] hT = new double[HN], hX = new double[HN], hY = new double[HN];
    private int hCount, hHead;
    private long cost = 6000000L;
    private static final long COST_MAX_SAMPLE_NS = 30000000L;   // sampel biaya-frame dijepit 30 ms
    private static final long COST_REFRESH_NS = 16000000L;       // biaya di atas ini turun 12,5% per jatah dibuang sampai 16 ms
    // pengaturan waktu frame tambahan: dibagi rata di antara dua frame game berturut-turut.
    // Loop game punya dua fase per 100 ms dengan jarak frame tidak sama (mis. 40 dan 60 ms), jadi jarak diukur per fase.
    private long gameNs;                                      // waktu frame terakhir yang diminta game sendiri
    private final double[] gap = { 50000000.0, 50000000.0 }; // jarak (ns) ke frame game berikutnya, per paritas fase
    private int par;                                          // paritas frame game terakhir
    private boolean inIdle;                                   // sedang menjalankan frame tambahan
    private int kExtra;                                       // jumlah frame tambahan sejak frame game terakhir
    private long hookNs;                                     // durasi hook frame() pada frame tambahan terakhir (langkah petak + Q/R)
    private long statDrawNs, statWaitNs, statHookNs;          // jumlah waktu per bagian frame tambahan (log)
    private long lastPresNs;                                  // saat frame terakhir (game ATAU tambahan) tampil (hook frame)
    private long lastEndNs;                                   // akhir jendela tidur game yang sedang berjalan
    private long workNs = 5000000L;                           // rata-rata kerja game dari bangun tidur sampai frame tampil (EMA)

    // ---- refleksi ----
    private boolean ready;
    private Field fS;
    private Field fAG, fQ, fR, fBI, fEQ, fA, fAL, fAS, fAT, fAU, fAV, fAB, fAC, fH, fHI, fHJ, fHG, fHH, fHP;
    private Method mU, mV, mW, mX, mDraw, mP;

    /** Kamera sedang digeser/meluncur/mengejar (bukan unit saja): GameView memakai interpolasi halus supaya bintik FOG redup tidak berkedip. */
    boolean camMoving() { return active && smooth && !resting && onMap(); }

    final Runnable frameHook = new Runnable() { public void run() { frame(); } };
    final Bridge.Idle idle = new Bridge.Idle() {
        public boolean active() { return (active && smooth && !resting && onMap()) || UnitSmooth.moving(); }   // unit bergerak: frame tambahan walau kamera diam
        public void frame(long budgetMs) { idleFrame(budgetMs); }
    };

    /** True bila game sedang di layar peta (eQ=1); bila belum diketahui dianggap ya. */
    private boolean onMap() {
        try { Object a = Bridge.current(); return !ready || !(a instanceof Canvas) || fEQ.getByte(a) == 1; } catch (Throwable t) { return true; }
    }

    private static Field field(Class<?> c, String n) throws Exception {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    private boolean init(Object a) {
        if (ready) return true;
        if (a == null || !a.getClass().getName().equals("a")) return false;
        try {
            Class<?> ac = a.getClass();
            fS = field(ac, "S");
            fQ = field(ac, "Q"); fR = field(ac, "R"); fBI = field(ac, "bi"); fEQ = field(ac, "eQ"); fA = field(ac, "A");
            Class<?> ec = fA.getType();
            fAL = field(ec, "aL"); fAS = field(ec, "as"); fAT = field(ec, "at"); fAU = field(ec, "au"); fAV = field(ec, "av");
            fAB = field(ec, "aB"); fAC = field(ec, "aC"); fH = field(ec, "i");
            try { fAG = field(ec, "aG"); } catch (Throwable t) { fAG = null; }
            Class<?> hc = fH.getType();
            fHI = field(hc, "i"); fHJ = field(hc, "j"); fHG = field(hc, "g"); fHH = field(hc, "h"); fHP = field(hc, "p");
            mU = ec.getDeclaredMethod("u"); mV = ec.getDeclaredMethod("v"); mW = ec.getDeclaredMethod("w"); mX = ec.getDeclaredMethod("x");
            mDraw = ec.getDeclaredMethod("a", boolean.class);
            mP = ac.getDeclaredMethod("p");
            mU.setAccessible(true); mV.setAccessible(true); mW.setAccessible(true); mX.setAccessible(true);
            mDraw.setAccessible(true); mP.setAccessible(true);
            ready = true;
        } catch (Throwable t) {
            Host.reportError("pan-init", t);
        }
        return ready;
    }

    // ---------------------------------------------------------------- masukan jari (thread render / UI)
    /** Jari baru menyentuh. Bila kamera sedang meluncur, luncuran dihentikan. */
    void touchDown() {
        synchronized (lock) {
            pendX = pendY = 0;
            pDrag = false;
            if (active) pStop = true;
        }
    }

    /** Jari bergeser (piksel game, boleh pecahan). Positif = isi peta ikut ke kanan/bawah. */
    void move(double dx, double dy) {
        Object a = Bridge.current();
        if (!init(a)) return;
        try { smooth = fBI.getBoolean(a); } catch (Throwable ignored) { }
        synchronized (lock) {
            if (!pDrag) { pDrag = true; pRelease = false; }
            pendX += dx; pendY += dy;
            active = true;
            resting = false;
        }
        Bridge.wakeIdle();
    }

    /** Jari diangkat. */
    void up() {
        synchronized (lock) {
            if (!pDrag) return;
            pDrag = false; pRelease = true;
        }
        Bridge.wakeIdle();
    }

    // ---------------------------------------------------------------- popup terbuka saat kamera diam di tengah petak
    /**
     * Popup/menu (e.aL != -1) digambar game SEKALI ke buffer lalu tidak digambar ulang selama terbuka, dan paint() mereset Q/R
     * ke 0 setiap kali. Karena itu selama popup terbuka Q/R dipasang ulang sebelum setiap paint (thread render), sehingga peta
     * di belakang popup tidak melompat. Popup sendiri sudah digambar game dengan kompensasi -Q/-R (seperti HUD), jadi tidak ada patch jar.
     */
    private volatile boolean popupHold;

    /** Thread render, tepat sebelum Canvas.paint() game (di dalam kunci Display). */
    void beforePaint(Object a) {
        if (!ready) return;
        try {
            // popupHold hanya berlaku di layar peta (eQ=1). Layar penuh yang dibuka DARI popup (mis. Info bangunan dari menu bangunan, eQ=0)
            // sama dengan Pause: popupHold masih true dari popup sebelumnya, tetapi Q/R kamera tidak boleh dipasang lagi saat paint
            // (snapshot sudah digeser Q/R oleh Graphics.drawImage; dipasang lagi = seluruh layar Info bergeser sebesar Q/R).
            if (popupHold && fEQ.getByte(a) == 1) { fQ.setInt(a, curQ); fR.setInt(a, curR); }
            else if (screenHold) {
                // layar penuh (pause, peta besar): setelah salinan 2 (lihat Display.showHit) isi S[1] sudah digeser sebesar Q/R, jadi paint memakai Q=R=0;
                // sebelum itu Q/R tetap terpasang agar HUD yang digambar game ikut terkompensasi
                // Layar sudah ditutup (eQ=1) dan game SUDAH menggambar frame peta pertamanya: paint harus memakai Q/R kamera, bukan 0
                // (kalau tidak, satu frame peta tampil bergeser lalu kembali). Sebelum frame peta itu digambar, buffer masih gambar pause: Q=R=0.
                boolean mapNow = mapDrawn && fEQ.getByte(a) == 1;
                boolean shown = Bridge.showHits() > showBase;
                boolean zero = shown && !mapNow;
                fQ.setInt(a, zero ? 0 : curQ); fR.setInt(a, zero ? 0 : curR);
            }
        } catch (Throwable ignored) { }
    }

    /**
     * Layar penuh pengganti peta (pause eQ=0, peta besar eQ=2). Game menyalin buffer layar (S[1]) ke snapshot (S[0]) sebagai latar;
     * salinan itu mengabaikan Q/R, jadi dunia melompat ke batas petak dan HUD (yang digambar dengan kompensasi -Q/-R) bergeser.
     * Selama layar ini terbuka kamera tetap diingat (M_REST); salinan ke snapshot digeser sebesar Q/R (lihat Graphics.drawImage),
     * sehingga latar sama persis dengan tampilan peta sebelumnya, sedangkan menu/peta besar yang digambar di atasnya tetap di tengah (Q=R=0).
     */
    private volatile boolean screenHold;
    /** Setelah layar penuh ditutup: game sudah menggambar frame peta (repaint dari thread game saat eQ=1) tetapi hook frame belum jalan. */
    private volatile boolean mapDrawn;

    /** Dipanggil Display.repaintFromGame (thread game) tepat setelah game selesai menggambar sebuah frame. */
    public static void onGameRepaint() {
        try { PanCam p = inst; Object a = lastA; if (p != null && a != null && p.screenHold && p.fEQ.getByte(a) == 1) p.mapDrawn = true; } catch (Throwable ignored) { }
    }
    private int snapBase, showBase;

    /** Dipasang tiap frame peta: bila game membuka layar penuh, salinan layar ke snapshot yang terjadi saat itu digeser sebesar Q/R terakhir. */
    static volatile PanCam inst; static volatile Object lastA;
    /** True bila game sedang di layar penuh pengganti peta (eQ != 1): hanya di sana salinan ke snapshot adalah latar pause/peta besar. Di peta, rutin scroll game juga menyalin layar. */
    public static boolean fullScreen() {
        try { PanCam p = inst; Object a = lastA; return p != null && a != null && p.fEQ.getByte(a) != 1; } catch (Throwable t) { return false; }
    }

    /** Dipanggil Graphics tepat setelah salinan layar ke snapshot: sisa frame (HUD pause) digambar game tanpa kompensasi Q/R. */
    public static void onSnapshot() { try { PanCam p = inst; Object a = lastA; p.fQ.setInt(a, 0); p.fR.setInt(a, 0); } catch (Throwable ignored) { } }

    /** Pasang lagi Q/R kamera (dipakai saat game mengulang salinan 1 di Peta Besar, mis. zoom -/+: Q/R sudah 0 sejak salinan 2 pertama). */
    public static void restoreQR(int q, int r) { try { PanCam p = inst; Object a = lastA; p.fQ.setInt(a, q); p.fR.setInt(a, r); } catch (Throwable ignored) { } }

    /** Nilai a.eQ (0 pause, 1 peta, 2 peta besar), atau -1 bila belum diketahui. */
    public static int screen() { try { PanCam p = inst; Object a = lastA; return p.fEQ.getByte(a); } catch (Throwable t) { return -1; } }

    /** Geseran sprite e.f(III)V di peta besar: x -= a.Q, y -= a.R hanya bila a.bi && !e.eN. Dipakai Bridge.tileClipH/V supaya klip ubin bingkai sejajar dengan ubinnya. */
    private static java.lang.reflect.Field eNField; private static Class<?> eNCls;
    private static int frameOff(boolean q) {
        try {
            PanCam p = inst; Object a = lastA;
            if (p == null || a == null || !p.fBI.getBoolean(a)) return 0;
            Object e = p.fA.get(a);
            if (e == null) return 0;
            if (e.getClass() != eNCls) { eNCls = e.getClass(); eNField = eNCls.getDeclaredField("eN"); eNField.setAccessible(true); }
            if (eNField.getBoolean(e)) return 0;
            return (q ? p.fQ : p.fR).getInt(a);
        } catch (Throwable t) { return 0; }
    }
    public static int frameQ() { return frameOff(true); }
    public static int frameR() { return frameOff(false); }

    public static String probe() { try { PanCam p = inst; Object a = lastA; return "a.Q=" + p.fQ.getInt(a) + " a.R=" + p.fR.getInt(a); } catch (Throwable t) { return "?"; } }

    private void armSnap(Object a) throws Exception {
        inst = this; lastA = a;
        Object[] arr = (Object[]) fS.get(a);
        Bridge.setSnap((javax.microedition.lcdui.Image) arr[1], (javax.microedition.lcdui.Image) arr[0], curQ, curR);
        snapBase = Bridge.snapHits(); showBase = Bridge.showHits();
    }

    // ---------------------------------------------------------------- thread game
    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }
    private static int clampI(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }

    private void hist(double t, double x, double y) {
        hT[hHead] = t; hX[hHead] = x; hY[hHead] = y;
        hHead = (hHead + 1) % HN;
        if (hCount < HN) hCount++;
    }

    /** Kecepatan kamera (px/ms) dari riwayat ~110 ms terakhir; 0 bila jari sempat diam sebelum diangkat. */
    private void releaseVelocity(double tNow) {
        VX = VY = 0;
        if (hCount < 2) return;
        int newest = (hHead - 1 + HN) % HN;
        double tn = hT[newest];
        if (tNow - tn > 90) return;
        int oldest = newest;
        for (int k = 1; k < hCount; k++) {
            int i = (newest - k + HN) % HN;
            if (tn - hT[i] > 110) break;
            oldest = i;
        }
        double span = tn - hT[oldest];
        if (span < 12) return;
        VX = (hX[newest] - hX[oldest]) / span;
        VY = (hY[newest] - hY[oldest]) / span;
        double sp = Math.sqrt(VX * VX + VY * VY);
        if (sp > FLING_MAX) { VX *= FLING_MAX / sp; VY *= FLING_MAX / sp; }
    }

    /**
     * Satu langkah kamera lewat rutin scroll asli game. Kursor digeser sedikit agar rutin itu mau menggulir.
     *
     * Mode bangun: e.aG dinetralkan (-1) selama langkah ini. Rutin scroll kanan/bawah asli (e.v/e.x)
     * menolak bergerak bila footprint kotak menyentuh tepi peta (cek as+gz[18][aG]-1 >= g-1 /
     * at+gz[19][aG]-1 >= h-1) — benar untuk gerak KOTAK dengan tombol arah, tapi di sini kursor
     * hanya umpan scroll (ditaruh di hi+mapCols-2 / hj+p-3 lalu dikembalikan), jadi kamera mode
     * bangun berhenti sebelum ujung: footprint 4x4 kurang 2 petak di kanan dan 1 di bawah,
     * 3x3 kurang 1 di kanan (keluhan user: ujung kanan/bawah baru terlihat sesudah batal bangun).
     * Dengan aG=-1 sesaat, e.v/e.x berperilaku persis mode normal dan batas kamera tetap
     * maxX/maxY PanCam sendiri. Tidak ada gambar di antara, aG dipulihkan sebelum kembali.
     */
    private boolean step(Object e, Object h, int dir) throws Exception {
        int hi = fHI.getByte(h), hj = fHJ.getByte(h);
        int g = fHG.getByte(h), hh = fHH.getByte(h), p = fHP.getByte(h);
        byte as0 = fAS.getByte(e), at0 = fAT.getByte(e);
        byte ag0 = fAG != null ? fAG.getByte(e) : -1;
        if (ag0 >= 0) fAG.setByte(e, (byte) -1);   // scroll kamera, bukan gerak kotak: jangan ditahan cek footprint e.v/e.x
        try {
            switch (dir) {
                case 0: if (hi <= 0) return false;       fAS.setByte(e, (byte) (hi + 1));     mU.invoke(e); break;
                case 1: if (hi + javax.microedition.lcdui.Bridge.mapCols >= g) return false;   fAS.setByte(e, (byte) (hi + javax.microedition.lcdui.Bridge.mapCols - 2));     mV.invoke(e); break;
                case 2: if (hj <= 0) return false;       fAT.setByte(e, (byte) (hj + 3));     mW.invoke(e); break;
                default: if (hj + p >= hh) return false; fAT.setByte(e, (byte) (hj + p - 3)); mX.invoke(e); break;
            }
        } finally {
            if (ag0 >= 0) fAG.setByte(e, ag0);
        }
        // kursor kembali ke petak dunia semula (ikut bergeser bersama peta); dirapikan setelah pan selesai
        fAS.setByte(e, as0); fAT.setByte(e, at0);
        fAU.setByte(e, as0); fAV.setByte(e, at0);
        statSteps++;
        return true;
    }

    /** Setelah pan selesai: kursor dijepit ke area tengah yang terlihat, supaya tombol arah bekerja dari area layar. */
    private void clampCursor(Object e, Object h) throws Exception {
        if (fAG != null && fAG.getByte(e) >= 0) return;   // mode bangun: kursor = pojok kiri atas kotak bangunan, jangan digeser pan (kotak tidak boleh melompat)
        int hi = fHI.getByte(h), hj = fHJ.getByte(h), p = fHP.getByte(h);
        byte as0 = fAS.getByte(e), at0 = fAT.getByte(e);
        int cx = Math.max(hi + 2, Math.min(hi + javax.microedition.lcdui.Bridge.mapCols - 3, as0));
        int cy = Math.max(hj + 4, Math.min(Math.max(hj + 4, hj + p - 4), at0));
        if (cx != as0 || cy != at0) {
            fAS.setByte(e, (byte) cx); fAT.setByte(e, (byte) cy);
            fAU.setByte(e, (byte) cx); fAV.setByte(e, (byte) cy);
        }
    }

    private void abort(Object a) {
        try { if (ready && a != null && fQ.getDeclaringClass().isInstance(a)) { fQ.setInt(a, 0); fR.setInt(a, 0); } } catch (Throwable ignored) { }
        curQ = curR = 0; popupHold = false; screenHold = false; mapDrawn = false; Bridge.setSnap(null, null, 0, 0); clampPending = false;
        mode = M_IDLE; lastNs = 0; flinging = false; resting = false;
        synchronized (lock) { pDrag = false; pRelease = false; pStop = false; pendX = pendY = 0; active = false; }
    }

    /** Pan selesai tanpa menyentuh Q/R (game memegang Q/R sendiri, mis. saat scroll bawaan). */
    private void release() {
        curQ = curR = 0; popupHold = false; screenHold = false; mapDrawn = false; Bridge.setSnap(null, null, 0, 0); clampPending = false;
        mode = M_IDLE; lastNs = 0; flinging = false; resting = false;
        synchronized (lock) { pDrag = false; pRelease = false; pStop = false; pendX = pendY = 0; active = false; }
    }

    /** Hook per frame (thread game, setelah paint, sebelum game menggambar frame berikutnya). */
    private void frame() {
        long h0 = System.nanoTime();
        try { frame0(); } finally { if (inIdle) hookNs = System.nanoTime() - h0; }
    }

    private void frame0() {
        long now = System.nanoTime();
        lastPresNs = now;
        if (!inIdle) {                                  // frame yang diminta game sendiri
            if (lastEndNs != 0) {
                long wk = now - lastEndNs;
                if (wk > 1000000L && wk < 60000000L) workNs = (workNs * 7 + wk * 3) / 10;
                lastEndNs = 0;
            }
            if (gameNs != 0) {
                double pd = now - gameNs;
                if (pd > 10e6 && pd < 250e6) gap[par] = gap[par] * 0.7 + pd * 0.3;
            }
            par ^= 1;
            gameNs = now; kExtra = 0;
        }
        if (!active) { if (!ready) init(Bridge.current()); return; }   // init tanpa menunggu geseran pertama (frame tambahan unit)
        Object a = Bridge.current();
        try {
            if (!(a instanceof Canvas) || !init(a)) { abort(a); return; }
            Object e = fA.get(a), h = fH.get(e);
            if (e == null || h == null) { abort(a); return; }
            if (fEQ.getByte(a) != 1) {                   // bukan layar peta (pause, peta besar, dll)
                if (mode == M_IDLE) { abort(a); return; }
                if (mode != M_REST) {                    // sedang digeser/meluncur saat layar berganti: kamera berhenti di posisinya sekarang
                    mode = M_REST; resting = true; flinging = false;
                    synchronized (lock) { pDrag = false; pRelease = false; pStop = false; pendX = pendY = 0; }
                }
                if (!screenHold) { screenHold = true; mapDrawn = false; Host.log("layar penuh eQ=" + fEQ.getByte(a) + ": tahan kamera Q=" + curQ + " R=" + curR + (Bridge.showHits() > showBase ? " (snapshot sudah digeser)" : " (snapshot belum ditampilkan)")); }
                // Q/R selalu dipasang kembali setelah paint (paint mereset keduanya ke 0): bila game menutup layar ini, frame peta
                // pertama sesudahnya digambar game dengan Q/R yang benar (kompensasi HUD). Selama layar penuh tetap terbuka,
                // salinan 2 (Display.showHit) menolkan Q/R sendiri untuk sisa frame itu, dan beforePaint menolkannya saat paint.
                fQ.setInt(a, curQ); fR.setInt(a, curR);
                return;
            }
            if (screenHold) { screenHold = false; mapDrawn = false; Bridge.setSnap(null, null, 0, 0); Host.log("kembali ke peta: Q=" + curQ + " R=" + curR); }
            if (fAL.getShort(e) != -1) {                 // popup (menu bangunan, pause, dialog) terbuka
                if (mode != M_REST) { abort(a); return; }   // sedang digeser/meluncur: lepas seperti sebelumnya
                popupHold = true;                        // kamera diam: pertahankan Q/R supaya peta tidak melompat
                fQ.setInt(a, curQ); fR.setInt(a, curR);
                armSnap(a);
                return;
            }
            popupHold = false;
            boolean sm = fBI.getBoolean(a);
            smooth = sm;

            double dx, dy; boolean drag, rel, stop;
            synchronized (lock) {
                dx = pendX; dy = pendY; pendX = pendY = 0;
                drag = pDrag; rel = pRelease; stop = pStop;
                pRelease = false; pStop = false;
            }
            long nowNs = System.nanoTime();
            double nowMs = nowNs / 1e6;
            double dt = lastNs == 0 ? 16.0 : clamp((nowNs - lastNs) / 1e6, 1.0, 50.0);
            lastNs = nowNs;

            int hi = fHI.getByte(h), hj = fHJ.getByte(h), g = fHG.getByte(h), hh = fHH.getByte(h), p = fHP.getByte(h);
            double maxX = Math.max(0, g - javax.microedition.lcdui.Bridge.mapCols) * 30.0, maxY = Math.max(0, hh - p) * 20.0;

            if (mode == M_IDLE) {
                X = hi * 30.0 - curQ; Y = hj * 20.0 - curR; DX = X; DY = Y; clampPending = false;
                mode = M_DRAG; VX = VY = 0; hCount = 0;
                expHi = hi; expHj = hj;
                statSteps = statExtra = statSlots = statDrop = 0; statDrawNs = statWaitNs = statHookNs = 0; statFrames = 0; statStartNs = nowNs;
            }
            if (hi != expHi || hj != expHj) {            // game menggeser kamera sendiri
                if (mode == M_REST) {                    // kamera sedang diam: serahkan ke scroll bawaan game (tombol arah, tepi kotak seleksi)
                    release();
                    return;
                }
                X += (hi - expHi) * 30.0; Y += (hj - expHj) * 20.0;   // sedang digeser jari/meluncur: lanjut dari posisi barunya
                DX += (hi - expHi) * 30.0; DY += (hj - expHj) * 20.0;
            }

            if (dx != 0 || dy != 0 || drag) {
                if (mode != M_DRAG) {
                    if (mode == M_REST) { statSteps = statExtra = statSlots = statDrop = 0; statDrawNs = statWaitNs = statHookNs = 0; statFrames = 0; statStartNs = nowNs; }   // geseran baru dari posisi diam: statistik mulai dari nol
                    mode = M_DRAG; hCount = 0; VX = VY = 0; flinging = false; resting = false; clampPending = false;
                    X = DX; Y = DY;                        // geseran baru mulai dari posisi yang sedang tampil (tanpa lompatan)
                }
                X -= dx; Y -= dy;                          // isi peta mengikuti jari
                X = clamp(X, 0, maxX); Y = clamp(Y, 0, maxY);
                hist(nowMs, X, Y);
            }
            if (mode != M_REST) statFrames++;               // hitung hanya frame saat kamera bergerak (bukan saat diam)
            boolean stopNow = false;                       // kamera berhenti di posisi sekarang
            if (rel && !drag && mode == M_DRAG) {          // jari diangkat
                releaseVelocity(nowMs);
                double sp = Math.sqrt(VX * VX + VY * VY);
                if (sm && sp > FLING_START) { mode = M_FLING; flinging = true; }
                else stopNow = true;
            } else if (stop && mode == M_FLING) {          // sentuhan baru menghentikan luncuran
                stopNow = true;
            }
            if (mode == M_FLING && !stopNow) {
                X += VX * dt; Y += VY * dt;
                double f = Math.exp(-dt / FLING_TAU);
                VX *= f; VY *= f;
                if (X < 0) { X = 0; VX = 0; } else if (X > maxX) { X = maxX; VX = 0; }
                if (Y < 0) { Y = 0; VY = 0; } else if (Y > maxY) { Y = maxY; VY = 0; }
                if (Math.sqrt(VX * VX + VY * VY) < FLING_MIN) stopNow = true;
            }
            boolean finish = false;                        // pan selesai total (tidak ada sisa piksel untuk dipertahankan)
            if (stopNow) {
                flinging = false;
                if (sm) {                                  // diam di posisi piksel ini, TANPA ditarik ke petak
                    X = clamp(Math.rint(X), 0, maxX); Y = clamp(Math.rint(Y), 0, maxY);
                    mode = M_REST; resting = true;
                } else {                                   // tanpa opsi grafis halus tidak ada Q/R: ratakan ke petak
                    X = clamp(Math.round(X / 30.0) * 30.0, 0, maxX); Y = clamp(Math.round(Y / 20.0) * 20.0, 0, maxY);
                    finish = true;
                }
            }

            // pembatas kecepatan tampilan (landscape): DX/DY mengejar X/Y paling cepat V_LIM px/ms
            boolean limOn = sm && javax.microedition.lcdui.Bridge.mapCols > 8;
            if (limOn) {
                DX += clamp(X - DX, -V_LIM_X * dt, V_LIM_X * dt); DY += clamp(Y - DY, -V_LIM_Y * dt, V_LIM_Y * dt);
            } else { DX = X; DY = Y; }
            boolean converging = Math.abs(X - DX) > 1e-6 || Math.abs(Y - DY) > 1e-6;
            if (mode == M_REST) resting = !converging;      // masih mengejar posisi akhir: frame tambahan tetap jalan sampai tiba
            if (clampPending && !converging) { clampCursor(e, h); clampPending = false; }

            // langkah petak lewat rutin game, lalu sisa piksel ke Q/R
            int hiT = clampI((int) Math.round(DX / 30.0), 0, Math.max(0, g - javax.microedition.lcdui.Bridge.mapCols));
            int hjT = clampI((int) Math.round(DY / 20.0), 0, Math.max(0, hh - p));
            for (int guard = 0; guard < MAX_STEPS; guard++) {
                int ci = fHI.getByte(h), cj = fHJ.getByte(h);
                boolean did = false;
                if (ci > hiT) did |= step(e, h, 0); else if (ci < hiT) did |= step(e, h, 1);
                if (cj > hjT) did |= step(e, h, 2); else if (cj < hjT) did |= step(e, h, 3);
                if (!did) break;
            }
            hi = fHI.getByte(h); hj = fHJ.getByte(h);
            int q = 0, r = 0;
            if (sm) {
                q = clampI((int) Math.round(hi * 30.0 - DX), -15, 15);
                r = clampI((int) Math.round(hj * 20.0 - DY), -10, 10);
            }
            fQ.setInt(a, q); fR.setInt(a, r);
            fAB.setInt(e, 0); fAC.setInt(e, 0);            // overlay (kursor dll) ikut bergeser bersama peta
            curQ = q; curR = r; expHi = hi; expHj = hj;
            armSnap(a);

            if (stopNow) {
                if (converging) clampPending = true;       // kamera masih mengejar posisi akhir: jepit kursor setelah tiba
                else clampCursor(e, h);                    // kursor ke area tengah yang terlihat (petak, tidak mengubah kamera)
                long ms = Math.max(1, (nowNs - statStartNs) / 1000000L);
                Host.log("pan: " + (finish ? "selesai" : "diam di Q=" + q + " R=" + r) + " " + ms + " ms, " + statFrames + " frame ("
                        + statExtra + " tambahan, " + statDrop + "/" + statSlots + " jatah dibuang) ~" + (statFrames * 1000L / ms) + " fps, langkah=" + statSteps + ", per-frame-tambahan: gambar=" + avgMs(statDrawNs, statExtra) + " tunggu-paint=" + avgMs(statWaitNs, statExtra) + " hook=" + avgMs(statHookNs, statExtra) + " ms, biaya-frame="
                        + (cost / 1000000L) + " ms");
                if (finish) {
                    curQ = curR = 0;
                    mode = M_IDLE; lastNs = 0;
                    synchronized (lock) { if (!pDrag && pendX == 0 && pendY == 0 && !pRelease) active = false; }
                }
            }
        } catch (Throwable t) {
            Host.reportError("pan", t);
            abort(a);
        }
    }

    private static String avgMs(long ns, int n) { return n <= 0 ? "-" : String.valueOf(ns / n / 100000L / 10.0); }

    /** Frame tambahan di sela tidur game (thread game). Menggambar ulang dengan Q/R terbaru lalu menampilkannya. */
    private void idleFrame(long leftMs) {
        try {
            long now = System.nanoTime();
            long endNs = now + leftMs * 1000000L;
            Object a = Bridge.current();
            lastEndNs = endNs;
            // Jadwal frame tambahan berpatokan pada kenyataan, bukan tebakan jarak frame game: antara frame terakhir yang tampil
            // (lastPresNs) dan frame game berikutnya (akhir tidur + kerja game) dibagi rata menjadi k frame tambahan agar jarak ~16,7 ms.
            // (Menebak jarak dari rata-rata dua fase gagal di HP: jendela tidur game tidak sama antar fase, jadi frame tambahan di
            // jendela pendek tidak muat dan dibuang; geser hanya ~35 fps.)
            final long margin = 1500000L;            // cadangan jitter sebelum game bangun
            long span = (endNs + workNs) - lastPresNs;
            int k = lastPresNs == 0 ? 0 : Math.min(6, (int) Math.round(span / FRAME_NS) - 1);
            boolean mapScreen = true;
            try { if (ready && a instanceof Canvas) mapScreen = fEQ.getByte(a) == 1; } catch (Throwable ignored) { }
            if (!ready || !(a instanceof Canvas) || !mapScreen || k <= 0) {
                Thread.sleep(Math.max(1, leftMs));                              // tidak ada slot lagi di antara dua frame game ini
                return;
            }
            if (kExtra == 0) statSlots++;
            long target = lastPresNs + span / (k + 1);                           // saat frame ini harus tampil
            long startNs = Math.max(now, target - Math.min(cost, LEAD_MAX_NS)); // mulai menggambar sebesar biaya-frame sebelumnya
            if (startNs + cost + margin > endNs) {                               // tidak muat sebelum game bangun
                if (kExtra == 0) statDrop++;
                // Biaya yang membengkak (mis. 653 ms) tidak pernah diukur ulang karena tidak ada frame yang digambar -> macet permanen.
                // Turunkan perlahan tiap jatah yang dibuang sampai batas wajar agar frame tambahan dicoba lagi.
                if (cost > COST_REFRESH_NS) cost = Math.max(COST_REFRESH_NS, cost * 7 / 8);
                Thread.sleep(Math.max(1, leftMs));
                return;
            }
            long w = (startNs - now) / 1000000L;
            if (w > 0) Thread.sleep(w);
            long t0 = System.nanoTime(), tD = t0;
            inIdle = true;
            try {
                mDraw.invoke(fA.get(a), Boolean.TRUE);       // e.a(true): gambar buffer dengan Q/R terpasang
                tD = System.nanoTime();
                mP.invoke(a);                                // a.p(): repaint + tunggu paint (hook frame() jalan di dalamnya)
            } finally { inIdle = false; }
            long t1 = System.nanoTime();
            statDrawNs += tD - t0; statHookNs += hookNs; statWaitNs += Math.max(0, t1 - tD - hookNs);
            cost = (cost * 3 + Math.min(t1 - t0, COST_MAX_SAMPLE_NS)) / 4;   // satu frame lambat (stall/GC/transisi) tidak boleh membunuh jadwal
            kExtra++;
            statExtra++;
        } catch (InterruptedException ie) {
            // tidur diganggu: biarkan Bridge.sleep memeriksa waktunya lagi
        } catch (Throwable t) {
            Host.reportError("pan-frame", t);
            abort(Bridge.current());
        }
    }
}
