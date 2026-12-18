package com.aowmod.gl.android;

import java.util.ArrayList;

import javax.microedition.lcdui.Bridge;

/**
 * Watchdog macet: loop game memanggil Bridge.sleep tiap 50-100 ms. Bila thread game tidak memanggilnya lebih dari LIMIT_MS
 * (loop tak berujung, deadlock), stack-nya diambil 3 kali lalu ditulis ke logcat (tag AoWStall) dan ditampilkan di layar.
 */
final class StallWatch implements Runnable {
    private static final long LIMIT_MS = 3000;
    /** Layar baru menampilkan laporan bila macet sudah selama ini (pembuatan 100 bangunan Random Map bisa >3 dtk lalu lanjut normal); logcat tetap dari LIMIT_MS. */
    private static final long SHOW_MS = 15000;
    private static final int MAX_FRAMES = 24;
    /** Teks laporan untuk digambar di layar; null = tidak macet. */
    static volatile String[] report;
    private static boolean started;

    static synchronized void start() {
        if (started) return;
        started = true;
        Thread t = new Thread(new StallWatch(), "AoW-StallWatch");
        t.setDaemon(true);
        t.start();
    }

    private static long unstickBeat;
    private static int unstickStage;
    private static long unstickSeq;

    /**
     * Macet "a.p()": game menandai fH=true lalu berputar (Thread.yield) sampai a.paint() menurunkannya. Bila paint tidak jalan
     * (permintaan repaint hilang), game berputar selamanya. Tahap 1 (>0,3 dtk bila permintaan repaint hilang, selain itu >1,5 dtk): minta repaint. Tahap 2 (>2,5 dtk): turunkan fH sendiri.
     */
    private static void unstick(Thread g, long stalledMs) {
        long beat = Bridge.beatNs;
        if (beat != unstickBeat) { unstickBeat = beat; unstickStage = 0; }
        long seq = Bridge.paintCount();
        boolean progressing = seq != unstickSeq;       // ada paint selesai sejak tik lalu: bukan macet
        unstickSeq = seq;
        // Tanda permintaan repaint hilang: game di a.p, tidak ada permintaan menunggu, tidak ada paint selesai sejak tik lalu.
        // Cukup 300 ms (bukan 1,5 dtk) supaya hentakan tidak terasa; kondisi lain tetap memakai 1,5 dtk.
        boolean lost = !progressing && !Bridge.repaintPending() && stalledMs >= 300;
        if ((!lost && stalledMs < 1500) || unstickStage >= 2) return;
        StackTraceElement[] st = g.getStackTrace();
        boolean inP = false;
        for (int i = 0; i < st.length && i < 4; i++) if (st[i].getClassName().equals("a") && st[i].getMethodName().equals("p")) inP = true;
        if (!inP) return;
        if (unstickStage == 0) {
            unstickStage = 1;
            Host.log("unstick: a.p menunggu paint " + stalledMs + " ms -> minta repaint");
            Bridge.requestRepaint();
        } else if (stalledMs >= 2500) {
            unstickStage = 2;
            try {
                Object d = Bridge.current();
                java.lang.reflect.Field f = d.getClass().getDeclaredField("fH");
                f.setAccessible(true);
                f.setBoolean(d, false);
                Host.log("unstick: fH diturunkan paksa " + stalledMs + " ms");
            } catch (Throwable t) { Host.log("unstick FAIL " + t); }
        }
    }

    public void run() {
        long reportedBeat = 0;
        String[] pending = null;
        for (;;) {
            try {
                Thread.sleep(100);
                long beat = Bridge.beatNs;
                Thread g = Bridge.profThread();
                if (beat != 0 && g != null && g.isAlive()) unstick(g, (System.nanoTime() - beat) / 1000000L);
                if (beat == 0 || g == null || !g.isAlive() || (System.nanoTime() - beat) / 1000000L < LIMIT_MS) {
                    report = null;
                    pending = null;
                    continue;
                }
                if (pending != null && beat == reportedBeat && (System.nanoTime() - beat) / 1000000L >= SHOW_MS) report = pending;
                if (beat == reportedBeat) continue;       // macet yang sama sudah dilaporkan
                reportedBeat = beat;
                ArrayList<String> out = new ArrayList<String>();
                out.add("MACET: thread game " + (System.nanoTime() - beat) / 1000000L + " ms tanpa sleep. Screenshot layar ini.");
                for (int s = 1; s <= 3; s++) {
                    StackTraceElement[] st = g.getStackTrace();
                    out.add("-- sampel " + s + " state=" + g.getState());
                    for (int i = 0; i < st.length && i < MAX_FRAMES; i++) {
                        // nama kelas game terobfuskasi dan banyak method bernama sama: angka (pc) dipakai untuk membedakannya
                        out.add(st[i].getClassName() + "." + st[i].getMethodName() + ":" + st[i].getLineNumber());
                    }
                    Thread.sleep(200);
                }
                for (String l : out) android.util.Log.w("AoWStall", l);
                pending = out.toArray(new String[0]);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                android.util.Log.w("AoWStall", "watchdog: " + t);
            }
        }
    }
}
