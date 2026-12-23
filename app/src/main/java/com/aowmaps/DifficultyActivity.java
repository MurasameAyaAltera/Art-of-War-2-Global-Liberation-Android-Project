package com.aowmaps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.aowmod.gl.android.DifficultyConfig;
import com.aowmod.gl.android.Host;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Difficulty Editor: isi tiap level difficulty (Easy..Impossible) bisa diubah
 * tanpa menambal JAR. Save menulis difficulty.pending.json (area kerja editor);
 * baru tombol Terapkan ke game di menu awal editor yang memasangnya ke
 * difficulty.json game — berlaku mulai misi/load berikutnya, tidak mengubah
 * misi yang sedang berjalan. Level yang dimainkan
 * tetap dipilih di menu game; layar ini hanya mengubah isi tiap level.
 * Format JSON sama dengan script Python lama (aow2-difficulty/1).
 */
public class DifficultyActivity extends Activity {
    private static final int REQ_IMPORT = 41, REQ_EXPORT = 42;

    private DifficultyConfig cfg;        // yang sedang diedit di layar
    private DifficultyConfig saved;      // yang terakhir tersimpan di berkas
    private int level = 1;               // Normal
    private LinearLayout rows;
    private Button[] tabs;
    private TextView status;

    private int dp(int v) { return Ui.dp(this, v); }
    /** Berkas area kerja editor; yang berlaku di game difficulty.json (dipasang saat Terapkan). */
    private File file() {
        File pending = Host.rootFile("difficulty.pending.json");
        return pending.isFile() ? pending : Host.rootFile("difficulty.json");
    }
    private File pendingFile() { return Host.rootFile("difficulty.pending.json"); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);   // tema Classic/Special pilihan tersimpan
        Ui.immersive(this);
        Host.initData(this);
        try {
            saved = DifficultyConfig.load(file());
        } catch (Throwable t) {
            saved = DifficultyConfig.defaults();
            Toast.makeText(this, "difficulty tersimpan rusak (" + t.getMessage()
                    + "), ditampilkan bawaan. Save akan menimpanya.", Toast.LENGTH_LONG).show();
        }
        cfg = saved.copy();

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.PANEL_BG);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.insets(root, dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Difficulty");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);
        status = new TextView(this);
        status.setTextSize(12);
        titles.addView(status);
        head.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button save = Ui.button(this, "Save", 14, new View.OnClickListener() {
            public void onClick(View v) { confirmSave(); }
        });
        save.setBackground(Ui.btnDrawable(this, Ui.BTN_ON));
        save.setTextColor(Color.WHITE);
        head.addView(save, new LinearLayout.LayoutParams(
                Ui.colWidth(this, 14, "Save") + dp(16), dp(44)));
        Button back = Ui.button(this, "Back", 14, new View.OnClickListener() {
            public void onClick(View v) { confirmBack(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 14, "Back") + dp(16), dp(44));
        blp.leftMargin = dp(8);
        head.addView(back, blp);
        root.addView(head);

        // Tab level
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabs = new Button[DifficultyConfig.LEVELS.length];
        for (int i = 0; i < tabs.length; i++) {
            final int lvl = i;
            tabs[i] = Ui.button(this, DifficultyConfig.LEVELS[i], 14, new View.OnClickListener() {
                public void onClick(View v) { level = lvl; rebuild(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp.setMargins(dp(2), dp(8), dp(2), dp(2));
            tabRow.addView(tabs[i], lp);
        }
        root.addView(tabRow);

        // Preset + import/export
        LinearLayout act = new LinearLayout(this);
        act.setOrientation(LinearLayout.HORIZONTAL);
        act.addView(action("Preset Bawaan", new View.OnClickListener() {
            public void onClick(View v) { confirmPreset("Bawaan sekarang", DifficultyConfig.defaults()); }
        }));
        act.addView(action("Preset Rebalance", new View.OnClickListener() {
            public void onClick(View v) { confirmPreset("Rebalance", DifficultyConfig.rebalance()); }
        }));
        act.addView(action("Reset", new View.OnClickListener() {
            public void onClick(View v) { confirmPreset("Bawaan sekarang (reset)", DifficultyConfig.defaults()); }
        }));
        act.addView(action("Import JSON", new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, REQ_IMPORT);
            }
        }));
        act.addView(action("Export JSON", new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, "difficulty.json");
                startActivityForResult(i, REQ_EXPORT);
            }
        }));
        root.addView(act);

        ScrollView scroll = new ScrollView(this);
        Ui.noScrollBars(scroll);
        scroll.setFillViewport(true);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        rebuild();
    }

    private Button action(String text, View.OnClickListener l) {
        Button b = Ui.button(this, text, 13, l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, 13, text) + dp(14), dp(40));
        lp.setMargins(dp(2), dp(4), dp(2), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    private void rebuild() {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setText(DifficultyConfig.LEVELS[i]
                    + (cfg.levelChangedFromDefault(i) ? " ●" : ""));
            Ui.setBtnState(tabs[i], i == level);
        }
        status.setText("Save di editor, lalu Terapkan ke game di menu awal. ● = diubah dari bawaan."
                + (cfg.sameAs(saved) ? "" : " Ada perubahan belum tersimpan."));
        rows.removeAllViews();
        String group = null;
        DifficultyConfig def = DifficultyConfig.defaults();
        for (int j = 0; j < DifficultyConfig.PARAMS.length; j++) {
            final DifficultyConfig.Param p = DifficultyConfig.PARAMS[j];
            final int idx = j;
            if (!p.group.equals(group)) {
                group = p.group;
                TextView g = new TextView(this);
                g.setText(group);
                g.setTextSize(15);
                g.setTypeface(Typeface.DEFAULT_BOLD);
                g.setPadding(0, dp(12), 0, dp(4));
                rows.addView(g);
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(Ui.ROW_BG);
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView label = new TextView(this);
            boolean changed = cfg.v[level][idx] != def.v[level][idx];
            label.setText(p.label + (changed ? " ●" : "")
                    + (p.kind == 2 ? "" : "  (" + DifficultyConfig.fmt(p.lo)
                            + ".." + DifficultyConfig.fmt(p.hi) + ")"));
            label.setTextSize(14);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            texts.addView(label);
            TextView help = new TextView(this);
            help.setText(p.help);
            help.setTextSize(11);
            help.setTextColor(Ui.MUTED);
            texts.addView(help);
            row.addView(texts, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (p.kind == 2) {
                Switch sw = new Switch(this);
                sw.setChecked(cfg.v[level][idx] != 0);
                sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                        cfg.v[level][idx] = on ? 1 : 0;
                        rebuild();
                    }
                });
                row.addView(sw);
            } else {
                final Button value = Ui.button(this, DifficultyConfig.fmt(cfg.v[level][idx]), 14,
                        new View.OnClickListener() {
                            public void onClick(View v) { editValue(p, idx); }
                        });
                final SeekBar slider = new SeekBar(this);
                final int steps = (int) Math.round((p.hi - p.lo) / p.step);
                slider.setMax(steps);
                slider.setProgress((int) Math.round((cfg.v[level][idx] - p.lo) / p.step));
                slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar s, int prog, boolean fromUser) {
                        if (!fromUser) return;
                        cfg.v[level][idx] = round1(p.lo + prog * p.step);
                        value.setText(DifficultyConfig.fmt(cfg.v[level][idx]));
                    }
                    public void onStartTrackingTouch(SeekBar s) { }
                    public void onStopTrackingTouch(SeekBar s) { rebuild(); }
                });
                Button minus = Ui.button(this, "−", 16, new View.OnClickListener() {
                    public void onClick(View v) { nudge(p, idx, -1); }
                });
                Button plus = Ui.button(this, "+", 16, new View.OnClickListener() {
                    public void onClick(View v) { nudge(p, idx, 1); }
                });
                row.addView(minus, new LinearLayout.LayoutParams(dp(42), dp(42)));
                row.addView(slider, new LinearLayout.LayoutParams(dp(190),
                        LinearLayout.LayoutParams.WRAP_CONTENT));
                row.addView(plus, new LinearLayout.LayoutParams(dp(42), dp(42)));
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                        Ui.colWidth(this, 14, "5000") + dp(14), dp(42));
                vlp.leftMargin = dp(6);
                row.addView(value, vlp);
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(4);
            rows.addView(row, rlp);
        }
        TextView note = new TextView(this);
        note.setText("Save hanya menyimpan di editor; tekan Terapkan ke game di menu awal "
                + "editor agar berlaku. Preset Bawaan = nilai game sekarang. Preset Rebalance = usulan script lama "
                + "(Impossible berat tapi bisa dimenangkan). Import/export JSON kompatibel dengan "
                + "script Python aow2_difficulty.py. Save game lama tetap bisa di-load.");
        note.setTextSize(11);
        note.setPadding(0, dp(12), 0, dp(12));
        rows.addView(note);
    }

    private static double round1(double x) { return Math.round(x * 10) / 10.0; }

    private void nudge(DifficultyConfig.Param p, int idx, int dir) {
        double x = round1(cfg.v[level][idx] + dir * p.step);
        if (x < p.lo) x = p.lo;
        if (x > p.hi) x = p.hi;
        cfg.v[level][idx] = x;
        rebuild();
    }

    private void editValue(final DifficultyConfig.Param p, final int idx) {
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER
                | (p.kind == 1 ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        in.setText(DifficultyConfig.fmt(cfg.v[level][idx]));
        in.setSelection(in.getText().length());
        new AlertDialog.Builder(this)
                .setTitle(p.label + " — " + DifficultyConfig.LEVELS[level])
                .setMessage("Batas aman " + DifficultyConfig.fmt(p.lo) + ".."
                        + DifficultyConfig.fmt(p.hi) + ". " + p.help)
                .setView(in)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        double x;
                        try {
                            x = Double.parseDouble(in.getText().toString().trim().replace(',', '.'));
                        } catch (Exception e) {
                            Toast.makeText(DifficultyActivity.this,
                                    "Harus angka.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (p.kind == 0 && x != Math.floor(x)) {
                            Toast.makeText(DifficultyActivity.this,
                                    "Harus bilangan bulat.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (p.kind == 1 && Math.abs(x * 10 - Math.round(x * 10)) > 1e-6) {
                            Toast.makeText(DifficultyActivity.this,
                                    "Maksimal 1 angka desimal.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (x < p.lo || x > p.hi) {
                            Toast.makeText(DifficultyActivity.this,
                                    "Di luar batas aman " + DifficultyConfig.fmt(p.lo) + ".."
                                            + DifficultyConfig.fmt(p.hi) + ", tidak diubah.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        cfg.v[level][idx] = x;
                        rebuild();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmPreset(final String name, final DifficultyConfig preset) {
        new AlertDialog.Builder(this)
                .setTitle("Terapkan preset " + name + "?")
                .setMessage("Semua level diisi nilai preset ini, menggantikan editan di layar. "
                        + "Belum tersimpan sampai kamu menekan Save.")
                .setPositiveButton("Terapkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        cfg = preset.copy();
                        rebuild();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmSave() {
        new AlertDialog.Builder(this)
                .setTitle("Simpan difficulty?")
                .setMessage("Pengaturan disimpan di editor dulu. Baru berlaku di game "
                        + "sesudah kamu menekan Terapkan ke game di menu awal editor "
                        + "(mulai misi/load berikutnya).")
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { doSave(); }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private boolean doSave() {
        try {
            cfg.save(pendingFile());
            Session.invalidatePending();   // kartu Terapkan di menu awal menghitung ulang
            saved = cfg.copy();
            rebuild();
            Toast.makeText(this, "Difficulty tersimpan di editor. Tekan Terapkan ke game "
                    + "di menu awal agar berlaku.",
                    Toast.LENGTH_LONG).show();
            return true;
        } catch (Throwable t) {
            Toast.makeText(this, "Gagal menyimpan: " + t.getMessage(), Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void confirmBack() {
        if (cfg.sameAs(saved)) { finish(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Perubahan belum tersimpan")
                .setMessage("Simpan difficulty dulu?")
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { if (doSave()) finish(); }
                })
                .setNeutralButton("Buang", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public void onBackPressed() { confirmBack(); }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_IMPORT) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                byte[] buf = new byte[1 << 20];
                int n = 0, r;
                while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
                in.close();
                final DifficultyConfig imported = DifficultyConfig.fromJson(
                        new String(buf, 0, n, "UTF-8"), cfg);
                new AlertDialog.Builder(this)
                        .setTitle("Import difficulty?")
                        .setMessage("Nilai dari JSON menggantikan editan di layar "
                                + "(yang tidak ditulis di JSON tetap). Belum tersimpan "
                                + "sampai kamu menekan Save.")
                        .setPositiveButton("Import", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                cfg = imported;
                                rebuild();
                            }
                        })
                        .setNegativeButton("Batal", null)
                        .show();
            } catch (Throwable t) {
                Ui.message(this, "Import ditolak",
                        "JSON tidak valid atau di luar batas aman, pengaturan tidak diubah.\n\n"
                                + t.getMessage());
            }
        } else if (req == REQ_EXPORT) {
            try {
                OutputStream out = getContentResolver().openOutputStream(uri);
                out.write(cfg.toJson().getBytes("UTF-8"));
                out.close();
                Toast.makeText(this, "Difficulty diekspor.", Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(this, "Gagal export: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) Ui.immersive(this);
    }
}
