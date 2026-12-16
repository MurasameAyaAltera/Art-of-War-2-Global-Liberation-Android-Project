package javax.microedition.lcdui;

import javax.microedition.midlet.MIDlet;

public class Display {
    static volatile Displayable cur;
    static volatile boolean dirty = true;
    /** Tugas yang harus dijalankan di thread game (dikuras tiap Canvas.repaint() yang dipanggil game setelah update frame). */
    static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> gameTasks = new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();

    /** Kunci bersama: langkah kamera (thread game) dan menggambar frame (thread render) tidak boleh berjalan bersamaan. */
    static final Object lock = new Object();

    static void runGameTasks() {
        Runnable r;
        while ((r = gameTasks.poll()) != null) {
            try { synchronized (lock) { r.run(); } } catch (Throwable t) { com.aowmod.gl.android.Host.reportError("gametask", t); }
        }
    }

    // ---- urutan frame seperti di perangkat J2ME asli ----
    // Game: gambar ke buffer -> repaint() -> (menunggu paint selesai) -> tidur -> frame berikutnya.
    // Karena itu repaint() di sini MENUNGGU thread render selesai menjalankan paint(), baru kemudian menjalankan frameHook dan tugas thread game.
    // Jadi langkah kamera dan nilai Q/R untuk frame N+1 sudah terpasang sebelum game menggambar frame N+1 (bukan setelah gambar, sebelum paint).
    /** Cacah paint game yang sudah selesai (dinaikkan thread render). */
    static volatile long paintSeq;
    private static final Object paintMon = new Object();
    /** Thread render: repaint() dari thread ini tidak boleh menunggu (menunggu dirinya sendiri). */
    static volatile Thread renderThread;
    /** Dijalankan thread game setelah paint selesai dan sebelum game menggambar frame berikutnya. */
    static volatile Runnable frameHook;

    /**
     * Layar penuh pengganti peta (pause, peta besar). Urutan di game:
     *  1. e.a(false) menggambar frame lengkap ke S[1], menyalinnya ke S[0] (snapshot, "salinan 1"), lalu menggambar unit, efek dan HUD
     *     LANGSUNG ke S[0] (aK=0). HUD memakai kompensasi -Q/-R, jadi Q/R harus tetap terpasang sampai salinan 2.
     *  2. e.f() (pause) atau e.e() (peta besar) tiap frame menyalin S[0] ke S[1] di (0,0) ("salinan 2"), lalu menggambar menu di atasnya.
     * Pergeseran kamera (Q/R) dikenakan pada salinan 2, bukan salinan 1: dengan begitu terrain, unit, efek dan HUD (yang sudah
     * terkompensasi) bergeser bersama-sama, sedangkan menu yang digambar sesudahnya tetap di tengah. Setelah salinan 2, Q/R = 0.
     */
    static volatile Image snapSrc, snapDst;
    static volatile int snapQ, snapR;
    /** Cacah salinan 1 dan salinan 2; snapArm = nilai snapHits saat peta terakhir mengisi (arm) hook ini. */
    static volatile int snapHits, showHits, snapArm, showArm;
    private static volatile boolean showLogged;
    static void snapHit(int x, int y) {
        snapHits++;
        showLogged = false;
        // Peta Besar (eQ=2): zoom -/+ membuat game mengulang salinan 1 (e.X -> e.a(false)) SESUDAH salinan 2 pertama menyetel Q/R=0 dan
        // mematikan kompensasi panel. Pasang ulang keadaan awal supaya bingkai, panel, dan latar bergeser bersama oleh salinan 2 berikutnya.
        if (showHits > showArm && (snapQ != 0 || snapR != 0) && com.aowmod.gl.android.PanCam.fullScreen() && com.aowmod.gl.android.PanCam.screen() == 2) {
            showArm = showHits;
            com.aowmod.gl.android.PanCam.restoreQR(snapQ, snapR);
            com.aowmod.gl.android.Host.log("snapshot: peta besar ulang salinan 1 (zoom): Q/R dipasang lagi " + snapQ + "," + snapR);
        }
        com.aowmod.gl.android.Host.log("snapshot: salin layar -> snapshot di (" + x + "," + y + "), Q/R tetap " + snapQ + "," + snapR + " | " + com.aowmod.gl.android.PanCam.probe());
    }
    /** True bila penyalinan S[0] -> S[1] ini dilakukan rutin pause/peta besar (e.f / e.e), bukan animasi transisi (e.X). */
    static boolean fromScreenRoutine() {
        StackTraceElement[] st = Thread.currentThread().getStackTrace();
        for (int i = 0; i < st.length && i < 10; i++) {
            if ("e".equals(st[i].getClassName())) { String m = st[i].getMethodName(); return "f".equals(m) || "e".equals(m); }
        }
        return false;
    }
    /**
     * Peta besar (eQ=2): isi panel (latar, bercak peta, titik unit) digambar game ke snapshot S[0] lewat fillRect TANPA kompensasi Q/R,
     * sedangkan bingkainya dengan kompensasi. Salinan 2 menggeser S[0] sebesar +Q/+R, jadi panel harus digambar dengan -Q/-R lebih dulu.
     * True hanya di jendela antara salinan 1 dan salinan 2 layar ini.
     */
    static boolean compensateBigMapFill(Image owner) {
        return owner != null && owner == snapDst && snapHits > snapArm && showHits == showArm
                && (snapQ != 0 || snapR != 0) && com.aowmod.gl.android.PanCam.fullScreen() && com.aowmod.gl.android.PanCam.screen() == 2;
    }
    static void showHit() {
        showHits++;
        com.aowmod.gl.android.PanCam.onSnapshot();   // Q=R=0: paint menampilkan S[1] apa adanya
        if (!showLogged) { showLogged = true; com.aowmod.gl.android.Host.log("snapshot: tampil digeser Q=" + snapQ + " R=" + snapR); }
    }

