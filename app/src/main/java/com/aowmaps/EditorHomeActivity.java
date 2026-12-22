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
 * Rumah Map Editor di dalam game: Custom Campaign di atas, Custom Map di bawahnya.
 * Map otomatis dari game — tidak ada Buka JAR/APK, Edit map langsung, Simpan APK,
 * atau kunci tanda tangan lagi; tiap simpan langsung sinkron ke game.
 */
public class EditorHomeActivity extends Activity {
    private TextView ccInfo, mapInfo, diffInfo;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.immersive(this);   // fullscreen seperti game, tanpa strip status bar
        String err = Session.ensureLoaded(this);
        if (err != null) { Toast.makeText(this, err, Toast.LENGTH_LONG).show(); finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.insets(root, dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Map Editor");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button back = Ui.button(this, "Kembali ke game", 14, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        head.addView(back, new LinearLayout.LayoutParams(
                Ui.colWidth(this, 14, "Kembali ke game") + dp(12), dp(44)));
        root.addView(head);

        TextView sub = new TextView(this);
        sub.setText("Map diambil otomatis dari game ini. Setiap simpan langsung berlaku di game — "
                + "tidak perlu simpan APK atau instal ulang.");
        sub.setTextSize(12);
        sub.setPadding(0, dp(4), 0, dp(10));
        root.addView(sub);

        ScrollView scroll = new ScrollView(this);
        Ui.noScrollBars(scroll);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        ccInfo = new TextView(this);
        col.addView(card("Custom Campaign", ccInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, CampaignListActivity.class));
            }
        }));

        mapInfo = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        col.addView(card("Custom Map", mapInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, CustomMapActivity.class));
            }
        }), lp);

        diffInfo = new TextView(this);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(10);
        col.addView(card("Difficulty", diffInfo, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(EditorHomeActivity.this, DifficultyActivity.class));
            }
        }), dlp);

        Button reset = Ui.button(this, "Pulihkan map asli", 12, new View.OnClickListener() {
            public void onClick(View v) { confirmReset(); }
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 12, "Pulihkan map asli") + dp(16), dp(40));
        rp.topMargin = dp(16);
        col.addView(reset, rp);

        scroll.addView(col);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        refresh();
    }

    /** Kartu menu setinggi 64 dp: judul tebal + keterangan, seluruh kartu bisa diketuk. */
    private LinearLayout card(String title, TextView info, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackgroundColor(Ui.BTN);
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
        t.setTextColor(Color.BLACK);
        texts.addView(t);
        info.setTextSize(12);
        info.setTextColor(0xFF333333);
        texts.addView(info);
        c.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView arrow = new TextView(this);
        arrow.setText(">");
        arrow.setTextSize(18);
        c.addView(arrow);
        return c;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Session.project != null) refresh();
    }

    private void refresh() {
        if (Session.project == null) return;
        CampaignSet cs = Session.campaigns;
        ccInfo.setText(cs == null || cs.items.isEmpty()
                ? "Belum ada campaign"
                : cs.size() + " campaign, " + cs.totalMissions() + " misi");
        diffInfo.setText("Atur isi tiap level Easy..Impossible, preset, import/export JSON");
        mapInfo.setText(Session.project.maps.size()
                + " map (K1..K7 kampanye + semua map), map baru, dan import");
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Pulihkan map asli?")
                .setMessage("Semua map dan Custom Campaign dikembalikan seperti bawaan game. "
                        + "Edit, map baru, dan campaign buatanmu hilang, dan save map yang isinya "
                        + "berubah ikut dihapus.\n\nIni tidak bisa dibatalkan.")
                .setPositiveButton("Pulihkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            MapSync.lastError = null;
                            MapSync.resetToBundled();
                            if (MapSync.lastError != null) throw new IllegalStateException(MapSync.lastError);
                        } catch (Throwable t) {
                            Toast.makeText(EditorHomeActivity.this,
                                    "Gagal memulihkan: " + t.getMessage(), Toast.LENGTH_LONG).show();
                            return;
                        }
                        String err = Session.reload(EditorHomeActivity.this);
                        if (err != null) {
                            Toast.makeText(EditorHomeActivity.this, err, Toast.LENGTH_LONG).show();
                            finish();
                            return;
                        }
                        refresh();
                        Toast.makeText(EditorHomeActivity.this,
                                "Map asli dipulihkan.", Toast.LENGTH_LONG).show();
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
