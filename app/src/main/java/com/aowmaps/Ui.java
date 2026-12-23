package com.aowmaps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * Ukuran dan rangka bersama layar editor landscape (satu tempat, dipakai semua layar).
 * Lebar tombol DIUKUR dari teks terpanjang yang mungkin muncul + padding — bukan weight
 * seperlima layar seperti editor portrait lama — jadi teks tidak terpotong pada skala font
 * berapa pun dan tombol tidak kosong. Tinggi sel panel edit = sepersepuluh tinggi layar
 * (lantai 34 dp, langit-langit 48 dp): di HP landscape 360 dp, 10 baris panel (alat kiri
 * maupun aksi kanan termasuk yang terkunci) pas tanpa menggulir. Tombol daftar 44 dp.
 */
final class Ui {
    static final int TEXT_SP = 12;          // tombol panel edit
    // Palet dari game sendiri: ungu gelap bg_menu/bg_loading, teks lavender HUD
    // (HudOverlay INK #D7C3FF), aksen emas kotak unit (#FFD52B), hijau musuh untuk
    // keadaan aktif/terpilih. Editor terasa bagian game, bukan aplikasi abu-abu.
    // Dua tema UI editor (pilihan di menu awal, tersimpan, default Special):
    // Special = ungu seperti game (di bawah), Classic = putih/abu sebelum poles
    // ungu. Warna-warna ini TIDAK final: applyTheme() mengisinya dari pilihan
    // tersimpan sebelum layar dibangun, jadi semua layar/dialog ikut tema yang sama.
    static boolean classic;
    static int BTN = 0xFF34204F;        // ungu panel tombol
    static int BTN_ON = 0xFF2E7D32;     // hijau = aktif/terpilih/pending diterapkan
    static int PANEL_BG = 0xFF1D1030;   // ungu gelap latar panel/window
    static int TEXT = 0xFFEDE6FF;       // lavender terang, terbaca di panel gelap
    static int MUTED = 0xFFB9A8D9;      // lavender redup untuk keterangan
    static int GOLD = 0xFFFFD52B;       // aksen emas HUD
    static int DANGER = 0xFF8E2434;     // merah gelap tombol berbahaya
    static int ROW_BG = 0xFF271845;     // baris daftar/selang-seling
    static int STROKE = 0xFF6E559E;     // bingkai tombol biasa
    static int TAB_ON = 0xFF5E3A8C;     // tab terpilih (Campaign Misi/Intro)
    static int OVERLAY_BG = 0xB31D1030; // overlay judul di atas peta
    static int WARN_TEXT = 0xFFFFD52B;  // teks peringatan
    static int ERR_TEXT = 0xFFFF8A80;   // teks galat
    static int CHECK_ERR_BG = 0xFF4A1620, CHECK_WARN_BG = 0xFF4A3410, CHECK_OK_BG = 0xFF1E4023;
    static int CHECK_WARN_FG = 0xFFFFB74D;

    private static final String PREF = "editor-ui";
    private static final String KEY_CLASSIC = "classic";

