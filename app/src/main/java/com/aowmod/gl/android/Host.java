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
    /** Root data proses ini: Android/data/com.aowmod.gl.android/files/ atau fallback internal utuh (DataRoot). */
    private static volatile File root;
    /** Editor sedang terbuka/sedang dibuka; diturunkan MainActivity.onResume. */
    public static volatile boolean editorOpen;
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
        // Activity editor boleh memanggil init() sendiri (proses bisa direkreasi dengan editor di
        // depan), tapi tidak boleh menimpa Activity game: openEditor/finishApp menunjuk ke sana.
        if (activity == null || a instanceof MainActivity) activity = a;
        app = a.getApplicationContext();
        initData(a);
        release = (a.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0;
        if (release) debug = false;
        if (!PROPS.isEmpty()) return;   // init kedua (editor): jangan bersihkan cache suara game yang hidup
        try {
            InputStream in = a.getAssets().open("jad.properties");
            try { PROPS.load(in); } finally { in.close(); }
        } catch (Exception ignored) { }
        File[] old = cacheDir().listFiles();
        if (old != null) for (File f : old) f.delete();
    }

    /** Tentukan root data sekali per proses + migrasi RMS, sebelum RMS pertama dibaca.
     *  Idempoten; Activity editor memanggil ini (atau init) tanpa mengandaikan game sudah jalan.
     *  getExternalFilesDir milik sendiri tidak butuh izin apa pun sejak API 19 (minSdk 21).
     *  Catatan: folder ini ikut terhapus saat uninstall. */
    public static synchronized void initData(Context c) {
        if (root != null) return;
        if (app == null) app = c.getApplicationContext();
        File ext = null;
        try {
            File d = app.getExternalFilesDir(null);
            if (d != null && android.os.Environment.MEDIA_MOUNTED.equals(android.os.Environment.getExternalStorageState(d))
                    && (d.isDirectory() || d.mkdirs()) && d.canWrite()) {
                File probe = new File(d, ".probe");
                java.io.FileOutputStream out = new java.io.FileOutputStream(probe);
                out.write(1); out.close(); probe.delete();
                ext = d;
            }
        } catch (Throwable t) { ext = null; }
        root = DataRoot.choose(app.getFilesDir(), ext, new DataRoot.Log() {
            public void log(String s) { Host.log(s); }
        });
        log("data root " + root);
        // Folder Custom BGM sejajar rms/maps: dibuat + README sejak game/editor
        // pertama dibuka, dipindai sekali di sini (pindai ulang saat pengaturan dibuka).
        BgmFolder.init(new File(root, "bgm"), new File(root, "bgm-pilihan.txt"));
    }

    /** Menu CUSTOM GAME > MAP EDITOR (tools/EditorMenuPatch). Dipanggil thread render (input)
     *  atau thread game; tidak memblokir keduanya. Tanpa NEW_TASK: editor di task yang sama di
     *  atas game, Back kembali ke menu yang sama. Kelas editor dirujuk Class.forName supaya
     *  sisi game tidak bergantung kompilasi pada com.aowmaps (pola Class.forName("aow2")). */
    public static void openEditor() {
        final Activity a = activity;
        if (a == null || editorOpen) return;
        editorOpen = true;   // tandai SEKARANG, bukan di UI thread: ketukan dobel tidak menumpuk editor
        log("editor: menu MAP EDITOR dipilih, membuka EditorHomeActivity");
        a.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    // JANGAN seed/sinkron maps di sini: kerja berkas di main thread
                    // sebelum frame pertama editor = game hang lalu layar hitam ANR.
                    // EditorHomeActivity tampil dulu, Session.ensureLoadedAsync yang
                    // menjalankan ensureSeeded + muat di thread latar.
                    a.startActivity(new Intent(a, Class.forName("com.aowmaps.EditorHomeActivity")));
                } catch (Throwable t) {
                    editorOpen = false;
                    reportError("editor", t);
                }
            }
        });
    }

    /** Buka berkas di folder assets aplikasi. */
    public static InputStream openAsset(String name) throws java.io.IOException {
        return activity.getAssets().open(name);
    }

    /** Berkas di root data (sejajar rms/ dan maps/): difficulty.json pengaturan Difficulty. */
    public static File rootFile(String name) {
        File r = root;
        return new File(r != null ? r : app.getFilesDir(), name);
    }

    /** Pasang difficulty.json ke zd.T game. Dipanggil boot + kembali dari editor,
     *  jadi berlaku misi/load berikutnya, bukan misi yang sedang berjalan. */
    public static void applyDifficulty() {
        log(DifficultyConfig.applyFromFile(rootFile("difficulty.json")));
    }

    /** Satu-satunya pintu folder data: dir("rms") save game, dir("maps") Map Editor. */
    public static File dir(String name) {
        File r = root;
        File d = new File(r != null ? r : app.getFilesDir(), name);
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
