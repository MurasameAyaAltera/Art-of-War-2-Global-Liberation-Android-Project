package com.aowmaps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import com.aowmaps.tool.AowMap;
import com.aowmaps.tool.JarProject;

/**
 * Custom Map: semua map layar awal editor lama dalam satu daftar — K1..K7 kampanye bawaan di depan,
 * lalu semua map maps.idx — ditambah Map baru dan Import. Map otomatis dari game (folder maps/),
 * tiap perubahan tersimpan di area kerja editor, berlaku di game sesudah Terapkan. Ketuk = edit, tahan lama = hapus (hanya id > 15).
 */
public class CustomMapActivity extends Activity {
    private static final int REQ_IMPORT = 3;

    private TextView status;
    private MapAdapter adapter;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);   // tema Classic/Special pilihan tersimpan
        Ui.immersive(this);   // fullscreen seperti game, tanpa strip status bar
        if (Ui.loadingGate(this)) return;   // belum termuat: muat async, activity dibuat ulang

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.PANEL_BG);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.insets(root, dp(8));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Custom Map");
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title);
        status = new TextView(this);
        status.setTextSize(12);
        status.setPadding(dp(12), 0, dp(8), 0);
        head.addView(status, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36)));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        ListView list = new ListView(this);
        Ui.noScrollBars(list);
        adapter = new MapAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) { openEditor(pos); }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) { confirmDelete(pos); return true; }
        });
        body.addView(list, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        // aksi di kolom sisi kanan, lebar dari teksnya (lantai 132, langit-langit 190 dp)
        int sideW = Math.max(dp(132), Math.min(dp(190),
                Ui.colWidth(this, 14, "Map baru", "Import map", "Kembali") + dp(16)));
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(dp(8), 0, 0, 0);
        Button bNew = Ui.button(this, "Map baru", 14, new View.OnClickListener() {
            public void onClick(View v) { newMap(); }
        });
        Button bImp = Ui.button(this, "Import map", 14, new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, REQ_IMPORT);
            }
        });
        TextView hint = new TextView(this);
        hint.setText("Map baru: buat dari awal / salin.\n\nImport: file map, JAR, atau APK.\n\n"
                + "Perubahan tersimpan di editor; tekan Terapkan ke game di menu awal agar berlaku, tanpa instal ulang.");
        hint.setTextSize(11);
        hint.setPadding(0, dp(10), 0, dp(10));
        Button bBack = Ui.button(this, "Kembali", 14, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        side.addView(bNew, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.topMargin = dp(6);
        side.addView(bImp, lp);
        side.addView(hint, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        side.addView(bBack, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        body.addView(side, new LinearLayout.LayoutParams(sideW, LinearLayout.LayoutParams.MATCH_PARENT));
        root.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Session.project != null) refresh();
    }

    private void openEditor(int pos) {
        if (Session.project == null || pos < 0 || pos >= Session.project.maps.size()) return;
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra("idx", pos);
        startActivity(i);
    }

    /**
     * Commit domain map ke game. Ditolak (tidak valid) = pesan jelas, pekerjaan in-memory utuh,
     * lalu {@code after} tetap dijalankan sesudah pesan ditutup supaya alur tidak macet.
     */
    private void saveMaps(final Runnable after) {
        String err = Session.commitMaps();
        refresh();
        if (err == null) { if (after != null) after.run(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Belum tersimpan di editor")
                .setMessage(err + "\n\nPerubahan tetap ada di editor selama aplikasi terbuka; "
                        + "perbaiki lalu simpan lagi. Game tetap memakai map lama.")
                .setPositiveButton("Tutup", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { if (after != null) after.run(); }
                })
                .show();
    }

    private void refresh() {
        if (adapter != null) adapter.notifyDataSetChanged();
        JarProject p = Session.project;
        if (p != null && status != null)
            status.setText(p.maps.size() + " map. Ketuk untuk mengedit, tahan lama untuk menghapus map baru.");
    }

    /** Baris 44 dp: nomor+nama (ellipsize) | ukuran | penanda, bukan simple_list_item_1 raksasa. */
    private final class MapAdapter extends BaseAdapter {
        public int getCount() { return Session.project == null ? 0 : Session.project.maps.size(); }
        public Object getItem(int i) { return Session.project.maps.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, ViewGroup parent) {
            JarProject p = Session.project;
            JarProject.Entry e = p.maps.get(i);
            LinearLayout row = new LinearLayout(CustomMapActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), 0, dp(8), 0);
            row.setMinimumHeight(dp(44));
            TextView name = new TextView(CustomMapActivity.this);
            name.setText((e.campaign >= 0 ? "K" + (e.campaign + 1) : "" + (e.slot + 1)) + ".  " + e.name);
            name.setTextSize(15);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView meta = new TextView(CustomMapActivity.this);
            meta.setText(e.map.width + "x" + e.map.height
                    + (e.campaign >= 0 ? "   [kampanye]" : p.canRemove(e) ? "   [baru]" : ""));
            meta.setTextSize(12);
            meta.setGravity(Gravity.RIGHT);
            row.addView(meta);
            return row;
        }
    }

    private String sanitize(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < 24; i++) {
            char c = s.charAt(i);
            sb.append(c >= 32 && c < 127 ? c : '?');
        }
        String r = sb.toString().trim();
        return r.length() == 0 ? "New Map" : r;
    }

    /** Map baru: choose between a blank map of a chosen size and a copy of an existing map. */
    private void newMap() {
        final JarProject p = Session.project;
        if (p == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Map baru")
                .setItems(new String[]{"Buat dari awal...", "Salin dari map..."}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) askBlank(); else copyFromMap();
                    }
                })
                .show();
    }

    private void copyFromMap() {
        final JarProject p = Session.project;
        if (p == null) return;
        String[] names = new String[p.maps.size()];
        for (int i = 0; i < names.length; i++) {
            JarProject.Entry e = p.maps.get(i);
            names[i] = e.name + " (" + e.map.width + "x" + e.map.height + ")";
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Salin dari map...")
                .setItems(names, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) { askName(which); }
                });
        Ui.big(this, b.create());
    }

    /** Dialog for a new empty map: name, width, height and tileset. Stays open while the input is refused. */
    private void askBlank() {
        final JarProject p = Session.project;
        if (p == null) return;
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(pad, pad / 2, pad, 0);

        final EditText etName = new EditText(this);
        etName.setHint("Nama map");
        etName.setText("New Map");
        form.addView(etName);

        final EditText etW = new EditText(this);
        etW.setHint("Lebar (sel)");
        etW.setText("40");
        etW.setInputType(InputType.TYPE_CLASS_NUMBER);
        form.addView(etW);

        final EditText etH = new EditText(this);
        etH.setHint("Tinggi (sel)");
        etH.setText("40");
        etH.setInputType(InputType.TYPE_CLASS_NUMBER);
        form.addView(etH);

        final Spinner spTs = new Spinner(this);
        spTs.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Tileset 0", "Tileset 1"}));
        form.addView(spTs);

        TextView hint = new TextView(this);
        hint.setText("Ukuran " + AowMap.MIN_NEW_SIDE + "-" + AowMap.MAX_NEW_SIDE + " sel. Semua sel berisi tile 0 dan bisa dilewati. "
                + "Bangunan, unit, zona AI, dan skrip belum ada; tambahkan lewat editor.");
        hint.setPadding(0, pad / 2, 0, 0);
        form.addView(hint);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Buat map dari awal")
                .setView(form)
                .setPositiveButton("Buat", null)
                .setNegativeButton("Batal", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        int w, h;
                        try {
                            w = Integer.parseInt(etW.getText().toString().trim());
                            h = Integer.parseInt(etH.getText().toString().trim());
                        } catch (NumberFormatException ex) {
                            Toast.makeText(CustomMapActivity.this, "Lebar dan tinggi harus angka", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (w < AowMap.MIN_NEW_SIDE || w > AowMap.MAX_NEW_SIDE || h < AowMap.MIN_NEW_SIDE || h > AowMap.MAX_NEW_SIDE) {
                            Toast.makeText(CustomMapActivity.this, "Ukuran harus " + AowMap.MIN_NEW_SIDE + "-" + AowMap.MAX_NEW_SIDE + " sel",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        AowMap template = null;
                        for (JarProject.Entry e : p.maps) {
                            if (e.map.briefing() != null) { template = e.map; break; }
                        }
                        try {
                            AowMap m = AowMap.blank(w, h, spTs.getSelectedItemPosition(), template);
                            final JarProject.Entry e = p.add(sanitize(etName.getText().toString()), m);
                            refresh();
                            dlg.dismiss();
                            saveMaps(new Runnable() { public void run() { openEditor(p.maps.indexOf(e)); } });
                        } catch (Exception ex) {
                            Toast.makeText(CustomMapActivity.this, ex.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
        dlg.show();
    }

    private void askName(final int template) {
        final JarProject p = Session.project;
        final EditText et = new EditText(this);
        et.setText("My Map");
        new AlertDialog.Builder(this)
                .setTitle("Nama map baru")
                .setView(et)
                .setPositiveButton("Buat", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            final JarProject.Entry e = p.add(sanitize(et.getText().toString()), p.maps.get(template).map.copy());
                            refresh();
                            saveMaps(new Runnable() { public void run() { openEditor(p.maps.indexOf(e)); } });
                        } catch (Exception ex) {
                            Toast.makeText(CustomMapActivity.this, ex.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDelete(final int pos) {
        final JarProject p = Session.project;
        if (p == null || pos < 0 || pos >= p.maps.size()) return;
        final JarProject.Entry e = p.maps.get(pos);
        if (!p.canRemove(e)) {
            Toast.makeText(this, "Map bawaan tidak bisa dihapus.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Hapus map?")
                .setMessage((e.slot + 1) + ". " + e.name + "\n\nMap langsung dihapus dari game, termasuk save-nya. "
                        + "Slotnya dipakai lagi oleh map baru berikutnya.")
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            p.remove(e);
                            refresh();
                            saveMaps(null);
                        } catch (Exception ex) {
                            Toast.makeText(CustomMapActivity.this, ex.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private void toast(final String m) {
        runOnUiThread(new Runnable() { public void run() { Toast.makeText(CustomMapActivity.this, m, Toast.LENGTH_LONG).show(); } });
    }

    /** Default map name from a file's name: no folder, no extension, printable ASCII. */
    private String nameFromUri(Uri uri) {
        String n = uri.getLastPathSegment();
        if (n == null) return "Imported Map";
        int s = Math.max(n.lastIndexOf('/'), n.lastIndexOf(':'));
        if (s >= 0) n = n.substring(s + 1);
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        return sanitize(n.replace('_', ' '));
    }

    private void importFile(final Uri uri) {
        status.setText("Membaca file...");
        new Thread(new Runnable() {
            public void run() {
                try {
                    final byte[] bytes = readAll(getContentResolver().openInputStream(uri));
                    if (bytes.length > 4 && bytes[0] == 'P' && bytes[1] == 'K') {
                        final JarProject src = new JarProject(new ByteArrayInputStream(bytes));
                        runOnUiThread(new Runnable() { public void run() { refresh(); pickFromJar(src); } });
                    } else {
                        final AowMap m = JarProject.parseMapFile(bytes);
                        final String name = nameFromUri(uri);
                        runOnUiThread(new Runnable() { public void run() { refresh(); askImportName(name, m); } });
                    }
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() { public void run() { refresh(); } });
                    toast("Gagal impor: " + e.getMessage());
                }
            }
        }).start();
    }

    private void askImportName(String def, final AowMap m) {
        final JarProject p = Session.project;
        if (p == null) return;
        final EditText et = new EditText(this);
        et.setText(def);
        new AlertDialog.Builder(this)
                .setTitle("Impor map (" + m.width + "x" + m.height + ") - nama:")
                .setView(et)
                .setPositiveButton("Impor", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            final JarProject.Entry e = p.add(sanitize(et.getText().toString()), m);
                            refresh();
                            saveMaps(new Runnable() { public void run() {
                                Toast.makeText(CustomMapActivity.this, "Map diimpor ke nomor " + (e.slot + 1) + " dan langsung ada di game.", Toast.LENGTH_LONG).show();
                            } });
                        } catch (Exception ex) {
                            Toast.makeText(CustomMapActivity.this, ex.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** The picked file is another game JAR: let the user choose which of its maps to import. */
    private void pickFromJar(final JarProject src) {
        final JarProject p = Session.project;
        if (p == null) return;
        int n = src.maps.size();
        if (n == 0) { Toast.makeText(this, "Arsip itu tidak berisi map.", Toast.LENGTH_LONG).show(); return; }
        String[] names = new String[n];
        final boolean[] on = new boolean[n];
        for (int i = 0; i < n; i++) {
            JarProject.Entry e = src.maps.get(i);
            names[i] = (e.campaign >= 0 ? "K" + (e.campaign + 1) : "" + (e.slot + 1)) + ". " + e.name
                    + " (" + e.map.width + "x" + e.map.height + ")" + (e.campaign >= 0 ? "  [kampanye]" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("Impor map dari JAR / APK")
                .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int which, boolean checked) { on[which] = checked; }
                })
                .setPositiveButton("Impor", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int added = 0;
                        String err = null;
                        for (int i = 0; i < on.length; i++) {
                            if (!on[i]) continue;
                            try {
                                JarProject.Entry e = src.maps.get(i);
                                p.add(sanitize(e.name), e.map.copy());
                                added++;
                            } catch (Exception ex) { err = ex.getMessage(); break; }
                        }
                        refresh();
                        final int nAdded = added; final String fErr = err;
                        if (added > 0) saveMaps(new Runnable() { public void run() {
                            Toast.makeText(CustomMapActivity.this, nAdded + " map diimpor dan langsung ada di game." + (fErr == null ? "" : " " + fErr), Toast.LENGTH_LONG).show();
                        } });
                        else if (err != null) Toast.makeText(CustomMapActivity.this, err, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ------------------------------------------------------------------ edit map langsung (no JAR)

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == REQ_IMPORT) importFile(data.getData());
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) Ui.immersive(this);   // dialog/papan ketik bisa mengeluarkan dari immersive
    }
}
