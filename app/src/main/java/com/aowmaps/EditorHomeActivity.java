package com.aowmaps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.aowmaps.tool.CampaignSet;
import com.aowmod.gl.android.MapSync;

/**
 * Rumah Map Editor di dalam game: Custom Campaign, Custom Map, Difficulty, lalu
 * Terapkan ke game. Map otomatis dari game — tidak ada Buka JAR/APK, Edit map
 * langsung, Simpan APK, atau kunci tanda tangan lagi. Save di editor hanya masuk
 * area kerja (editor-maps/ + difficulty.pending.json); game berubah baru sesudah
 * Terapkan ke game ditekan di sini.
 */
public class EditorHomeActivity extends Activity {
    private TextView ccInfo, mapInfo, diffInfo, applyInfo, statusInfo;
    private Button discardBtn, retryBtn;
    private boolean built;   // kartu menu awal sudah dibangun (fase 2 onCreate)
    private final android.os.Handler uiHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private LinearLayout applyCard;
    private final java.util.List<View> cards = new java.util.ArrayList<View>();
    private final java.util.List<LinearLayout> cardViews = new java.util.ArrayList<LinearLayout>();
    private boolean busy;   // Terapkan/Buang/Pulihkan sedang jalan di thread latar

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);   // tema Classic/Special pilihan tersimpan
        // Fase 1: layar Memuat sesederhana mungkin, ditampilkan SEGERA. Menekan
        // MAP EDITOR harus langsung terlihat berpindah dari game; membangun kartu
        // + memuat class layar lain + muat data tidak boleh menahan frame pertama
        // (gejala HP: game hang agak lama, lalu hitam semua, not responding).
        LinearLayout loading = new LinearLayout(this);
        loading.setOrientation(LinearLayout.VERTICAL);
        loading.setGravity(Gravity.CENTER);
        loading.setBackgroundColor(Ui.PANEL_BG);
        loading.setPadding(dp(24), dp(24), dp(24), dp(24));
        TextView lt = new TextView(this);
        lt.setText("Map Editor\nMemuat...");
        lt.setTextSize(18);
        lt.setTypeface(Typeface.DEFAULT_BOLD);
        lt.setTextColor(Ui.GOLD);
        lt.setGravity(Gravity.CENTER);
        loading.addView(lt);
        Button lback = Ui.button(this, "Kembali ke game", 14, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 14, "Kembali ke game") + dp(24), dp(44));
        lbp.topMargin = dp(16);
        lbp.gravity = Gravity.CENTER_HORIZONTAL;
        loading.addView(lback, lbp);
        setContentView(loading);
        Ui.immersive(this);   // sesudah content terpasang, seperti MainActivity game
        // Fase 2 sesudah frame pertama: bangun kartu menu awal + mulai muat data.
        loading.post(new Runnable() { public void run() {
            if (!isFinishing()) buildHome();
        } });
    }

    private void buildHome() {
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.PANEL_BG);
        root.setOrientation(LinearLayout.VERTICAL);
        // Margin kiri = kanan (permintaan user 2026-12-23): kartu dipanjangkan ke
        // kiri sampai marginnya sama dengan kanan. Inset notch TIDAK ditambahkan ke
        // padding root (itu yang membuat margin kiri jauh lebih besar di screenshot),
        // tapi ditambahkan ke padding DALAM kartu di sisi notch, jadi tepi kartu
        // simetris dan teksnya tetap tidak tertutup kamera.
        final LinearLayout homeRoot = root;
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
                int l = 0, r = 0, t = 0, b = 0;
                if (android.os.Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
                    android.view.DisplayCutout cut = in.getDisplayCutout();
                    l = cut.getSafeInsetLeft(); r = cut.getSafeInsetRight();
                    t = cut.getSafeInsetTop(); b = cut.getSafeInsetBottom();
                }
                homeRoot.setPadding(dp(12), dp(12) + t, dp(12), dp(12) + b);
                // Teks kartu sejajar teks tombol Buang di bawahnya (permintaan user):
                // tombol Buang selebar teks+34dp dan teksnya di tengah, jadi teks
                // mulai 17dp dari tepi kiri tombol = tepi kiri kartu. Inset notch
                // tidak ditambahkan lagi (itu yang membuat teks kartu jauh ke kanan).
                for (LinearLayout c : cardViews)
                    c.setPadding(dp(17), dp(4), dp(16), dp(4));
                return in;
            }
        });
        root.requestApplyInsets();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Map Editor");
        title.setTextSize(19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Ui.GOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        // Pemilih UI di atas, kiri Kembali ke game (permintaan user): hanya kotak
        // Classic/Special, tanpa label/penjelasan. Classic = putih/abu sebelumnya,
        // Special = ungu seperti game, default Special. Tersimpan dan langsung
        // berlaku ke seluruh editor (layar ini dibuat ulang dengan tema baru).
        Button uiClassic = Ui.button(this, "Classic", 12, new View.OnClickListener() {
            public void onClick(View v) {
                if (Ui.classic) return;
                Ui.setClassic(EditorHomeActivity.this, true);
                recreate();
            }
        });
        Ui.setBtnState(uiClassic, Ui.classic);
        LinearLayout.LayoutParams ucp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Classic") + dp(16), dp(40));
        ucp.rightMargin = dp(8);
        head.addView(uiClassic, ucp);
        Button uiSpecial = Ui.button(this, "Special", 12, new View.OnClickListener() {
            public void onClick(View v) {
                if (!Ui.classic) return;
                Ui.setClassic(EditorHomeActivity.this, false);
                recreate();
            }
        });
        Ui.setBtnState(uiSpecial, !Ui.classic);
        LinearLayout.LayoutParams usp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Special") + dp(16), dp(40));
        usp.rightMargin = dp(8);
        head.addView(uiSpecial, usp);
        Button back = Ui.button(this, "Kembali ke game", 14, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        head.addView(back, new LinearLayout.LayoutParams(
                Ui.colWidth(this, 14, "Kembali ke game") + dp(12), dp(40)));
        root.addView(head);

        TextView sub = new TextView(this);
        sub.setText("Map diambil otomatis dari game ini. Simpan dulu di editor, lalu tekan "
                + "Terapkan ke game agar berlaku — tanpa simpan APK atau instal ulang.");
        sub.setTextSize(12);
        sub.setTextColor(Ui.MUTED);
        sub.setPadding(0, dp(2), 0, dp(6));
        root.addView(sub);

        statusInfo = new TextView(this);
        statusInfo.setText("Memuat...");
        statusInfo.setTextSize(12);
        statusInfo.setTextColor(Ui.GOLD);
        statusInfo.setPadding(0, 0, 0, dp(6));
        root.addView(statusInfo);

        // Empat kartu dibesarkan SAMA RATA mengisi sisa tinggi (weight 1 tiap kartu,
        // permintaan user): baris Buang/Pulihkan turun ke bawah, margin bawahnya
        // 12dp sama seperti margin atas tombol Kembali ke game. Tanpa scroll:
        // seluruh menu awal selalu muat Show maupun Hide.
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        ccInfo = new TextView(this);
        ccInfo.setText("Memuat...");
        col.addView(track(card("Custom Campaign", ccInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, CampaignListActivity.class));
            }
        })), cardLp(false));

        mapInfo = new TextView(this);
        mapInfo.setText("Memuat...");
        col.addView(track(card("Custom Map", mapInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, CustomMapActivity.class));
            }
        })), cardLp(true));

        diffInfo = new TextView(this);
        col.addView(track(card("Difficulty", diffInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, DifficultyActivity.class));
            }
        })), cardLp(true));

        applyInfo = new TextView(this);
        applyInfo.setText("Memuat...");
        LinearLayout applyCard = track(card("Terapkan ke game", applyInfo, new View.OnClickListener() {
            public void onClick(View v) { confirmApply(); }
        }));
        col.addView(applyCard, cardLp(true));
        this.applyCard = applyCard;

        // Buang + Pulihkan (+ Coba muat lagi bila gagal) satu baris di bawah kartu,
        // supaya seluruh menu awal muat di 720px tanpa kartu Terapkan terpotong.
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        discardBtn = Ui.button(this, "Buang perubahan belum diterapkan", 12, new View.OnClickListener() {
            public void onClick(View v) { confirmDiscard(); }
        });
        track(discardBtn);
        bottomRow.addView(discardBtn, new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Buang perubahan belum diterapkan") + dp(16), dp(38)));

        retryBtn = Ui.button(this, "Coba muat lagi", 12, new View.OnClickListener() {
            public void onClick(View v) { retryBtn.setVisibility(View.GONE); startLoad(); }
        });
        retryBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams rbp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Coba muat lagi") + dp(16), dp(38));
        rbp.leftMargin = dp(8);
        bottomRow.addView(retryBtn, rbp);

        Button reset = Ui.button(this, "Pulihkan map asli", 12, new View.OnClickListener() {
            public void onClick(View v) { confirmReset(); }
        });
        track(reset);
        reset.setBackground(Ui.btnDrawable(this, Ui.DANGER));
        reset.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Pulihkan map asli") + dp(16), dp(38));
        rp.leftMargin = dp(8);
        bottomRow.addView(reset, rp);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(8);
        col.addView(bottomRow, rowLp);

        root.addView(col, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.immersive(this);
        built = true;
        setCardsEnabled(false);
        startLoad();
    }

    /** Muat data editor di thread latar; status tahap + detik terlihat di layar,
     *  gagal menampilkan sebabnya dan tombol Coba muat lagi. Kembali ke game
     *  selalu bisa (tombolnya tidak ikut dinonaktifkan). */
    private void startLoad() {
        final long t0 = System.currentTimeMillis();
        final Runnable tick = new Runnable() { public void run() {
            if (isFinishing() || Session.isLoaded() || Session.loadError != null) return;
            long detik = (System.currentTimeMillis() - t0) / 1000;
            setStatus("Memuat... tahap: " + Session.loadStage
                    + (detik >= 3 ? " (" + detik + " detik)" : ""));
            uiHandler.postDelayed(this, 500);
        } };
        uiHandler.postDelayed(tick, 500);
        Session.ensureLoadedAsync(this, new Runnable() { public void run() {
            uiHandler.removeCallbacks(tick);
            if (Session.loadError != null) {
                // Jangan finish diam-diam: sebabnya harus terbaca di layar.
                setStatus(Session.loadError);
                if (applyInfo != null) applyInfo.setText("Gagal dimuat — lihat pesan di atas");
                if (retryBtn != null) retryBtn.setVisibility(View.VISIBLE);
                setCardsEnabled(false);
                return;
            }
            setStatus(Session.loadWarning);
            setCardsEnabled(true);
            refresh();
        } });
    }

    private LinearLayout track(LinearLayout c) { cards.add(c); cardViews.add(c); return c; }

    /** Baris status hanya memakan tempat bila ada isinya (kosong = isi menu naik). */
    private void setStatus(String text) {
        if (statusInfo == null) return;
        statusInfo.setText(text == null ? "" : text);
        statusInfo.setVisibility(text == null || text.length() == 0 ? View.GONE : View.VISIBLE);
    }
    private Button track(Button b) { cards.add(b); return b; }

    private void setCardsEnabled(boolean on) {
        for (View v : cards) {
            v.setEnabled(on && !busy);
            v.setAlpha(on && !busy ? 1f : 0.55f);
        }
    }

    /** Layout kartu menu awal: tinggi 0 + weight 1 = empat kartu sama rata. */
    private LinearLayout.LayoutParams cardLp(boolean gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        if (gap) lp.topMargin = dp(6);
        return lp;
    }

    /** Kartu menu: judul tebal + keterangan, seluruh kartu bisa diketuk. Tingginya
     *  dari weight (empat kartu sama rata mengisi sisa layar, lihat cardLp). */
    private LinearLayout card(String title, TextView info, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.btnDrawable(this, Ui.BTN));
        c.setPadding(dp(17), dp(4), dp(16), dp(4));   // teks sejajar teks Buang (17dp)
        c.setClickable(true);
        c.setOnClickListener(l);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Ui.TEXT);
        texts.addView(t);
        info.setTextSize(12);
        info.setTextColor(Ui.MUTED);
        texts.addView(info);
        c.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView arrow = new TextView(this);
        arrow.setText(">");
        arrow.setTextSize(18);
        arrow.setTextColor(Ui.GOLD);
        c.addView(arrow);
        return c;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (built && Session.project != null) refresh();
    }

    private void refresh() {
        if (!built || Session.project == null || busy) return;
        if (!Session.pendingKnown()) {
            applyInfo.setText("Memeriksa perubahan belum diterapkan...");
            Session.refreshPendingAsync(this, new Runnable() { public void run() { refresh(); } });
            // keterangan campaign/map/difficulty di bawah tetap diisi sekarang
        }
        CampaignSet cs = Session.campaigns;
        ccInfo.setText(cs == null || cs.items.isEmpty()
                ? "Belum ada campaign"
                : cs.size() + " campaign, " + cs.totalMissions() + " misi");
        diffInfo.setText("Atur isi tiap level Easy..Impossible, preset, import/export JSON"
                + (Session.pendingKnown() && Session.hasDifficultyPending()
                        ? " — ada perubahan belum diterapkan" : ""));
        mapInfo.setText(Session.project.maps.size()
                + " map (K1..K7 kampanye + semua map), map baru, dan import");
        boolean known = Session.pendingKnown();
        boolean pending = known && Session.hasPending();
        if (known) applyInfo.setText(pending
                ? "Ada perubahan belum diterapkan: " + Session.pendingSummary().replace("\n", "; ")
                : "Semua perubahan sudah diterapkan");
        applyCard.setBackground(Ui.btnDrawable(this, pending ? Ui.BTN_ON : Ui.BTN));
        discardBtn.setEnabled(pending && !busy);
        discardBtn.setBackground(Ui.btnDrawable(this, pending ? Ui.DANGER : Ui.BTN));
        discardBtn.setTextColor(pending ? Color.WHITE : Ui.MUTED);
    }

    /**
     * Konfirmasi SELALU muncul sebelum apa pun diterapkan (permintaan user).
     * Bila status pending belum diketahui, diff dihitung di latar dulu lalu dialog
     * ditampilkan — menekan kartu tidak boleh terasa tidak terjadi apa-apa.
     * Batal = tidak ada yang berubah, pending tetap ada.
     */
    private void confirmApply() {
        if (busy) return;
        if (!Session.pendingKnown()) {
            applyInfo.setText("Memeriksa perubahan belum diterapkan...");
            Session.refreshPendingAsync(this, new Runnable() { public void run() {
                refresh();
                if (!isFinishing()) confirmApply();
            } });
            return;
        }
        boolean pending = Session.hasPending();
        new AlertDialog.Builder(this)
                .setTitle("Terapkan ke game?")
                .setMessage(pending
                        ? Session.pendingSummary()
                                + "\n\nPerubahan masuk ke game sekarang: daftar map/campaign "
                                + "diperbarui dan save data map yang isinya berubah akan dihapus. "
                                + "Difficulty berlaku mulai misi/load berikutnya."
                        : "Tidak ada perubahan yang belum diterapkan.\n\n"
                                + "Semua perubahan editor sudah masuk ke game; "
                                + "menekan Terapkan tidak mengubah apa pun.")
                .setPositiveButton("Terapkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (!Session.hasPending()) {
                            Toast.makeText(EditorHomeActivity.this,
                                    "Semua perubahan sudah diterapkan.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        busy = true; setCardsEnabled(true);
                        applyInfo.setText("Menerapkan ke game...");
                        Session.runAsync(EditorHomeActivity.this,
                                new java.util.concurrent.Callable<String>() {
                                    public String call() { return Session.applyToGame(); }
                                },
                                new Session.Done() { public void accept(String err) {
                                    busy = false; setCardsEnabled(true);
                                    refresh();
                                    Toast.makeText(EditorHomeActivity.this,
                                            err != null ? err : "Perubahan diterapkan ke game.",
                                            Toast.LENGTH_LONG).show();
                                } });
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDiscard() {
        new AlertDialog.Builder(this)
                .setTitle("Buang perubahan belum diterapkan?")
                .setMessage("Area kerja editor dikembalikan ke data game saat ini. "
                        + "Perubahan tersimpan yang belum diterapkan hilang; game tidak berubah.")
                .setPositiveButton("Buang", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        busy = true; setCardsEnabled(true);
                        applyInfo.setText("Membuang perubahan belum diterapkan...");
                        Session.runAsync(EditorHomeActivity.this,
                                new java.util.concurrent.Callable<String>() {
                                    public String call() {
                                        return Session.discardPending(EditorHomeActivity.this);
                                    }
                                },
                                new Session.Done() { public void accept(String err) {
                                    busy = false; setCardsEnabled(true);
                                    if (err != null) {
                                        setStatus(err);
                                        Toast.makeText(EditorHomeActivity.this, err,
                                                Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    refresh();
                                    Toast.makeText(EditorHomeActivity.this,
                                            "Perubahan belum diterapkan dibuang.",
                                            Toast.LENGTH_LONG).show();
                                } });
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Pulihkan map asli?")
                .setMessage("Area kerja editor dikembalikan seperti bawaan game. Game belum "
                        + "berubah sampai kamu menekan Terapkan ke game; saat diterapkan, edit, "
                        + "map baru, dan campaign buatanmu hilang dari game dan save map yang "
                        + "isinya berubah ikut dihapus.\n\nIni tidak bisa dibatalkan.")
                .setPositiveButton("Pulihkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        busy = true; setCardsEnabled(true);
                        applyInfo.setText("Memulihkan map asli di editor...");
                        Session.runAsync(EditorHomeActivity.this,
                                new java.util.concurrent.Callable<String>() {
                                    public String call() {
                                        MapSync.lastError = null;
                                        MapSync.resetStagingToBundled();
                                        if (MapSync.lastError != null)
                                            return "Gagal memulihkan: " + MapSync.lastError;
                                        return Session.reload(EditorHomeActivity.this);
                                    }
                                },
                                new Session.Done() { public void accept(String err) {
                                    busy = false; setCardsEnabled(true);
                                    if (err != null) {
                                        setStatus(err);
                                        Toast.makeText(EditorHomeActivity.this, err,
                                                Toast.LENGTH_LONG).show();
                                        if (Session.project != null) refresh();
                                        return;
                                    }
                                    refresh();
                                    Toast.makeText(EditorHomeActivity.this,
                                            "Map asli dipulihkan di editor. Tekan Terapkan ke game agar berlaku.",
                                            Toast.LENGTH_LONG).show();
                                } });
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) Ui.immersive(this);   // dialog/papan ketik bisa mengeluarkan dari immersive
    }
}