    static void paintDone() { synchronized (paintMon) { paintSeq++; paintMon.notifyAll(); } }

    private static void awaitPaint(long seq, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        synchronized (paintMon) {
            while (paintSeq == seq) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) return;
                try { paintMon.wait(left); } catch (InterruptedException e) { return; }
            }
        }
    }

    /** Isi Canvas.repaint(). */
    static void repaintFromGame() {
        long seq = paintSeq;
        if (Thread.currentThread() != renderThread) com.aowmod.gl.android.PanCam.onGameRepaint();
        dirty = true;
        if (Thread.currentThread() == renderThread) return;
        awaitPaint(seq, 250);
        Runnable h = frameHook;
        if (h != null) {
            try { synchronized (lock) { h.run(); } } catch (Throwable t) { com.aowmod.gl.android.Host.reportError("framehook", t); }
        }
        runGameTasks();
    }
    /** Virtual screen size reported to the game (the game was written for 240x320). */
    static volatile int W = 240, H = 320;
    private static Display inst;

    private Display() { }

    public static synchronized Display getDisplay(MIDlet m) {
        if (inst == null) inst = new Display();
        return inst;
    }

    public Displayable getCurrent() { return cur; }

    public void setCurrent(Displayable d) {
        com.aowmod.gl.android.Host.log("setCurrent " + (d == null ? "null" : d.getClass().getName()));
        Displayable old = cur;
        if (old == d) { dirty = true; return; }
        if (old instanceof Canvas) ((Canvas) old).hideNotify();
        cur = d;
        dirty = true;
        if (d instanceof Canvas) ((Canvas) d).showNotify();
    }

    public void callSerially(Runnable r) {
        Thread t = new Thread(r);
        t.start();
    }

    public boolean isColor() { return true; }
    public int numColors() { return 16777216; }
    public int numAlphaLevels() { return 256; }
    public boolean vibrate(int ms) { return false; }
    public boolean flashBacklight(int ms) { return false; }
}
