package com.aowmod.gl.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Properties;

/** Process-wide access point used by the MIDP shim (storage, JAD properties, error reporting). */
public final class Host {
    private static volatile Activity activity;
    private static volatile Context app;
    private static final Properties PROPS = new Properties();
    /** First fatal error (shown on screen so it can be reported with a screenshot). */
    public static volatile String error;

    /** Diagnostic overlay (long-press the game area to toggle). */
    public static volatile boolean debug = false;   // default MATI; dinyalakan dengan tombol DEBUG di pojok kiri atas
    /** Build release (APK tidak debuggable): semua overlay diagnostik (log hijau, laporan macet, pesan error) disembunyikan. Diisi di init(). */
    public static volatile boolean release = false;
    /** Dump tumpukan SEMUA thread tiap detik di overlay (Thread.getAllStackTraces menahan semua thread sesaat, jadi MENGGANGGU pengukuran). Default mati; sampler ProfSampler menggantikannya. */
    public static volatile boolean dumpThreads = false;
    private static final java.util.ArrayList<String> LOG = new java.util.ArrayList<String>();
    private static final long T0 = System.currentTimeMillis();

    private Host() { }

    public static void log(String msg) {
        String line = ((System.currentTimeMillis() - T0) / 100 / 10.0) + "s " + msg;
        android.util.Log.d("AoW", line);
        synchronized (LOG) {
            LOG.add(line);
            while (LOG.size() > 18) LOG.remove(0);
        }
    }

    public static String[] logLines() {
        synchronized (LOG) { return LOG.toArray(new String[0]); }
    }

    /** One line per game-related thread: state + top frames (shows where the game is stuck). */
    public static java.util.List<String> threadLines() {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (java.util.Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
            Thread t = e.getKey();
            String n = t.getName();
            if (!(n.startsWith("Thread-") || n.startsWith("pool-") || n.equals("AoW-Render"))) continue;
            StackTraceElement[] st = e.getValue();
            StringBuilder sb = new StringBuilder(n).append(' ').append(t.getState()).append(':');
            for (int i = 0; i < Math.min(st.length, 4); i++) {
                sb.append(' ').append(st[i].getClassName()).append('.').append(st[i].getMethodName())
                        .append(':').append(st[i].getLineNumber());
            }
            out.add(sb.toString());
        }
        return out;
    }

    public static void init(Activity a) {
        activity = a;
        app = a.getApplicationContext();
        release = (a.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0;
        if (release) debug = false;
        try {
            InputStream in = a.getAssets().open("jad.properties");
            try { PROPS.load(in); } finally { in.close(); }
        } catch (Exception ignored) { }
        File[] old = cacheDir().listFiles();
        if (old != null) for (File f : old) f.delete();
    }

    /** Buka berkas di folder assets aplikasi. */
    public static InputStream openAsset(String name) throws java.io.IOException {
        return activity.getAssets().open(name);
    }

    public static File dir(String name) {
        File d = new File(app.getFilesDir(), name);
        d.mkdirs();
        return d;
    }

    public static File cacheDir() {
        File d = new File(app.getCacheDir(), "snd");
        d.mkdirs();
        return d;
    }

    public static String property(String key) { return PROPS.getProperty(key); }

    public static void finishApp() {
        final Activity a = activity;
        if (a != null) a.runOnUiThread(new Runnable() { public void run() { a.finish(); } });
    }

    public static void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            app.startActivity(i);
        } catch (Exception ignored) { }
    }

    public static void reportError(String where, Throwable t) {
        log("ERR " + where + ": " + t);
        if (error != null) return;
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        error = "ERROR (" + where + ")\n" + sw;
    }
}
