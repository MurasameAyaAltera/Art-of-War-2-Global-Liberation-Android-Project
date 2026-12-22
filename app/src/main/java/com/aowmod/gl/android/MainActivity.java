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
        // Viewport dinamis: landscape = baris tetap 16, kolom dari rasio layar; portrait = 8 kolom, baris dari rasio layar.
        // Bridge.setCols/setRows dipanggil SEBELUM view dan game dibuat.
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int rows, cols;
        if (LANDSCAPE) {
            int lw = Math.max(dm.widthPixels, dm.heightPixels), lh = Math.min(dm.widthPixels, dm.heightPixels);   // tahan onCreate yang sempat melihat dimensi portrait
            rows = 16;
            cols = GameView.colsFor(lw, lh, rows);
        } else {
            rows = GameView.rowsFor(dm.widthPixels, dm.heightPixels);
            cols = 8;
        }
        javax.microedition.lcdui.Bridge.setCols(cols);
        javax.microedition.lcdui.Bridge.setRows(rows);
        Host.log("viewport " + dm.widthPixels + "x" + dm.heightPixels + " -> " + cols + " kolom x " + rows + " baris");
        view = new GameView(this);
        setContentView(view);
        hideSystemUi();

        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) { Host.reportError(t.getName(), e); }
        });

        life.execute(new Runnable() {
            public void run() {
                try {
                    Host.log("startApp begin");
                    Host.applyDifficulty();   // difficulty.json -> zd.T sebelum misi apa pun
                    MapSync.syncOnBoot();   // maps/ bisa disalin manual selagi app mati; sebelum Maps.run membaca RMS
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
        int code = mapKey(e.getKeyCode());
        if (code != 0 && e.getRepeatCount() == 0) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) { view.sendKey(true, code); return true; }
            if (e.getAction() == KeyEvent.ACTION_UP) { view.sendKey(false, code); return true; }
        }
        if (code != 0) return true;
        return super.dispatchKeyEvent(e);
    }
}