    static boolean isClassic(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_CLASSIC, false);   // default Special
    }

    static void setClassic(Context c, boolean on) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_CLASSIC, on).apply();
    }

    /**
     * Pasang tema pilihan tersimpan: palet warna di atas + tema XML (dialog,
     * popup, slider, switch, EditText). Dipanggil PERTAMA di onCreate tiap layar
     * editor, sebelum view dibangun.
     */
    static void applyTheme(Activity a) {
        classic = isClassic(a);
        if (classic) {
            BTN = 0xFFE0E0E0; BTN_ON = 0xFF2E7D32; PANEL_BG = 0xFFFAFAFA;
            TEXT = 0xFF212121; MUTED = 0xFF616161; GOLD = 0xFF1565C0;
            DANGER = 0xFFC62828; ROW_BG = 0xFFEEEEEE; STROKE = 0xFFBDBDBD;
            TAB_ON = 0xFFBBDEFB; OVERLAY_BG = 0xB3FFFFFF;
            WARN_TEXT = 0xFFEF6C00; ERR_TEXT = 0xFFC62828;
            CHECK_ERR_BG = 0xFFFFEBEE; CHECK_WARN_BG = 0xFFFFF3E0; CHECK_OK_BG = 0xFFE8F5E9;
            CHECK_WARN_FG = 0xFFEF6C00;
            a.setTheme(com.aowmod.gl.android.R.style.Theme_AoW2_Editor_Classic);
        } else {
            BTN = 0xFF34204F; BTN_ON = 0xFF2E7D32; PANEL_BG = 0xFF1D1030;
            TEXT = 0xFFEDE6FF; MUTED = 0xFFB9A8D9; GOLD = 0xFFFFD52B;
            DANGER = 0xFF8E2434; ROW_BG = 0xFF271845; STROKE = 0xFF6E559E;
            TAB_ON = 0xFF5E3A8C; OVERLAY_BG = 0xB31D1030;
            WARN_TEXT = 0xFFFFD52B; ERR_TEXT = 0xFFFF8A80;
            CHECK_ERR_BG = 0xFF4A1620; CHECK_WARN_BG = 0xFF4A3410; CHECK_OK_BG = 0xFF1E4023;
            CHECK_WARN_FG = 0xFFFFB74D;
            a.setTheme(com.aowmod.gl.android.R.style.Theme_AoW2_Editor);
        }
    }

    private Ui() {}

    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static DisplayMetrics metrics(Context c) { return c.getResources().getDisplayMetrics(); }

    /**
     * Lebar kolom = teks terpanjang dari label yang MUNGKIN muncul + padding 9+9 dp.
     * Diukur dengan typeface tombol (sans-serif-medium di kebanyakan tema, lebih lebar dari
     * Paint bawaan) dan margin ekstra: di HP user label kolom kedua sempat terpotong
     * (Bucket/Remove/R-Point) karena ukuran pas-pasan ditambah scrollbar panel yang
     * memakan lebar isi. Scrollbar sekarang mati dan margin ini menjaga teks utuh.
     */
    static int colWidth(Context c, int sp, String... labels) {
        Paint p = new Paint();
        p.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        p.setTextSize(sp * metrics(c).scaledDensity);
        float w = 0;
        for (String s : labels) if (s != null) w = Math.max(w, p.measureText(s));
        return (int) Math.ceil(w) + dp(c, 18);
    }

    /** Tinggi sel panel edit: sepersepuluh tinggi layar, lantai 34 dp, langit-langit 48 dp. */
    static int cellH(Activity a) {
        int usable = metrics(a).heightPixels;
        return Math.max(dp(a, 34), Math.min(dp(a, 48), usable / 10));
    }

    static Button button(Context c, String text, int sp, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(text);
        b.setTextSize(sp);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setMinWidth(0); b.setMinimumWidth(0);       // tema OEM bisa memaksa 64-88 dp
        b.setMinHeight(0); b.setMinimumHeight(0);     // dan tinggi 48+ dp: itulah tombol raksasa lama
        b.setIncludeFontPadding(false);
        b.setPadding(dp(c, 6), 0, dp(c, 6), 0);
        b.setBackground(btnDrawable(c, BTN));
        b.setTextColor(TEXT);
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    /** Latar tombol game: isian ungu/hijau + bingkai emas tipis + sudut membulat kecil. */
    static android.graphics.drawable.GradientDrawable btnDrawable(Context c, int fill) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, 4));
        d.setStroke(Math.max(1, dp(c, 1)), fill == BTN_ON ? GOLD : STROKE);
        return d;
    }

    /** Pasang keadaan tombol aktif (hijau) / biasa (ungu) lengkap dengan bingkainya. */
    static void setBtnState(Button b, boolean on) {
        b.setBackground(btnDrawable(b.getContext(), on ? BTN_ON : BTN));
        b.setTextColor(on ? Color.WHITE : TEXT);
    }

    static Button button(Context c, String text, View.OnClickListener l) {
        return button(c, text, TEXT_SP, l);
    }

    /** Tombol selebar kolom, setinggi sel-2dp, dengan jarak 1 dp keliling. */
    static LinearLayout.LayoutParams cell(int w, int cellH, Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w - dp(c, 2), cellH - dp(c, 2));
        lp.setMargins(dp(c, 1), dp(c, 1), dp(c, 1), dp(c, 1));
        return lp;
    }

    /** Matikan scrollbar (permintaan user): gulir tetap bekerja, batangnya tidak digambar. */
    static void noScrollBars(View v) {
        v.setVerticalScrollBarEnabled(false);
        v.setHorizontalScrollBarEnabled(false);
        v.setScrollbarFadingEnabled(true);
    }

    /** Panel tegak yang menggulir, latar penuh, tanpa scrollbar. */
    static ScrollView panel(Context c, LinearLayout content) {
        ScrollView s = new ScrollView(c);
        s.setFillViewport(true);
        noScrollBars(s);
        s.setOverScrollMode(View.OVER_SCROLL_NEVER);
        s.setBackgroundColor(PANEL_BG);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.TOP);
        s.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        return s;
    }

    /**
     * Padding hanya untuk cutout (notch) + base. Insets sistem (status/navigation bar) SENGAJA
     * tidak ditambahkan: semua layar editor immersive seperti game (bar disembunyikan, layout
     * fullscreen), tapi getSystemWindowInsetTop() tetap melaporkan tinggi status bar walau
     * tersembunyi — menambahkannya sebagai padding menyisakan strip kosong selebar layar di
     * atas (bug screenshot HP 2026-12-22). Di landscape notch ada di kiri/kanan, di situlah
     * padding memang dibutuhkan supaya panel tidak tertutup kamera.
     */
    static void insets(final View root, final int base) {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int l = 0, t = 0, r = 0, b = 0;
                if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
                    android.view.DisplayCutout cut = in.getDisplayCutout();
                    l = Math.max(l, cut.getSafeInsetLeft());
                    t = Math.max(t, cut.getSafeInsetTop());
                    r = Math.max(r, cut.getSafeInsetRight());
                    b = Math.max(b, cut.getSafeInsetBottom());
                }
                v.setPadding(l + base, t + base, r + base, b + base);
                return in;
            }
        });
        root.requestApplyInsets();
    }

    /**
     * Semua layar editor immersive seperti game: status + navigation bar disembunyikan, layout
     * fullscreen, cutout mode sama dengan MainActivity game (ALWAYS di API 30+, tema
     * Theme.AoW2.Editor mendeklarasikannya statis supaya Samsung Auto = Show). Latar window
     * warna panel ungu gelap, supaya area notch/inset tidak jadi strip putih/hitam sisa.
     * Hide Camera Cutout: sistem mengecilkan window, layout mengikuti ukuran window nyata.
     * Dipanggil di onCreate dan lagi di onWindowFocusChanged (dialog/papan ketik bisa
     * mengeluarkan dari immersive). windowSoftInputMode adjustResize tetap dari Manifest.
     */
    static void immersive(Activity a) {
        // Tahan banting: kegagalan immersive di satu OEM tidak boleh menggagalkan
        // buka editor (exception di onCreate = layar hitam). Tiap langkah dijaga.
        try { immersive0(a); } catch (Throwable t) {
            com.aowmod.gl.android.Host.log("editor immersive gagal (diabaikan): " + t);
        }
    }

    private static void immersive0(Activity a) {
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(PANEL_BG));
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            a.getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            // Sama seperti MainActivity game: layout di belakang bar + controller immersive.
            a.getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController ctl = a.getWindow().getInsetsController();
            if (ctl != null) {
                ctl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctl.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        a.getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /**
     * Gerbang muat async untuk layar editor: bila Session belum termuat (proses
     * direkreasi langsung di layar ini), tampilkan "Memuat..." sekarang juga dan
     * muat di thread latar, lalu activity dibuat ulang dengan data siap. True =
     * pemanggil berhenti di sini (jangan bangun UI). Muat di main thread membuat
     * ANR layar hitam di HP (2026-12-23).
     */
    static boolean loadingGate(final Activity a) {
        if (Session.isLoaded()) return false;
        immersive(a);
        // Layar Memuat yang selalu punya jalan keluar: status tahap + tombol
        // Kembali. Gagal muat menampilkan sebabnya di layar, bukan toast lalu
        // finish diam-diam / layar hitam.
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(PANEL_BG);
        root.setPadding(dp(a, 24), dp(a, 24), dp(a, 24), dp(a, 24));
        final android.widget.TextView t = new android.widget.TextView(a);
        t.setText("Memuat Map Editor...");
        t.setTextSize(16);
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        root.addView(t);
        Button back = button(a, "Kembali", 14, new View.OnClickListener() {
            public void onClick(View v) { a.finish(); }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                colWidth(a, 14, "Kembali") + dp(a, 24), dp(a, 44));
        bp.topMargin = dp(a, 16);
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(back, bp);
        a.setContentView(root);
        final long t0 = System.currentTimeMillis();
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable tick = new Runnable() { public void run() {
            if (a.isFinishing() || Session.isLoaded() || Session.loadError != null) return;
            long detik = (System.currentTimeMillis() - t0) / 1000;
            t.setText("Memuat Map Editor...\nTahap: " + Session.loadStage
                    + (detik >= 3 ? " (" + detik + " detik)" : ""));
            h.postDelayed(this, 500);
        } };
        h.postDelayed(tick, 500);
        Session.ensureLoadedAsync(a, new Runnable() { public void run() {
            h.removeCallbacks(tick);
            if (Session.loadError != null) {
                t.setText("Map Editor gagal dimuat.\n\n" + Session.loadError);
                t.setTextSize(13);
            } else {
                a.recreate();
            }
        } });
        return true;
    }

    /** Dialog form besar: 92% layar, bukan kotak tengah bawaan yang menyisakan ruang kosong. */
    static AlertDialog big(Activity a, AlertDialog d) {
        if (!d.isShowing()) d.show();
        if (d.getWindow() != null) {
            // Ukuran window nyata (Hide Camera Cutout lebih sempit dari display penuh).
            View decor = a.getWindow().getDecorView();
            int w = decor.getWidth(), h = decor.getHeight();
            if (w <= 0 || h <= 0) { DisplayMetrics m = metrics(a); w = m.widthPixels; h = m.heightPixels; }
            d.getWindow().setLayout((int) (w * 0.92f), (int) (h * 0.92f));
        }
        return d;
    }

    static AlertDialog.Builder bigBuilder(Activity a) { return new AlertDialog.Builder(a); }

    /** Dialog teks penuh (info/petunjuk panjang, pesan simpan yang ditolak). */
    static void message(Activity a, String title, String text) {
        android.widget.TextView t = new android.widget.TextView(a);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(TEXT);
        t.setPadding(dp(a, 16), dp(a, 8), dp(a, 16), dp(a, 8));
        ScrollView s = new ScrollView(a);
        noScrollBars(s);
        s.addView(t);
        big(a, new AlertDialog.Builder(a).setTitle(title).setView(s)
                .setPositiveButton("Tutup", null).create());
    }
}
