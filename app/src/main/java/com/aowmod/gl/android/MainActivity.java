package com.aowmod.gl.android;

import android.app.Activity;
import android.os.Bundle;
import android.os.Process;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.midlet.MIDlet;

public class MainActivity extends Activity {
    /** true = mode landscape (harus sama dengan android:screenOrientation di AndroidManifest.xml). */
    static final boolean LANDSCAPE = true;
    private GameView view;
    private volatile MIDlet midlet;
    private final ExecutorService life = Executors.newSingleThreadExecutor();
    private boolean paused;
    private boolean started;   // startGame sudah jalan (sekali saja)

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Host.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // Window memakai seluruh layar termasuk area notch (tanpa ini, landscape di-letterbox menghindari notch dan game bergeser dari tengah layar).
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.layoutInDisplayCutoutMode = android.os.Build.VERSION.SDK_INT >= 30
                        ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
        } catch (Throwable ignored) { }
        try { if (android.os.Build.VERSION.SDK_INT >= 24 && ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isSustainedPerformanceModeSupported()) getWindow().setSustainedPerformanceMode(true); } catch (Throwable ignored) { }   // kurangi throttling panas saat pertempuran lama
        // Catat lalu SERAHKAN ke handler bawaan Android. Handler lama menelan
        // exception: thread main yang crash berhenti tanpa proses mati, hasilnya
        // layar hitam + dialog "isn't responding" tanpa sebab terlihat (persis
        // gejala buka Map Editor 2026-12-23). Dengan handler bawaan, crash
        // terlihat sebagai crash dan tidak menyamar jadi hang.
        final Thread.UncaughtExceptionHandler bawaan = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                Host.reportError(t.getName(), e);
                if (bawaan != null) bawaan.uncaughtException(t, e);
                else android.os.Process.killProcess(android.os.Process.myPid());
            }
        });
        // Viewport dinamis: landscape = baris tetap 16, kolom dari rasio WINDOW NYATA.
        // JANGAN hitung dari DisplayMetrics di onCreate: sebelum window selesai layout
        // dengan mode cutout ALWAYS, metrik masih batas aman cutout (~1486x720 di
        // Galaxy A07) sehingga cols terkunci 22 dan sesudah window meluas ke 1600
        // tersisa strip hitam kiri-kanan (letterbox internal). Tunggu layout pertama
        // decorView yang landscape nyata (Show: 1600x720 -> 24 kolom; Hide Camera
        // Cutout: window menyusut ~1486x720 -> 22 kolom, HUD utuh di area itu).
        // Bridge.setCols/setRows tetap SEBELUM GameView dan game dibuat.
        View placeholder = new View(this);
        placeholder.setBackgroundColor(0xFF000000);
        setContentView(placeholder);
        hideSystemUi();
        final View decor = getWindow().getDecorView();
        decor.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int bo, int ol, int ot, int orr, int ob) {
                int w = r - l, h = bo - t;
                if (w > h && w > 0) {   // landscape nyata; abaikan potret transien
                    decor.removeOnLayoutChangeListener(this);
                    startGame(w, h);
                }
            }
        });
        // Cadangan: bila layout landscape tidak kunjung datang (perangkat aneh),
        // mulai juga dari metrik layar supaya tidak layar hitam selamanya.
        decor.postDelayed(new Runnable() {
            public void run() {
                if (started) return;
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                startGame(Math.max(dm.widthPixels, dm.heightPixels), Math.min(dm.widthPixels, dm.heightPixels));
            }
        }, 2000);
    }

    /** Sekali jalan: hitung cols/rows dari ukuran window nyata, buat GameView, mulai MIDlet. */
    private void startGame(int w, int h) {
        if (started) return;
        started = true;
        int rows, cols;
        if (LANDSCAPE) {
            rows = 16;
            cols = GameView.colsFor(w, h, rows);
        } else {
            rows = GameView.rowsFor(w, h);
            cols = 8;
        }
        javax.microedition.lcdui.Bridge.setCols(cols);
        javax.microedition.lcdui.Bridge.setRows(rows);
        Host.log("window " + w + "x" + h + " -> " + cols + " kolom x " + rows + " baris");
        view = new GameView(this);
        setContentView(view);
        hideSystemUi();

        life.execute(new Runnable() {
            public void run() {
                try {
                    Host.log("startApp begin");
                    Host.applyDifficulty();   // difficulty.json -> zd.T sebelum misi apa pun
                    MapSync.syncOnBoot();   // maps/ bisa disalin manual selagi app mati; sebelum Maps.run membaca RMS
                    MapSync.ensureCrackProfile();   // instal baru: profil default dulu, Crack aktif boot pertama
                    midlet = (MIDlet) Class.forName("aow2").newInstance();
                    midlet.androidStart();
                    Host.log("startApp done");
                } catch (Throwable t) {
                    Host.reportError("startApp", t);
                }
            }
        });
    }

    private void hideSystemUi() {
        // Immersive: status + navigation bar disembunyikan, isi memakai seluruh
        // window (termasuk area cutout pada mode Show). API 30+ lewat
        // WindowInsetsController + setDecorFitsSystemWindows(false); flag lama
        // tetap dipasang untuk API < 30.
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                getWindow().setDecorFitsSystemWindows(false);
                android.view.WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.navigationBars());
                }
            }
        } catch (Throwable ignored) { }
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        paused = true;
        life.execute(new Runnable() {
            public void run() {
                try {
                    Displayable d = Bridge.current();
                    if (d instanceof Canvas) Bridge.hideNotify((Canvas) d);
                    if (midlet != null) midlet.androidPause();
                } catch (Throwable t) {
                    Host.reportError("pause", t);
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Host.editorOpen = false;   // sebelum cek paused: guard tidak pernah nyangkut true
        if (!paused) return;
        paused = false;
        life.execute(new Runnable() {
            public void run() {
                try {
                    // Thread game masih parkir di a.y() sampai showNotify: jendela terbersih untuk
                    // memasang tabel peta/cache hasil editor, sebelum input pertama bisa sampai.
                    Host.applyDifficulty();   // hasil Difficulty Editor berlaku misi/load berikutnya
                    MapSync.applyPendingMemory();
                    Displayable d = Bridge.current();
                    if (d instanceof Canvas) Bridge.showNotify((Canvas) d);
                    if (midlet != null) midlet.androidStart();
                    Bridge.requestRepaint();
                } catch (Throwable t) {
                    Host.reportError("resume", t);
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            try { if (midlet != null) midlet.androidDestroy(); } catch (Throwable ignored) { }
            Process.killProcess(Process.myPid());   // the game keeps static state: always start clean
        }
    }

    private static int mapKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return -1;
            case KeyEvent.KEYCODE_DPAD_DOWN: return -2;
            case KeyEvent.KEYCODE_DPAD_LEFT: return -3;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return -4;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: return -5;
            case KeyEvent.KEYCODE_BACK: return -7;       // Back = right soft key
            case KeyEvent.KEYCODE_MENU: return -6;       // Menu = left soft key
            case KeyEvent.KEYCODE_STAR: return 42;
            case KeyEvent.KEYCODE_POUND: return 35;
            default:
                if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) return 48 + (k - KeyEvent.KEYCODE_0);
                return 0;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (view == null) return super.dispatchKeyEvent(e);   // game belum mulai (menunggu layout pertama)
        int code = mapKey(e.getKeyCode());
        if (code != 0 && e.getRepeatCount() == 0) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) { view.sendKey(true, code); return true; }
            if (e.getAction() == KeyEvent.ACTION_UP) { view.sendKey(false, code); return true; }
        }
        if (code != 0) return true;
        return super.dispatchKeyEvent(e);
    }
}
