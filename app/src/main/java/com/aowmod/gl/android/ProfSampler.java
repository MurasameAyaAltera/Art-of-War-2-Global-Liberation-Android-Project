package com.aowmod.gl.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

import javax.microedition.lcdui.Bridge;

/**
 * Sampler tumpukan thread game untuk overlay debug: tiap 25 ms (40x/dtk) mengambil tumpukan thread game (Thread.getStackTrace, hanya
 * menahan thread itu sesaat) lalu tiap detik menampilkan ke mana waktunya habis: tidur, menunggu, menggambar (android.graphics / Graphics shim)
 * atau logika game, plus 3 titik terpanas (method kelas game terobfuskasi yang ada di tumpukan > method teratas).
 * Hanya jalan saat Host.debug aktif; berprioritas rendah.
 */
final class ProfSampler implements Runnable {
    static volatile String[] lines = new String[] { "SAMPEL menunggu data..." };
    private static boolean started;

    static synchronized void start() {
        if (started) return;
        started = true;
        Thread t = new Thread(new ProfSampler(), "AoW-Sampler");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static boolean isWaitTop(String c) {
        return c.equals("java.lang.Object") || c.equals("java.lang.Thread") || c.equals("java.util.concurrent.locks.LockSupport")
                || c.equals("jdk.internal.misc.Unsafe") || c.equals("sun.misc.Unsafe");
    }

    private static String shortTop(StackTraceElement e) {
        String c = e.getClassName();
        int i = c.lastIndexOf('.');
        return (i >= 0 ? c.substring(i + 1) : c) + "." + e.getMethodName();
    }

    public void run() {
        HashMap<String, int[]> hot = new HashMap<String, int[]>();
        int n = 0, sleep = 0, wait = 0, draw = 0, logic = 0;
        long win = System.nanoTime();
        for (;;) {
            try { Thread.sleep(25); } catch (InterruptedException e) { return; }
            try {
                Thread g = Bridge.profThread();
                if (Host.debug && g != null && g.isAlive()) {
                    StackTraceElement[] st = g.getStackTrace();
                    if (st.length > 0) {
                        n++;
                        boolean inSleep = false, inGfx = false;
                        String gameFrame = null;
                        for (int i = 0; i < st.length; i++) {
                            String c = st[i].getClassName();
                            if (c.equals("javax.microedition.lcdui.Bridge") && st[i].getMethodName().equals("sleep0")) inSleep = true;
                            if (c.startsWith("android.graphics") || c.equals("javax.microedition.lcdui.Graphics")) inGfx = true;
                            if (gameFrame == null && c.indexOf('.') < 0) gameFrame = c + "." + st[i].getMethodName() + ":" + st[i].getLineNumber();
                        }
                        String top = st[0].getClassName();
                        if (isWaitTop(top)) { if (inSleep) sleep++; else wait++; }
                        else {
                            if (inGfx) draw++; else logic++;
                            String key = (gameFrame == null ? "-" : gameFrame) + " > " + shortTop(st[0]);
                            int[] v = hot.get(key);
                            if (v == null) hot.put(key, new int[] { 1 }); else v[0]++;
                        }
                    }
                }
                long now = System.nanoTime();
                if (now - win >= 1000000000L) {
                    win = now;
                    ArrayList<String> out = new ArrayList<String>();
                    int tot = Math.max(n, 1);
                    out.add("SAMPEL n=" + n + " tidur=" + sleep * 100 / tot + "% tunggu=" + wait * 100 / tot + "% gambar=" + draw * 100 / tot
                            + "% logika=" + logic * 100 / tot + "%");
                    ArrayList<Map.Entry<String, int[]>> es = new ArrayList<Map.Entry<String, int[]>>(hot.entrySet());
                    Collections.sort(es, new Comparator<Map.Entry<String, int[]>>() {
                        public int compare(Map.Entry<String, int[]> a, Map.Entry<String, int[]> b) { return b.getValue()[0] - a.getValue()[0]; }
                    });
                    for (int i = 0; i < Math.min(3, es.size()); i++) out.add("  " + es.get(i).getValue()[0] * 100 / tot + "% " + es.get(i).getKey());
                    lines = out.toArray(new String[0]);
                    hot.clear(); n = sleep = wait = draw = logic = 0;
                }
            } catch (Throwable ignored) { }
        }
    }
}
