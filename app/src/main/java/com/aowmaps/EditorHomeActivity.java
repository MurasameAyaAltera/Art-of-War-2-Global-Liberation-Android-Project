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
    private TextView ccInfo, mapInfo, diffInfo, applyInfo;
    private Button discardBtn;
    private LinearLayout applyCard;
    private final java.util.List<View> cards = new java.util.ArrayList<View>();
    private boolean busy;   // Terapkan/Buang/Pulihkan sedang jalan di thread latar

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.immersive(this);   // fullscreen seperti game, tanpa strip status bar
        // UI dibangun dan ditampilkan DULU; muat map/migrasi staging/diff pending
        // di thread latar (Session.ensureLoadedAsync). Dulu semua itu di main
        // thread sebelum frame pertama -> layar hitam + ANR di HP (2026-12-23).

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.PANEL_BG);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.insets(root, dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Map Editor");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Ui.GOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button back = Ui.button(this, "Kembali ke game", 14, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        head.addView(back, new LinearLayout.LayoutParams(
                Ui.colWidth(this, 14, "Kembali ke game") + dp(12), dp(44)));
        root.addView(head);

        TextView sub = new TextView(this);
        sub.setText("Map diambil otomatis dari game ini. Simpan dulu di editor, lalu tekan "
                + "Terapkan ke game agar berlaku — tanpa simpan APK atau instal ulang.");
        sub.setTextSize(12);
        sub.setTextColor(Ui.MUTED);
        sub.setPadding(0, dp(4), 0, dp(10));
        root.addView(sub);

        ScrollView scroll = new ScrollView(this);
        Ui.noScrollBars(scroll);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        ccInfo = new TextView(this);
        ccInfo.setText("Memuat...");
        col.addView(track(card("Custom Campaign", ccInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, CampaignListActivity.class));
            }
        })));

        mapInfo = new TextView(this);
        mapInfo.setText("Memuat...");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        col.addView(track(card("Custom Map", mapInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, CustomMapActivity.class));
            }
        })), lp);

        diffInfo = new TextView(this);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(10);
        col.addView(track(card("Difficulty", diffInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, DifficultyActivity.class));
            }
        })), dlp);

        applyInfo = new TextView(this);
        applyInfo.setText("Memuat...");
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(10);
        LinearLayout applyCard = track(card("Terapkan ke game", applyInfo, new View.OnClickListener() {
            public void onClick(View v) { confirmApply(); }
        }));
        col.addView(applyCard, alp);
        this.applyCard = applyCard;

        discardBtn = Ui.button(this, "Buang perubahan belum diterapkan", 12, new View.OnClickListener() {
            public void onClick(View v) { confirmDiscard(); }
        });
        track(discardBtn);
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Buang perubahan belum diterapkan") + dp(16), dp(40));
        blp2.topMargin = dp(10);
        col.addView(discardBtn, blp2);

        Button reset = Ui.button(this, "Pulihkan map asli", 12, new View.OnClickListener() {
            public void onClick(View v) { confirmReset(); }
        });
        track(reset);
        reset.setBackground(Ui.btnDrawable(this, Ui.DANGER));
        reset.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Pulihkan map asli") + dp(16), dp(40));
        rp.topMargin = dp(16);
        col.addView(reset, rp);

        scroll.addView(col);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        setCardsEnabled(false);
        Session.ensureLoadedAsync(this, new Runnable() { public void run() {
            if (Session.loadError != null) {
                Toast.makeText(EditorHomeActivity.this, Session.loadError, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            setCardsEnabled(true);
            refresh();
        } });
    }

    private LinearLayout track(LinearLayout c) { cards.add(c); return c; }
    private Button track(Button b) { cards.add(b); return b; }

    private void setCardsEnabled(boolean on) {
        for (View v : cards) {
            v.setEnabled(on && !busy);
            v.setAlpha(on && !busy ? 1f : 0.55f);
        }
    }

    /** Kartu menu setinggi 64 dp: judul tebal + keterangan, seluruh kartu bisa diketuk. */
    private LinearLayout card(String title, TextView info, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.btnDrawable(this, Ui.BTN));
        c.setPadding(dp(16), dp(8), dp(16), dp(8));
        c.setMinimumHeight(dp(64));
        c.setClickable(true);
        c.setOnClickListener(l);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(17);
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
        if (Session.project != null) refresh();
    }

    private void refresh() {
        if (Session.project == null || busy) return;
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

    private void confirmApply() {
        if (!Session.pendingKnown()) { refresh(); return; }   // diff dihitung di latar dulu
        if (!Session.hasPending()) {
            Toast.makeText(this, "Semua perubahan sudah diterapkan.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Terapkan ke game?")
                .setMessage(Session.pendingSummary()
                        + "\n\nPerubahan masuk ke game sekarang: daftar map/campaign "
                        + "diperbarui dan save map yang isinya berubah dihapus. "
                        + "Difficulty berlaku mulai misi/load berikutnya.")
                .setPositiveButton("Terapkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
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
                                        Toast.makeText(EditorHomeActivity.this, err,
                                                Toast.LENGTH_LONG).show();
                                        finish();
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
                                        Toast.makeText(EditorHomeActivity.this, err,
                                                Toast.LENGTH_LONG).show();
                                        if (Session.project == null) finish();
                                        else refresh();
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
