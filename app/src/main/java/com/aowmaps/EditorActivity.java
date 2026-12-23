package com.aowmaps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ListView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.text.InputType;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

import com.aowmaps.tool.AowMap;
import com.aowmaps.tool.Briefing;
import com.aowmaps.tool.JarProject;
import com.aowmaps.tool.MapInfo;
import com.aowmaps.tool.MapScript;
import com.aowmaps.tool.Passability;
import com.aowmaps.tool.Power;
import com.aowmaps.tool.RandomGen;

public class EditorActivity extends Activity implements MapView.Listener {

    /** Per sisi (0 pemain, 1 musuh): listrik sedang habis menurut pengecekan terakhir. */
    private final boolean[] listrikHabis = new boolean[2];
    private JarProject.Entry entry;
    private JarProject project;          // map game, atau satu peta misi Custom Campaign
    private boolean direct;              // true = peta misi Custom Campaign (bukan entri daftar map)
    /** >= 0: peta ini adalah misi nomor (ccIdx+1) Custom Campaign; Simpan menulis byte peta kembali ke misi itu. */
    private int ccIdx = -1;
    private Button btnName;
    private byte[] savedSnapshot;        // map bytes at open / last save (direct mode: detects unsaved edits)
    private MapView view;
    private TextView info, title, titleWarn;
    private LinearLayout paletteStrip;
    private int cellH;
    private LinearLayout palette;
    private static final int REQ_EXPORT = 11;
    private static final int REQ_PNG = 12;
    private static final int[] PATH_COLORS = {0xFFE53935, 0xFF8E24AA, 0xFFFB8C00};
    private final Button[] modeBtns = new Button[MapView.MODE_COUNT];
    private final Button[] pathBtns = new Button[3];
    private static final int[] ROUTE_COLORS = {0xFFE53935, 0xFFEC407A, 0xFF42A5F5};
    private final Button[] routeBtns = new Button[3];
    private Button btnRouteSel;
    private Button btnScriptList;
    private Button btnZoneList;
    private int roundTrip = 2;
    /** Script Map list: first visible row and its offset, kept so the list reopens where the user left it. */
    private int scriptListPos = 0, scriptListTop = 0;
    /** Event dialog hidden while the person taps a map cell for its X / Y (null = not picking). */
    private AlertDialog pickDialog;
    private EditText pickX, pickY;
    private Button btnUnits, btnIds;
    private Button btnCamMove;               // Move kamera (panel kanan, terkunci di atas Save)
    private boolean camMove = false;
    private PaletteScroll paletteScroll;     // sentuhannya ditutup selama Move kamera aktif
    private String infoBeforeCamMove;        // baris info alat sebelumnya, dipulihkan saat Move mati
    private int mode = MapView.PAN;
    private int tile = 0, objType = 0, bldKind = 0;
    private int[] tileIds, objIds;            // ids used by maps of this tileset
    private int[] allTileIds, allObjIds;      // every id the tileset defines (needs the game art)
    private boolean showAll = false;
    private Button btnPalette;
    private ArtCache art;
    private int tileset;
    /** Last used random-generator settings (kept while the app runs). */
    private static RandomGen.Options genLast;
    private static boolean genVisibleOnly = false;
    private static boolean genSwitch = true;      // Desert: move the map to tileset 1 (remembered between dialogs)

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);   // tema Classic/Special pilihan tersimpan
        if (Ui.loadingGate(this)) return;   // proses mati: muat async dari editor-maps/
        Ui.immersive(this);
        direct = getIntent().getBooleanExtra("direct", false);
        ccIdx = getIntent().getIntExtra("cc", -1);
        if (ccIdx >= 0) {
            direct = true;
            if (Session.direct == null) {
                // proses mati saat canvas misi di depan: bangun lagi dari misi yang tersimpan di maps/
                Session.select(getIntent().getIntExtra("camp", Session.campaignIdx));
                if (Session.campaign == null || ccIdx >= Session.campaign.size()
                        || !Session.campaign.missions.get(ccIdx).hasMap()) { finish(); return; }
                try {
                    Session.direct = JarProject.single("Misi " + (ccIdx + 1), "cc/m" + (ccIdx + 1),
                            Session.campaign.missions.get(ccIdx).parseMap());
                } catch (IOException ex) { finish(); return; }
            }
            if (Session.campaign == null || ccIdx >= Session.campaign.size()) { finish(); return; }
        }
        JarProject p = direct ? Session.direct : Session.project;
        project = p;
        int idx = getIntent().getIntExtra("idx", -1);
        if (p == null || idx < 0 || idx >= p.maps.size()) { finish(); return; }
        entry = p.maps.get(idx);
        AowMap m = entry.map;
        if (direct) savedSnapshot = m.toBytes();
        if (Session.snapEntry != entry) {
            // first time this map is opened in the editor: remember how it was, for "Buang"
            Session.snapEntry = entry;
            Session.snapMap = m.deepCopy();
            Session.snapName = entry.name;
        }

        roundTrip = m.roundTrip();
        art = Session.art(gameSource());
        loadTilesetPalette();

        // LANDSCAPE: alat di panel kiri, peta maksimal di tengah, aksi di panel kanan.
        // Lebar kolom diukur dari label terpanjang yang mungkin muncul; kiri 2 kolom, atau
        // 1 kolom menggulir bila layar sempit / font besar (panel > 42% lebar).
        cellH = Ui.cellH(this);
        final String[] toolLabels = {"Inspect", "ID", "Terrain", "Bucket", "Pipette", "Remove",
                "Object+", "Object-", "Build+", "Build-", "Edit", "Drag", "Unit", "R-Point",
                "Route", "Script", "Zone", "Text", "Info", "PNG"};
        int leftCol = Ui.colWidth(this, Ui.TEXT_SP, toolLabels);
        int rightCol = Ui.colWidth(this, Ui.TEXT_SP, "Undo", "Redo", "Normal",
                "Name", "All", "Applied", "Random", "Export", "Move", "Save", "Back");
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int toolCols = (2 * leftCol + rightCol > screenW * 0.42f) ? 1 : 2;

        // Fullscreen mengikuti game: root FrameLayout selebar window nyata. Panel kiri/kanan
        // overlay di tepi (latar panel sampai tepi layar, tombol digeser safe-inset notch),
        // kolom tengah margin selebar panel saja — peta memakai seluruh sisa lebar window
        // (Show 1600: tidak ada strip sisa; Hide ~1486: menyusut utuh, panel tidak kepotong).
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.PANEL_BG);

        btnUnits = Ui.button(this, "Unit", new View.OnClickListener() {
            public void onClick(View v) { toggleUnits(); }
        });
        btnIds = Ui.button(this, "ID", new View.OnClickListener() {
            public void onClick(View v) { toggleIds(); }
        });
        // urutan lama dilipat berpasangan: yang sering dipakai bergantian berdampingan
        List<Button> tools = new ArrayList<Button>();
        tools.add(modeButton("Inspect", MapView.PAN));   tools.add(btnIds);
        tools.add(modeButton("Terrain", MapView.PAINT)); tools.add(modeButton("Bucket", MapView.FILL));
        tools.add(modeButton("Pipette", MapView.PICK));  tools.add(modeButton("Remove", MapView.ERASE));
        tools.add(modeButton("Object+", MapView.OBJ_ADD)); tools.add(modeButton("Object-", MapView.OBJ_DEL));
        tools.add(modeButton("Build+", MapView.BLD_ADD));  tools.add(modeButton("Build-", MapView.BLD_DEL));
        tools.add(modeButton("Edit", MapView.BLD_EDIT));   tools.add(modeButton("Drag", MapView.BLD_MOVE));
        tools.add(btnUnits);                               tools.add(modeButton("R-Point", MapView.PATH));
        tools.add(modeButton("Route", MapView.ROUTE));     tools.add(modeButton("Script", MapView.SCRIPT));
        tools.add(modeButton("Zone", MapView.ZONE));
        tools.add(Ui.button(this, "Text", new View.OnClickListener() {
            public void onClick(View v) { setCamMove(false); textDialog(); }
        }));
        tools.add(Ui.button(this, "Info", new View.OnClickListener() {
            public void onClick(View v) { infoDialog(); }
        }));
        tools.add(Ui.button(this, "PNG", new View.OnClickListener() {
            public void onClick(View v) { exportPng(); }
        }));
        // Inspect + ID terkunci di atas (selalu terlihat, seperti Move/Save/Back di kanan);
        // sisa alat menggulir di bawahnya.
        LinearLayout leftColLayout = new LinearLayout(this);
        leftColLayout.setOrientation(LinearLayout.VERTICAL);
        leftColLayout.setBackgroundColor(Ui.PANEL_BG);
        LinearLayout pinnedTools = new LinearLayout(this);
        pinnedTools.setOrientation(LinearLayout.VERTICAL);
        addToolRows(pinnedTools, tools.subList(0, 2), toolCols, leftCol);
        leftColLayout.addView(pinnedTools);
        LinearLayout left = new LinearLayout(this);
        addToolRows(left, tools.subList(2, tools.size()), toolCols, leftCol);
        leftColLayout.addView(Ui.panel(this, left), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        final int leftW = toolCols * leftCol;
        // Margin kiri/kanan 12dp, sama seperti margin menu utama editor
        // (permintaan user): tool kiri digeser ke kiri dari posisi inset notch
        // lama, tool kanan diberi margin kanan yang sama.
        final int margin = dp(12);
        FrameLayout.LayoutParams leftLp = new FrameLayout.LayoutParams(
                leftW, FrameLayout.LayoutParams.MATCH_PARENT);
        leftLp.gravity = Gravity.LEFT;
        leftLp.leftMargin = margin;
        root.addView(leftColLayout, leftLp);

        // tengah: peta naik sampai atas (tidak ada baris judul kosong) | palette | info.
        // Nama/ukuran map + peringatan listrik jadi overlay tipis di pojok atas peta,
        // tidak memakan baris sendiri; ketuk overlay untuk dialog Info.
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        // Latar kolom tengah (luar peta, belakang palette/info): ungu yang sama
        // dengan latar tombol tool (permintaan user), bukan abu gelap.
        center.setBackgroundColor(Ui.BTN);
        FrameLayout mapFrame = new FrameLayout(this);
        view = new MapView(this);
        view.setListener(this);
        view.setMap(m);
        view.setArt(art);
        mapFrame.addView(view, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout titleOverlay = new LinearLayout(this);
        titleOverlay.setOrientation(LinearLayout.VERTICAL);
        titleOverlay.setBackgroundColor(Ui.OVERLAY_BG);      // ungu gelap tembus pandang seperti HUD game
        titleOverlay.setPadding(dp(6), dp(1), dp(6), dp(1));
        title = new TextView(this);
        title.setTextSize(12);
        title.setTextColor(Ui.TEXT);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleOverlay.addView(title);
        titleWarn = new TextView(this);          // peringatan listrik tidak boleh ikut terpotong
        titleWarn.setTextSize(12);
        titleWarn.setTextColor(Ui.ERR_TEXT);
        titleWarn.setSingleLine(true);
        titleWarn.setVisibility(View.GONE);
        titleOverlay.addView(titleWarn);
        titleOverlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { infoDialog(); }
        });
        FrameLayout.LayoutParams overlayLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        overlayLp.gravity = Gravity.TOP | Gravity.LEFT;
        mapFrame.addView(titleOverlay, overlayLp);
        cekListrik();                       // a map that opens already short of power is announced too
        center.addView(mapFrame, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        paletteStrip = new LinearLayout(this);
        paletteStrip.setOrientation(LinearLayout.VERTICAL);
        paletteStrip.setBackgroundColor(Ui.BTN);
        PaletteScroll hs = new PaletteScroll(this);
        paletteScroll = hs;
        hs.setHorizontalScrollBarEnabled(false);          // the system scroll bar drew on top of the buttons
        hs.setVerticalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(false);
        hs.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        palette = new LinearLayout(this);
        palette.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(palette);
        paletteStrip.addView(hs);
        ScrollIndicator scrollInd = new ScrollIndicator(this);
        hs.ind = scrollInd;
        paletteStrip.addView(scrollInd, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6)));
        // Palette langsung anak center, TANPA FrameLayout + view penutup MATCH_PARENT:
        // FrameLayout mengukur anak MATCH_PARENT setinggi spec yang tersedia (seluruh center),
        // jadi begitu penutup dibuat VISIBLE (Move aktif) paletteFrame membengkak setinggi
        // layar, peta (weight) terdesak jadi 0 dan info terdorong keluar — palette naik ke
        // atas, peta "hilang" (bug screenshot HP 2026-12-22). Sentuhan palette selama Move
        // ditutup di PaletteScroll.blockTouch, yang tidak menyentuh layout sama sekali.
        center.addView(paletteStrip);

        info = new TextView(this);
        info.setBackgroundColor(Ui.BTN);
        info.setPadding(dp(8), dp(2), dp(8), dp(2));
        info.setTextSize(12);
        info.setTextColor(Ui.MUTED);
        info.setMaxLines(2);
        info.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.setOnClickListener(new View.OnClickListener() {   // petunjuk Route/Zona yang panjang
            public void onClick(View v) { Ui.message(EditorActivity.this, "Petunjuk", info.getText().toString()); }
        });
        center.addView(info, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36)));
        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        centerLp.leftMargin = margin + leftW;
        centerLp.rightMargin = margin + rightCol;
        root.addView(center, centerLp);

        // kanan: aksi menggulir; Move kamera + Save + Back terkunci di bawah.
        // Zoom +/- tidak ada lagi (cubit untuk zoom, Normal untuk reset).
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackgroundColor(Ui.PANEL_BG);
        LinearLayout actions = new LinearLayout(this);
        List<Button> acts = new ArrayList<Button>();
        acts.add(Ui.button(this, "Undo", new View.OnClickListener() { public void onClick(View v) { if (camBlocked()) return; view.undo(); syncTileset(); updateTitle(); refreshToolLabels(); cekListrik(); } }));
        acts.add(Ui.button(this, "Redo", new View.OnClickListener() { public void onClick(View v) { if (camBlocked()) return; view.redo(); syncTileset(); updateTitle(); refreshToolLabels(); cekListrik(); } }));
        acts.add(Ui.button(this, "Normal", new View.OnClickListener() { public void onClick(View v) { view.fit(); } }));
        btnName = Ui.button(this, "Name", new View.OnClickListener() { public void onClick(View v) { if (camBlocked()) return; rename(); } });
        // judul misi diubah di layar Custom Campaign; nama K1..K7 tidak disimpan game
        if (ccIdx >= 0 || entry.campaign >= 0) btnName.setEnabled(false);
        acts.add(btnName);
        btnPalette = Ui.button(this, "All", new View.OnClickListener() {
            public void onClick(View v) {
                showAll = !showAll;
                btnPalette.setText(showAll ? "Applied" : "All");
                buildPalette();
            }
        });
        btnPalette.setEnabled(art != null);
        acts.add(btnPalette);
        acts.add(Ui.button(this, "Random", new View.OnClickListener() { public void onClick(View v) { if (camBlocked()) return; randomDialog(); } }));
        acts.add(Ui.button(this, "Export", new View.OnClickListener() { public void onClick(View v) { exportMap(); } }));
        for (Button ab : acts) actions.addView(ab, Ui.cell(rightCol, cellH, this));
        right.addView(Ui.panel(this, actions), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        btnCamMove = Ui.button(this, "Move", new View.OnClickListener() {
            public void onClick(View v) { setCamMove(!camMove); }
        });
        right.addView(btnCamMove, Ui.cell(rightCol, cellH, this));
        Button btnSave = Ui.button(this, "Save", new View.OnClickListener() {
            public void onClick(View v) { confirmSave(); }
        });
        btnSave.setBackground(Ui.btnDrawable(this, Ui.BTN_ON));
        btnSave.setTextColor(Color.WHITE);
        right.addView(btnSave, Ui.cell(rightCol, cellH, this));
        Button btnBack = Ui.button(this, "Back", new View.OnClickListener() {
            public void onClick(View v) { done(); }
        });
        btnBack.setTypeface(Typeface.DEFAULT_BOLD);
        right.addView(btnBack, Ui.cell(rightCol, cellH, this));
        FrameLayout.LayoutParams rightLp = new FrameLayout.LayoutParams(
                rightCol, FrameLayout.LayoutParams.MATCH_PARENT);
        rightLp.gravity = Gravity.RIGHT;
        rightLp.rightMargin = margin;
        root.addView(right, rightLp);
        // Pembagian tegas dengan margin 12dp kedua sisi (sama seperti menu utama):
        // margin + panel kiri dua kolom utuh + tengah + panel kanan + margin =
        // lebar window, tidak ada tumpang tindih di Show maupun Hide, kedua arah
        // notch. Panel tidak lagi dilebarkan sebesar safe-inset notch (itu yang
        // membuat tool kiri jauh dari tepi di screenshot user); label tool di
        // tengah tombol selebar kolom tetap terbaca, kamera hanya menyentuh tepi
        // tombol terluar di baris tengah. Palette/info anak center, jadi hanya
        // selebar tengah dan tidak menimpa panel.
        setContentView(root);
        updateTitle();
        setMode(MapView.PAN);
        warmArt();
    }

    /** Reads the palette ids and the tileset of the map being edited (also again after a generated Desert map moved it to tileset 1, or after Undo / Redo moved it back). */
    private void loadTilesetPalette() {
        // id palette dari semua map game (misi CC juga, bukan hanya petanya sendiri) + peta ini
        JarProject p = Session.project != null ? Session.project : project;
        AowMap m = entry.map;
        TreeSet<Integer> tiles = new TreeSet<Integer>(), objs = new TreeSet<Integer>();
        List<JarProject.Entry> src = new ArrayList<JarProject.Entry>(p.maps);
        if (!src.contains(entry)) src.add(entry);
        for (JarProject.Entry e : src) {
            if (e.map.tileset != m.tileset) continue;
            for (int t : e.map.tiles) tiles.add(t);
            for (int[] o : e.map.objects) objs.add(o[0]);
        }
        tileset = m.tileset;
        tileIds = toArray(canonTiles(tiles));
        objIds = toArray(objs);
        allTileIds = tileIds;
        allObjIds = objIds;
        if (art != null && art.tileCount(tileset) > 0) {
            TreeSet<Integer> at = new TreeSet<Integer>(), ao = new TreeSet<Integer>();
            for (int i = 0; i < art.tileCount(tileset); i++) at.add(i);
            allTileIds = toArray(canonTiles(at));
            for (int i = 0; i < art.objectCount(tileset); i++) ao.add(i);
            allObjIds = toArray(ao);
        }
        tile = tileIds.length > 0 ? tileIds[0] : 0;
        objType = objIds.length > 0 ? objIds[0] : 0;
    }

    /** Palette, art and tool selection follow the map's tileset when generate / Undo / Redo changed it. */
    private void syncTileset() {
        if (entry.map.tileset == tileset) return;
        loadTilesetPalette();
        buildPalette();
        warmArt();
        view.invalidate();
    }

    /** Decodes the game's images for this tileset off the UI thread, then refreshes palette + map. */
    private void warmArt() {
        if (art == null || art.isReady(tileset)) return;
        final ArtCache a = art;
        final int ts = tileset;
        new Thread(new Runnable() {
            public void run() {
                try { a.warm(ts); } catch (Throwable t) { /* stay on flat colours */ }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        buildPalette();
                        view.invalidate();
                        String ti = a.teamInfo();
                        if (!"-".equals(ti)) toast("Sheet warna tim musuh dibaca: " + ti);
                    }
                });
            }
        }).start();
    }

    /** The game re-rolls ids inside its "random variant" groups at load time, so show one entry per group. */
    private TreeSet<Integer> canonTiles(TreeSet<Integer> in) {
        if (art == null) return in;
        int[] g = art.randomGroupStarts(tileset);
        TreeSet<Integer> out = new TreeSet<Integer>();
        for (int id : in) {
            int c = id;
            for (int i = 0; i < 5; i++) if (id >= g[i] && id < g[i + 1]) { c = g[i]; break; }
            out.add(c);
        }
        return out;
    }

    private static int[] toArray(TreeSet<Integer> s) {
        int[] a = new int[s.size()];
        int i = 0;
        for (int v : s) a[i++] = v;
        return a;
    }

    private Button modeButton(String label, final int modeId) {
        Button bt = Ui.button(this, label, new View.OnClickListener() {
            public void onClick(View v) { setCamMove(false); setMode(modeId); }
        });
        modeBtns[modeId] = bt;
        return bt;
    }

    /** Baris-baris tombol alat selebar kolom panel kiri (2 kolom, atau 1 di layar sempit). */
    private void addToolRows(LinearLayout into, List<Button> btns, int cols, int colW) {
        for (int n = 0; n < btns.size(); n += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols && n + c < btns.size(); c++)
                row.addView(btns.get(n + c), Ui.cell(colW, cellH, this));
            into.addView(row);
        }
    }

    /**
     * Move kamera: seret hanya menggeser kamera (cubit tetap zoom), map tidak bisa diubah
     * sama sekali. Alat dan palette yang sedang terbuka tetap ada — palette hanya ditutup
     * sentuhannya dan diredupkan — dan mematikan Move kembali ke alat itu persis semula.
     * Memilih alat lain di panel kiri juga mematikan Move.
     */
    private void setCamMove(boolean on) {
        if (camMove == on) return;
        camMove = on;
        if (view != null) view.setCamLock(on);
        if (btnCamMove != null) {
            Ui.setBtnState(btnCamMove, on);
        }
        if (paletteScroll != null) paletteScroll.blockTouch = on;   // layout tidak berubah sama sekali
        if (paletteStrip != null) paletteStrip.setAlpha(on ? 0.55f : 1f);
        if (info != null) {
            if (on) {
                infoBeforeCamMove = info.getText().toString();
                info.setText("Move kamera aktif: seret untuk menggeser kamera, cubit untuk zoom. "
                        + "Map tidak bisa diubah; alat yang terbuka tetap ada. Ketuk Move lagi untuk kembali.");
            } else if (infoBeforeCamMove != null) {
                info.setText(infoBeforeCamMove);
                infoBeforeCamMove = null;
            }
        }
    }

    /** Aksi yang mengubah map (Undo/Redo/Name/Random) ditolak selama Move kamera aktif. */
    private boolean camBlocked() {
        if (!camMove) return false;
        if (info != null) info.setText("Move kamera aktif: map tidak bisa diubah. Ketuk Move lagi untuk kembali ke alat.");
        return true;
    }

    /** Save: konfirmasi dulu. Batal = tidak ada yang ditulis; Simpan = saveNow() seperti sebelumnya. */
    private void confirmSave() {
        String what = ccIdx >= 0
                ? "Simpan Misi " + (ccIdx + 1) + " di editor? Baru berlaku di game sesudah Terapkan ke game "
                        + "di menu awal; saat itu save yang map-nya berubah dihapus."
                : "Simpan map \"" + entry.name + "\" di editor? Baru berlaku di game sesudah Terapkan ke game "
                        + "di menu awal; saat itu save yang map-nya berubah dihapus.";
        new AlertDialog.Builder(this).setTitle("Simpan map?")
                .setMessage(what)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String err = saveNow();
                        if (err != null) notSaved(err, null);
                        else toast(ccIdx >= 0 ? "Misi " + (ccIdx + 1) + " tersimpan di editor. Terapkan ke game agar berlaku."
                                : "Tersimpan di editor. Terapkan ke game agar berlaku.");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) Ui.immersive(this);       // dialog/papan ketik bisa mengeluarkan dari immersive
    }

    private void toggleUnits() {
        boolean on = !view.isShowUnits();
        view.setShowUnits(on);
        Ui.setBtnState(btnUnits, on);
        info.setText(on
                ? view.spawnCount() + " titik spawn unit dari Script Map (ungu = pemain, hijau = musuh). Ketuk sel untuk detail. Hanya dibaca, tidak bisa diedit."
                : "Penanda unit disembunyikan.");
    }

    private void toggleIds() {
        boolean on = !view.isShowIds();
        view.setShowIds(on);
        Ui.setBtnState(btnIds, on);
        info.setText(on
                ? "ID tampil: bangunan (angka tipe, P = tipe merah milik pemain; ungu = pemain, hijau = musuh), objek (kotak abu-abu, mulai zoom sedang), tile medan (zoom dekat). Ketuk ID lagi untuk menyembunyikan."
                : "ID disembunyikan.");
    }

    /** Editor for the briefing strings of the map (Windows-1251, ";&" = line break). */
    private void textDialog() {
        final AowMap m = entry.map;
        final List<String> old = m.briefing();
        if (old == null) { toast("Teks briefing peta ini tidak dikenali"); return; }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(8));
        TextView hint = new TextView(this);
        hint.setText("Teks briefing: " + old.size() + " string, encoding Windows-1251 (Latin dan Rusia). "
                + "Karakter lain disimpan sebagai ?. ;& = baris baru (Enter otomatis diubah jadi ;&). "
                + "Karakter | tidak boleh dipakai.");
        hint.setTextSize(12);
        form.addView(hint);
        final List<EditText> fields = new ArrayList<EditText>();
        for (int i = 0; i < old.size(); i++) {
            TextView label = new TextView(this);
            label.setText("String " + i);
            label.setPadding(0, dp(10), 0, 0);
            form.addView(label);
            EditText et = new EditText(this);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            et.setTextSize(14);
            et.setText(old.get(i));
            form.addView(et);
            fields.add(et);
        }
        ScrollView sv = new ScrollView(this);
        Ui.noScrollBars(sv);
        sv.addView(form);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Text briefing")
                .setView(sv)
                .setPositiveButton("Terapkan", null)      // real handler below: the form stays open when refused
                .setNegativeButton("Batal", null)
                .setNeutralButton("Pesan & pembicara", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        MessageDialog.show(EditorActivity.this, m, view, info);
                    }
                })
                .create();
        dlg.setCanceledOnTouchOutside(false);             // a stray tap must not throw away typed text
        Ui.big(this, dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View btn) {
                List<String> now = new ArrayList<String>();
                int changed = 0, lost = 0;
                for (int i = 0; i < fields.size(); i++) {
                    String s = fields.get(i).getText().toString();
                    now.add(s);
                    if (!s.equals(old.get(i))) { changed++; lost += Briefing.unsupported(Briefing.normalize(s)); }
                }
                if (changed == 0) { dlg.dismiss(); return; }
                view.checkpoint();
                String err = m.setBriefing(now);
                if (err != null) { view.discardCheckpoint(); toast(err); return; }
                info.setText(changed + " string teks diubah. Tekan Undo untuk membatalkan."
                        + (lost > 0 ? " " + lost + " karakter di luar Windows-1251 disimpan sebagai ?." : ""));
                dlg.dismiss();
            }
        });
    }

    /** Map summary and loader validation (read only), computed from the current state of the map. */
    private void infoDialog() {
        MapInfo mi = MapInfo.of(entry.file, entry.map);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(8));
        for (String[] r : mi.rows) {
            LinearLayout line = new LinearLayout(this);
            line.setPadding(0, dp(4), 0, dp(4));
            TextView label = new TextView(this);
            label.setText(r[0]);
            label.setTextSize(13);
            line.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));
            TextView value = new TextView(this);
            value.setText(r[1]);
            value.setTextSize(13);
            value.setTypeface(Typeface.MONOSPACE);
            value.setGravity(Gravity.RIGHT);
            line.addView(value, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3f));
            form.addView(line);
            View sep = new View(this);
            sep.setBackgroundColor((Ui.STROKE & 0xFFFFFF) | 0x33000000);
            form.addView(sep, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
        }
        TextView head = new TextView(this);
        head.setText("Validasi loader: " + mi.count(MapInfo.ERROR) + " error, " + mi.count(MapInfo.WARN) + " peringatan");
        head.setTextSize(15);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setPadding(0, dp(14), 0, dp(2));
        form.addView(head);
        // errors first, then warnings, then the passed checks
        for (int level = MapInfo.ERROR; level >= MapInfo.OK; level--) {
            for (MapInfo.Item item : mi.items) {
                if (item.level != level) continue;
                int fg = level == MapInfo.ERROR ? Ui.ERR_TEXT : level == MapInfo.WARN ? Ui.CHECK_WARN_FG : Ui.BTN_ON;
                int bg = level == MapInfo.ERROR ? Ui.CHECK_ERR_BG : level == MapInfo.WARN ? Ui.CHECK_WARN_BG : Ui.CHECK_OK_BG;
                TextView tv = new TextView(this);
                tv.setText((level == MapInfo.ERROR ? "ERROR: " : level == MapInfo.WARN ? "Peringatan: " : "OK: ") + item.text);
                tv.setTextSize(13);
                tv.setTextColor(fg);
                tv.setPadding(dp(10), dp(7), dp(10), dp(7));
                GradientDrawable box = new GradientDrawable();
                box.setColor(bg);
                box.setStroke(dp(1), fg);
                box.setCornerRadius(dp(6));
                tv.setBackground(box);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(6);
                form.addView(tv, lp);
            }
        }
        ScrollView sv = new ScrollView(this);
        Ui.noScrollBars(sv);
        sv.addView(form);
        Ui.big(this, new AlertDialog.Builder(this)
                .setTitle("Info map: " + entry.name)
                .setView(sv)
                .setPositiveButton("Tutup", null)
                .show());
    }

    private void updateTitle() {
        // pendek: kata "round-trip byte-identik" ada di dialog Info; tandanya tetap di sini
        title.setText((entry.campaign >= 0 ? "K" + (entry.campaign + 1) + ". " : "") + entry.name
                + "  " + entry.map.width + "x" + entry.map.height
                + "  ts" + entry.map.tileset + "  obj " + entry.map.objects.size()
                + "  bld " + entry.map.buildings.size()
                + (roundTrip == 2 ? "  ⚠ round-trip" : "  ✓"));
        if (titleWarn != null) {
            String warn = listrikTitle().trim();
            titleWarn.setText(warn);
            titleWarn.setVisibility(warn.length() == 0 ? View.GONE : View.VISIBLE);
        }
    }

    /** Peringatan listrik yang tampil di judul selama sebuah sisi masih kekurangan listrik. */
    private String listrikTitle() {
        if (view == null || view.getMap() == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int side = 0; side <= 1; side++) {
            int[] pw = Power.balance(view.getMap(), side);
            if (pw[0] < pw[1])
                sb.append("  \u26a0 Listrik ").append(side == 0 ? "Pemain" : "Musuh")
                  .append(" habis (kurang ").append(pw[1] - pw[0]).append(")");
        }
        return sb.toString();
    }

    private void setMode(int m) {
        mode = m;
        view.setMode(m);
        for (int i = 0; i < modeBtns.length; i++) {
            if (modeBtns[i] == null) continue;
            Ui.setBtnState(modeBtns[i], i == m);
        }
        buildPalette();
        String t;
        switch (m) {
            case MapView.PAN: t = "Geser dengan satu jari, cubit untuk zoom. Ketuk sel untuk info."; break;
            case MapView.PAINT: t = "Pilih tile di bawah, lalu sentuh/seret di peta."; break;
            case MapView.OBJ_ADD: t = "Pilih tipe objek, lalu ketuk sel untuk menaruh."; break;
            case MapView.OBJ_DEL: t = "Ketuk sel untuk menghapus objek di sana."; break;
            case MapView.BLD_ADD: t = "Pilih bangunan di bawah, lalu ketuk peta untuk menaruhnya. Ungu = pemain, hijau = musuh."; break;
            case MapView.BLD_DEL: t = "Ketuk bangunan untuk menghapusnya. Ketuk sel tembok oranye untuk menghapus tembok per sel."; break;
            case MapView.BLD_MOVE: t = "Sentuh bangunan lalu seret untuk memindahkan (hanya ke posisi yang muat)."; break;
            case MapView.BLD_EDIT: t = "Ketuk bangunan untuk mengubah tipe, posisi, atau grup AI."; break;
            case MapView.FILL: t = "Isi semua sel Terrain: pilih tile di bawah, lalu ketuk sel. Semua sel terrain yang menyambung dengan jenis sama ikut terisi."; break;
            case MapView.ERASE: t = "Hapus: ketuk sel untuk menghapus bangunan di sana, atau objek bila tidak ada bangunan."; break;
            case MapView.PATH: t = "Rally Point (titik kumpul unit baru dari Barracks/Factory musuh): pilih grup AI, lalu ketuk sel untuk menambah titik (maks " + AowMap.MAX_PATH_POINTS + " per grup). Ketuk titik yang ada untuk menghapusnya."; break;
            case MapView.ROUTE: t = "Route (jalur serang AI): pilih grup dan route, lalu ketuk sel untuk menambah titik. Titik terakhir = target dekat base pemain. Ketuk titik di route terpilih untuk menghapusnya, ketuk titik route lain untuk memilihnya. Maks " + AowMap.MAX_ROUTES + " route dan " + (AowMap.MAX_ROUTE_BYTES / 2) + " titik per grup."; break;
            case MapView.SCRIPT: t = "Script: ketuk sel kosong untuk menambah event di sana, ketuk penanda untuk mengubahnya. Script jalan berurutan."; break;
            case MapView.ZONE: t = "Zona AI = area tempat AI menaruh dan membangun ulang bangunannya. Ketuk sel kosong untuk zona baru, ketuk zona untuk mengubah atau menghapus. Garis penuh = set 0, putus-putus = set 1; merah/kuning/biru = grup 0/1/2. Maks " + AowMap.MAX_ZONES_PER_LIST + " zona per set dan grup."; break;
            default: t = "Ketuk sel untuk mengambil tile-nya."; break;
        }
        info.setText(t);
    }

    /** Palette cell: game art (or flat colour as fallback) with the id in the corner. */
    /** Palette / group row: reports its scroll position to a {@link ScrollIndicator} placed under it. */
    private static class PaletteScroll extends HorizontalScrollView {
        ScrollIndicator ind;
        boolean blockTouch;   // Move kamera aktif: palette terlihat (redup) tapi tidak bisa disentuh/digeser
        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            return blockTouch || super.onInterceptTouchEvent(e);
        }
        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            return blockTouch || super.onTouchEvent(e);
        }
        PaletteScroll(android.content.Context c) { super(c); }
        private void report() {
            if (ind == null) return;
            View k = getChildAt(0);
            ind.set(k == null ? 0 : k.getWidth(), getScrollX(), getWidth());
        }
        @Override
        protected void onScrollChanged(int l, int t, int ol, int ot) {
            super.onScrollChanged(l, t, ol, ot);
            report();
        }
        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            report();                                   // content width changes when the menu is rebuilt
        }
    }

    /** Thin track + thumb showing which part of the palette row is visible; draws nothing when everything fits. */
    private static class ScrollIndicator extends View {
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private int range, offset, extent;
        ScrollIndicator(android.content.Context c) { super(c); }
        void set(int content, int scroll, int visible) {
            if (content == range && scroll == offset && visible == extent) return;
            range = content; offset = scroll; extent = visible;
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || extent <= 0 || range <= extent) return;
            float rad = h / 2f;
            pt.setColor(Ui.ROW_BG);
            rf.set(0, 0, w, h);
            c.drawRoundRect(rf, rad, rad, pt);
            float tw = Math.max(h * 3f, w * (extent / (float) range));
            float max = range - extent;
            float tx = (w - tw) * Math.min(1f, Math.max(0f, offset / max));
            pt.setColor(Ui.GOLD);
            rf.set(tx, 0, tx + tw, h);
            c.drawRoundRect(rf, rad, rad, pt);
        }
    }

    private class Thumb extends View {
        private final ArtCache.Spr spr;
        private final int color, id;
        private final boolean selected, isObj, isBld;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect r = new Rect();

        Thumb(int id, boolean isObj, boolean isBld, boolean selected) {
            super(EditorActivity.this);
            this.id = id; this.isObj = isObj; this.isBld = isBld; this.selected = selected;
            ArtCache.Spr sp = null;
            if (art != null && art.isReady(tileset)) {
                sp = isBld ? art.building(id) : isObj ? art.obj(tileset, id) : art.tile(tileset, id);
            }
            spr = sp;
            color = isBld ? (AowMap.owner(id) == 0 ? 0xFF6A1B9A : Ui.BTN_ON) : Palette.color(isObj ? id + 90 : id);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawColor(isBld ? (AowMap.owner(id) == 0 ? 0xFF3F2A5C : 0xFF2A5A33) : isObj ? 0xFF4A5A40 : Ui.BTN);
            int ah = isBld ? h - dp(14) : h;       // buildings keep the bottom strip for the name only
            if (spr != null) {
                float sc = Math.min((w - dp(6)) / (float) spr.w, (ah - dp(6)) / (float) spr.h);
                if (isObj || isBld) sc = Math.min(sc, 2f);
                if (isBld) sc *= 0.85f;            // ikon bangunan agak dikecilkan (permintaan user)
                int dw = Math.max(1, Math.round(spr.w * sc)), dh = Math.max(1, Math.round(spr.h * sc));
                r.set((w - dw) / 2, (ah - dh) / 2, (w - dw) / 2 + dw, (ah - dh) / 2 + dh);
                p.setFilterBitmap(true);
                c.drawBitmap(spr.bmp, null, r, p);
            } else {
                c.drawColor(color);
            }
            p.setTextSize(dp(10));
            p.setStyle(Paint.Style.FILL);
            p.setShadowLayer(dp(2), 0, 0, Color.BLACK);
            p.setColor(Color.WHITE);
            c.drawText(isBld && AowMap.isVirtual(id) ? AowMap.realKind(id) + (AowMap.owner(id) == 0 ? " (P)" : " (M)") : String.valueOf(id), dp(3), dp(11), p);
            if (isBld) {
                p.setTextSize(dp(9));
                c.drawText(AowMap.buildingName(id), dp(3), h - dp(3), p);   // nama turun ke dasar kartu, tanpa HP
            }
            p.clearShadowLayer();
            if (selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(3));
                p.setColor(0xFF43A047);
                c.drawRect(dp(1), dp(1), w - dp(1), h - dp(1), p);
            }
        }
    }

    private void applyViewSelection() {
        view.setTile(tile);
        view.setObjType(objType);
        view.setBuildingKind(bldKind);
    }

    private void buildPalette() {
        buildPaletteInner();
        // strip dalam layout (bukan overlay): hilang utuh bila mode tidak punya palette
        if (paletteStrip != null)
            paletteStrip.setVisibility(palette.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    /** Tombol palette: lebar dari label terpanjang yang mungkin, tinggi sel panel. */
    private Button palButton(String text, String longest, View.OnClickListener l) {
        Button b = Ui.button(this, text, l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, Ui.TEXT_SP, longest), Math.max(dp(36), cellH - dp(2)));
        lp.setMargins(dp(2), dp(3), dp(2), dp(3));
        palette.addView(b, lp);
        return b;
    }

    private void palAdd(Button b, String longest) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.colWidth(this, Ui.TEXT_SP, longest), Math.max(dp(36), cellH - dp(2)));
        lp.setMargins(dp(2), dp(3), dp(2), dp(3));
        palette.addView(b, lp);
    }

    private void buildPaletteInner() {
        cancelPick();
        palette.removeAllViews();
        if (mode == MapView.PAN) { applyViewSelection(); return; }   // Geser: no palette
        if (mode == MapView.PATH) { buildPathPalette(); applyViewSelection(); return; }
        if (mode == MapView.ROUTE) { buildRoutePalette(); applyViewSelection(); return; }
        if (mode == MapView.SCRIPT) { buildScriptPalette(); applyViewSelection(); return; }
        if (mode == MapView.ZONE) { buildZonePalette(); applyViewSelection(); return; }
        if (mode == MapView.ERASE) { applyViewSelection(); return; }
        if (mode == MapView.OBJ_ADD) {
            palButton("ID 0-95...", "ID 0-95...",
                    new View.OnClickListener() { public void onClick(View v) { rawObjectDialog(); } });
        }
        final boolean bldMode = mode >= MapView.BLD_ADD && mode <= MapView.BLD_EDIT;
        final boolean objMode = mode == MapView.OBJ_ADD || mode == MapView.OBJ_DEL;
        int[] ids;
        if (bldMode) {
            ids = AowMap.PALETTE.clone();
        } else {
            ids = objMode ? (showAll ? allObjIds : objIds) : (showAll ? allTileIds : tileIds);
        }
        int sel = bldMode ? bldKind : objMode ? objType : tile;
        for (final int id : ids) {
            Thumb t = new Thumb(id, objMode, bldMode, id == sel);
            t.setAlpha(id == sel ? 1f : 0.8f);
            LinearLayout.LayoutParams lp = bldMode ? new LinearLayout.LayoutParams(dp(104), dp(60))
                    : new LinearLayout.LayoutParams(dp(64), dp(48));
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (bldMode) {
                        bldKind = id; view.setBuildingKind(id);
                        int[] fp = AowMap.footprint(id);
                        if (mode != MapView.BLD_ADD) setMode(MapView.BLD_ADD);
                        String ru = AowMap.buildingNameRu(id);
                        int hp = AowMap.buildingHp(id);
                        info.setText(AowMap.kindName(id) + (ru.length() > 0 ? " / " + ru : "") + " ("
                                + (AowMap.owner(id) == 0 ? "pemain" : "musuh")
                                + ", " + fp[0] + "x" + fp[1] + " sel" + (hp > 0 ? ", HP " + hp : "")
                                + "). Ketuk peta untuk menaruh.");
                    } else if (objMode) {
                        objType = id; view.setObjType(id);
                        if (art != null) {
                            int[] fp = art.footprint(tileset, id);
                            info.setText("objek " + id + "  (jejak " + fp[0] + "x" + fp[1] + " sel)");
                        }
                    } else {
                        tile = id; view.setTile(id);
                        if (mode != MapView.PAINT && mode != MapView.FILL) setMode(MapView.PAINT);
                    }
                    buildPalette();
                }
            });
            palette.addView(t, lp);
        }
        applyViewSelection();
    }

    // ------------------------------------------------------------------ path / script / export

    private void rawObjectDialog() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(objType));
        et.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this)
                .setTitle("Tipe objek mentah (0-95)")
                .setView(et)
                .setPositiveButton("Pakai", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int v = Math.max(0, Math.min(95, num(et, objType)));
                        objType = v;
                        view.setObjType(v);
                        buildPalette();
                        info.setText("objek " + v + " dipilih. Ketuk peta untuk menaruh.");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void buildPathPalette() {
        for (int g = 0; g < 3; g++) {
            final int grp = g;
            Button b = Ui.button(this, "", null);
            pathBtns[g] = b;
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    view.setPathGroup(grp);
                    refreshToolLabels();
                    info.setText("Rally Point grup " + grp + ": " + entry.map.attackPath(grp).size() + " titik. Ketuk sel untuk menambah.");
                }
            });
            palAdd(b, "Grup 2 (99/99)");
        }
        Button clear = Ui.button(this, "Kosongkan grup", null);
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                AowMap m = entry.map;
                int g = view.getPathGroup();
                if (m.attackPath(g).isEmpty()) { info.setText("Grup " + g + " sudah kosong."); return; }
                view.checkpoint();
                String err = m.setAttackPath(g, new ArrayList<int[]>());
                if (err != null) { view.discardCheckpoint(); info.setText(err); return; }
                view.reload();
                refreshToolLabels();
                info.setText("Semua Rally Point grup " + g + " dihapus.");
            }
        });
        palAdd(clear, "Kosongkan grup");
        refreshToolLabels();
    }

    private void buildRoutePalette() {
        for (int g = 0; g < 3; g++) {
            final int grp = g;
            Button b = Ui.button(this, "", null);
            routeBtns[g] = b;
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    view.setRouteGroup(grp);
                    refreshToolLabels();
                    int n = entry.map.attackRoutes(grp).size();
                    info.setText("Route serang grup " + grp + ": " + n + " route"
                            + (n == 0 ? ". Ketuk sel untuk membuat route pertama." : ". Ketuk sel untuk menambah titik."));
                }
            });
            palAdd(b, "Grup 2 (10/10)");
        }
        // the route being edited: tap to go to the next one
        btnRouteSel = Ui.button(this, "", null);
        btnRouteSel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = entry.map.attackRoutes(view.getRouteGroup()).size();
                if (n == 0) { info.setText("Grup ini belum punya route. Ketuk sel di peta atau tekan + Route."); return; }
                view.setRouteSel((view.getRouteSel() + 1) % n);
                refreshToolLabels();
                info.setText("Route " + (view.getRouteSel() + 1) + " dari " + n + " dipilih.");
            }
        });
        palAdd(btnRouteSel, "Route 10/10 (50 titik)");

        Button add = Ui.button(this, "+ Route", null);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                AowMap m = entry.map;
                int g = view.getRouteGroup();
                List<List<int[]>> rs = m.attackRoutes(g);
                if (!m.scriptEditable()) { info.setText("Data route serang peta ini tidak dikenali"); return; }
                if (rs.size() >= AowMap.MAX_ROUTES) { info.setText("Grup " + g + " sudah punya " + AowMap.MAX_ROUTES + " route (batas game)."); return; }
                view.checkpoint();
                rs.add(new ArrayList<int[]>());
                String err = m.setAttackRoutes(g, rs);
                if (err != null) { view.discardCheckpoint(); info.setText(err); return; }
                view.reload();
                view.setRouteSel(rs.size() - 1);
                refreshToolLabels();
                info.setText("Route " + rs.size() + " dibuat. Ketuk sel di peta untuk menambah titik.");
            }
        });
        palAdd(add, "+ Route");

        Button del = Ui.button(this, "Hapus route", null);
        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                AowMap m = entry.map;
                int g = view.getRouteGroup(), i = view.getRouteSel();
                List<List<int[]>> rs = m.attackRoutes(g);
                if (i >= rs.size()) { info.setText("Tidak ada route yang dipilih."); return; }
                view.checkpoint();
                rs.remove(i);
                String err = m.setAttackRoutes(g, rs);
                if (err != null) { view.discardCheckpoint(); info.setText(err); return; }
                view.reload();
                refreshToolLabels();
                info.setText("Route " + (i + 1) + " grup " + g + " dihapus (" + rs.size() + " route tersisa).");
            }
        });
        palAdd(del, "Hapus route");

        Button clear = Ui.button(this, "Kosongkan grup", null);
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                AowMap m = entry.map;
                int g = view.getRouteGroup();
                if (m.attackRoutes(g).isEmpty()) { info.setText("Grup " + g + " sudah kosong."); return; }
                view.checkpoint();
                String err = m.setAttackRoutes(g, new ArrayList<List<int[]>>());
                if (err != null) { view.discardCheckpoint(); info.setText(err); return; }
                view.reload();
                refreshToolLabels();
                info.setText("Semua route grup " + g + " dihapus. Grup tanpa route tidak pernah menyerang.");
            }
        });
        palAdd(clear, "Kosongkan grup");
        refreshToolLabels();
    }

    private void buildScriptPalette() {
        btnScriptList = Ui.button(this, "", null);
        btnScriptList.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showScriptList(); } });
        palAdd(btnScriptList, "Daftar Script (100/100)");
        Button add = Ui.button(this, "Tambah event", null);
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { newEventDialog(entry.map.width / 2, entry.map.height / 2); } });
        palAdd(add, "Tambah event");
        refreshToolLabels();
    }

    private void buildZonePalette() {
        btnZoneList = Ui.button(this, "", null);
        btnZoneList.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showZoneList(); } });
        palAdd(btnZoneList, "Daftar zona (999)");
        Button add = Ui.button(this, "Tambah zona", null);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                AowMap m = entry.map;
                if (!m.scriptEditable()) { toast("Data zona AI peta ini tidak dikenali"); return; }
                int x = Math.max(0, m.width / 2 - 4), y = Math.max(0, m.height / 2 - 4);
                view.selectZone(-1);
                zoneDialog(-1, new int[]{0, 0, x, y, Math.min(8, m.width - x), Math.min(8, m.height - y)});
            }
        });
        palAdd(add, "Tambah zona");
        refreshToolLabels();
    }

    /** Every AI zone in one list: tap one to edit it. */
    private void showZoneList() {
        final AowMap m = entry.map;
        if (!m.scriptEditable()) { toast("Data zona AI peta ini tidak dikenali"); return; }
        final List<int[]> zs = m.aiZones();
        if (zs.isEmpty()) {
            Toast.makeText(this, "Peta ini belum punya zona AI. Ketuk sel di peta atau Tambah zona.", Toast.LENGTH_LONG).show();
            return;
        }
        CharSequence[] items = new CharSequence[zs.size()];
        for (int i = 0; i < zs.size(); i++) items[i] = zoneLabel(i, zs.get(i));
        Ui.big(this, new AlertDialog.Builder(this)
                .setTitle("Zona AI (" + zs.size() + ")")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        view.selectZone(which);
                        zoneDialog(which, zs.get(which));
                    }
                })
                .setNegativeButton("Tutup", null)
                .show());
    }

    /** Keeps the counters on the path / script palette buttons current. */
    private void refreshToolLabels() {
        if (mode == MapView.PATH) {
            for (int g = 0; g < 3; g++) {
                Button b = pathBtns[g];
                if (b == null) continue;
                boolean sel = g == view.getPathGroup();
                b.setText("Grup " + g + " (" + entry.map.attackPath(g).size() + "/" + AowMap.MAX_PATH_POINTS + ")");
                b.setBackground(Ui.btnDrawable(this, sel ? PATH_COLORS[g] : Ui.BTN));
                b.setTextColor(sel ? Color.WHITE : Ui.TEXT);
            }
        } else if (mode == MapView.ROUTE) {
            for (int g = 0; g < 3; g++) {
                Button b = routeBtns[g];
                if (b == null) continue;
                boolean sel = g == view.getRouteGroup();
                b.setText("Grup " + g + " (" + entry.map.attackRoutes(g).size() + "/" + AowMap.MAX_ROUTES + ")");
                b.setBackground(Ui.btnDrawable(this, sel ? ROUTE_COLORS[g] : Ui.BTN));
                b.setTextColor(sel ? Color.WHITE : Ui.TEXT);
            }
            if (btnRouteSel != null) {
                List<List<int[]>> rs = entry.map.attackRoutes(view.getRouteGroup());
                int pts = 0;
                for (List<int[]> r : rs) pts += r.size();
                btnRouteSel.setText(rs.isEmpty() ? "Route -" : "Route " + (view.getRouteSel() + 1) + "/" + rs.size()
                        + " (" + (view.getRouteSel() < rs.size() ? rs.get(view.getRouteSel()).size() : 0) + " titik)");
            }
        } else if (mode == MapView.SCRIPT && btnScriptList != null) {
            btnScriptList.setText("Daftar Script (" + entry.map.script().size() + "/" + AowMap.MAX_EVENTS + ")");
        } else if (mode == MapView.ZONE && btnZoneList != null) {
            btnZoneList.setText("Daftar zona (" + entry.map.aiZones().size() + ")");
        }
    }

    private void showScriptList() {
        final AowMap m = entry.map;
        if (!m.scriptEditable()) { Toast.makeText(this, "Script Map ini tidak dikenali", Toast.LENGTH_LONG).show(); return; }
        final List<int[]> ev = m.script();
        CharSequence[] items = new CharSequence[ev.size()];
        for (int i = 0; i < ev.size(); i++) {
            int[] e = ev.get(i);
            items[i] = MapScript.eventListLabel(i, e);
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Script Map (" + ev.size() + "/" + AowMap.MAX_EVENTS + ")");
        if (ev.isEmpty()) {
            b.setMessage("Belum ada event.");
        } else {
            b.setItems(items, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    saveScriptScroll(((AlertDialog) d).getListView());   // before the list goes away
                    List<int[]> now = m.script();
                    if (which < now.size()) showEventDialog(which, now.get(which), true);
                }
            });
        }
        b.setPositiveButton("Tambah di akhir", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { newEventDialog(m.width / 2, m.height / 2, true); }
        });
        b.setNegativeButton("Tutup", null);
        final AlertDialog dlg = b.create();
        // remember the scroll position whenever the list closes (item tapped, Tutup, Tambah, back)
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) { saveScriptScroll(dlg.getListView()); }
        });
        Ui.big(this, dlg);
        final ListView lv = dlg.getListView();
        if (lv != null) Ui.noScrollBars(lv);
        if (lv != null && !ev.isEmpty()) {
            final int pos = Math.max(0, Math.min(scriptListPos, ev.size() - 1)), top = scriptListTop;
            lv.setSelectionFromTop(pos, top);
            lv.post(new Runnable() { public void run() { lv.setSelectionFromTop(pos, top); } });   // again once laid out
        }
    }

    /** Remembers the first visible row of the Script Map list and how far it is scrolled. */
    private void saveScriptScroll(ListView lv) {
        if (lv == null || lv.getChildCount() == 0) return;
        scriptListPos = lv.getFirstVisiblePosition();
        scriptListTop = lv.getChildAt(0).getTop() - lv.getPaddingTop();
    }

    private void newEventDialog(int x, int y) { newEventDialog(x, y, false); }

    /** fromList: opened from the Script Map list, so the list comes back when the dialog closes. */
    private void newEventDialog(int x, int y, boolean fromList) {
        if (entry.map.script().size() >= AowMap.MAX_EVENTS) {
            Toast.makeText(this, "Batas " + AowMap.MAX_EVENTS + " event script tercapai", Toast.LENGTH_LONG).show();
            if (fromList) showScriptList();
            return;
        }
        showEventDialog(-1, new int[]{27, x, y, 32, 0, 0}, fromList);
    }

    @Override
    public void onScriptCell(int x, int y) {
        if (pickDialog != null) { finishPick(x, y); return; }
        final AowMap m = entry.map;
        if (!m.scriptEditable()) { Toast.makeText(this, "Script Map ini tidak dikenali", Toast.LENGTH_LONG).show(); return; }
        final List<int[]> ev = m.script();
        final ArrayList<Integer> here = new ArrayList<Integer>();
        for (int i = 0; i < ev.size(); i++) {
            int[] e = ev.get(i);
            if (MapView.eventHasPlace(e) && e[1] == x && e[2] == y) here.add(i);
        }
        if (here.isEmpty()) { newEventDialog(x, y); return; }
        if (here.size() == 1) { view.selectEvent(here.get(0)); showEventDialog(here.get(0), ev.get(here.get(0))); return; }
        CharSequence[] items = new CharSequence[here.size()];
        for (int k = 0; k < here.size(); k++) {
            int i = here.get(k);
            items[k] = MapScript.eventListLabel(i, ev.get(i));
        }
        new AlertDialog.Builder(this)
                .setTitle("Event di x=" + x + " y=" + y)
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        int i = here.get(which);
                        view.selectEvent(i);
                        showEventDialog(i, ev.get(i));
                    }
                })
                .setNeutralButton("Event baru di sini", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        newEventDialog(ev.get(here.get(0))[1], ev.get(here.get(0))[2]);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Hides the event dialog so the person can tap a map cell; the tap fills X and Y (see finishPick). */
    private void startPick(AlertDialog dlg, EditText fX, EditText fY) {
        if (dlg == null) return;
        pickDialog = dlg; pickX = fX; pickY = fY;
        dlg.hide();
        info.setText("Ketuk sel di peta untuk mengisi X,Y event (tombol Back = batal)");
        toast("Ketuk sel di peta");
    }

    private void finishPick(int x, int y) {
        AlertDialog dlg = pickDialog;
        EditText fx = pickX, fy = pickY;
        pickDialog = null; pickX = null; pickY = null;
        fx.setText(String.valueOf(x));
        fy.setText(String.valueOf(y));
        info.setText("X=" + x + " Y=" + y + " dipilih.");
        Ui.big(this, dlg);
    }

    /** Leaves pick mode without changing X / Y and brings the event dialog back. */
    private void cancelPick() {
        AlertDialog dlg = pickDialog;
        pickDialog = null; pickX = null; pickY = null;
        if (dlg != null) Ui.big(this, dlg);
    }

    /** Add (index = -1) or edit one script event. The script runs strictly in order, so the position matters. */
    private void showEventDialog(final int index, int[] e0) { showEventDialog(index, e0, false); }

    /** fromList: the dialog was opened from the Script Map list; Terapkan, Batal and Hapus then return to that list. */
    private void showEventDialog(final int index, int[] e0, final boolean fromList) {
        final AowMap m = entry.map;
        final int n = m.script().size();
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        TextView hint = new TextView(this);
        hint.setText("Script berjalan berurutan: tiap event menunggu (Jeda x 10 tik) sesudah event sebelumnya. "
                + "Ketuk Op, A, dan Grup untuk memilih dari daftar angka dan namanya. "
                + "Field yang tidak dipakai op terpilih dinonaktifkan dan nilainya tidak diubah saat disimpan. "
                + "Hanya flag Op 33 A=29 yang perilakunya belum dirinci.");
        hint.setTextSize(12);
        form.addView(hint);
        final ChoiceField fOp = new ChoiceField(this, form, "Op (ketuk untuk memilih)", "Pilih Op", e0[0],
                MapScript.OP_MIN, MapScript.OP_MAX, false, new ChoiceField.Source() {
            public int[] values() {
                int[] r = new int[MapScript.OP_MAX - MapScript.OP_MIN + 1];
                for (int i = 0; i < r.length; i++) r[i] = MapScript.OP_MIN + i;
                return r;
            }
            public String label(int v) { return MapScript.opMenuLabel(v); }
        });
        final EditText fX = numField(form, "X", e0[1]);
        final EditText fY = numField(form, "Y", e0[2]);
        final AlertDialog[] self = new AlertDialog[1];
        final Button pick = new Button(this);
        pick.setText("Pilih X,Y dari peta");
        pick.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startPick(self[0], fX, fY); }
        });
        form.addView(pick);
        // Op 27: what A spawns depends on the side, i.e. on the Grup field that is created below
        final ChoiceField[] grp = new ChoiceField[1];
        final int group0 = e0[5];
        final ChoiceField fA = new ChoiceField(this, form, "A (ketuk untuk memilih: kode unit / parameter)", "Pilih A", e0[3],
                0, 255, true, new ChoiceField.Source() {
            private int group() { return grp[0] != null ? grp[0].get() : group0; }
            public int[] values() { return MapScript.aValues(fOp.get(), m); }
            public String label(int v) { return MapScript.aLabel(fOp.get(), v, group(), m); }
        });
        // field labels/enabled state are wired below, once fG exists
        final EditText fB = numField(form, "Jeda (x10 tik)", e0[4]);
        final ChoiceField fG = new ChoiceField(this, form, "Grup (ketuk untuk memilih)", "Pilih Grup", e0[5],
                0, 255, true, new ChoiceField.Source() {
            public int[] values() { return MapScript.groupValues(fOp.get(), fA.get()); }
            public String label(int v) { return MapScript.groupLabel(v); }
        });
        grp[0] = fG;
        // Labels and enabled state follow the chosen op (and A for the op 33 group): unused fields are
        // disabled but keep their value, so an old map round-trips byte for byte. The pick-from-map
        // button only exists for positional ops 26/27/35/36/37 (op 24 = score, op 25 = credits).
        final Runnable refreshFields = new Runnable() { public void run() {
            int op = fOp.get(), a = fA.get();
            TextView lx = (TextView) fX.getTag(), ly = (TextView) fY.getTag();
            lx.setText(MapScript.xFieldLabel(op));
            ly.setText(MapScript.yFieldLabel(op));
            boolean xy = MapScript.usesXY(op);
            fX.setEnabled(xy); fY.setEnabled(xy);
            fX.setAlpha(xy ? 1f : 0.45f); fY.setAlpha(xy ? 1f : 0.45f);
            lx.setAlpha(xy ? 1f : 0.45f); ly.setAlpha(xy ? 1f : 0.45f);
            pick.setVisibility(MapScript.isPositional(op) ? View.VISIBLE : View.GONE);
            fG.setFieldLabel(MapScript.groupFieldLabel(op, a));
            fG.setFieldEnabled(MapScript.usesGroup(op, a));
        } };
        fOp.setOnChange(new Runnable() { public void run() { fA.refresh(); refreshFields.run(); } });
        fA.setOnChange(new Runnable() { public void run() { refreshFields.run(); } });
        fG.setOnChange(new Runnable() { public void run() { fA.refresh(); } });
        refreshFields.run();
        final int maxPos = index < 0 ? n + 1 : n;
        final EditText fPos = numField(form, "Urutan (1-" + maxPos + ")", index < 0 ? n + 1 : index + 1);
        ScrollView sv = new ScrollView(this);
        Ui.noScrollBars(sv);
        sv.addView(form);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(index < 0 ? "Event script baru" : "Event #" + (index + 1) + ": " + MapScript.opName(e0[0]))
                .setView(sv)
                .setPositiveButton("Terapkan", null)      // real handler is set after show(): the form stays open when something is refused
                .setNegativeButton("Batal", null);
        if (index >= 0) {
            b.setNeutralButton("Hapus", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    List<int[]> ev = m.script();
                    if (index >= ev.size()) return;
                    ev.remove(index);
                    view.checkpoint();
                    String err = m.setScript(ev);
                    if (err != null) { view.discardCheckpoint(); toast(err); return; }
                    view.reload();
                    view.selectEvent(-1);
                    refreshToolLabels();
                    info.setText("Event #" + (index + 1) + " dihapus.");
                }
            });
        }
        final AlertDialog dlg = b.create();
        self[0] = dlg;
        if (fromList) {
            dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
                public void onDismiss(DialogInterface d) { showScriptList(); }
            });
        }
        Ui.big(this, dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View btn) {
                final int[] v = {fOp.get(), num(fX, 0), num(fY, 0), fA.get(), num(fB, 0), fG.get()};
                final int pos = num(fPos, maxPos);
                // Central audit validation: positional ops 26/27/35/36/37 must lie inside the map, crash
                // group/A values are refused. Op 24 x,y are score parameters and op 25 x,y are credits,
                // so they are NOT bounds-checked (stock maps use op 24 y=50/70/80 on 40..80 tall maps).
                String verr = MapScript.validateEvent(v, m.width, m.height);
                if (verr != null) { toast(verr); return; }
                if (pos < 1 || pos > maxPos) { toast("Urutan harus 1-" + maxPos); return; }
                final int j = pos - 1;
                boolean occupied = index < 0 ? j < n : j != index;
                if (!occupied) { commitEvent(dlg, m, index, v, j, false); return; }

                // the chosen Urutan already belongs to another event: ask what to do with it
                List<int[]> now = m.script();
                int[] other = now.get(j);
                String who = "Event saat ini: " + MapScript.eventListLabel(j, other) + ".\n\n";
                String msg;
                if (index >= 0) {
                    msg = who + "GANTI = tukar tempat: event #" + pos + " pindah ke #" + (index + 1) + ", event ini jadi #" + pos + ". Urutan lain tidak berubah.\n\n"
                            + "GESER = event ini jadi #" + pos + ", event lain ikut bergeser: "
                            + (j < index ? "#" + pos + " dan seterusnya sampai #" + index + " jadi +1."
                                         : "#" + (index + 2) + " sampai #" + pos + " jadi -1.");
                } else {
                    msg = who + "GANTI = event #" + pos + " yang lama dihapus, diganti event baru ini.\n\n"
                            + "GESER = event baru disisipkan di #" + pos + ", event #" + pos + " dan seterusnya jadi +1.";
                }
                new AlertDialog.Builder(EditorActivity.this)
                        .setTitle("Urutan " + pos + " sudah dipakai")
                        .setMessage(msg)
                        .setPositiveButton("Geser", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d2, int w2) { commitEvent(dlg, m, index, v, j, false); }
                        })
                        .setNegativeButton("Ganti", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d2, int w2) { commitEvent(dlg, m, index, v, j, true); }
                        })
                        .setNeutralButton("Batal", null)
                        .show();
            }
        });
    }

    /**
     * Writes an edited / new script event at 0-based position {@code j}. index = -1 for a new event.
     * Without {@code swap}: the event is inserted at j and the others shift (Geser). With {@code swap}: an edited event
     * trades places with the event at j (Ganti); a new event replaces the event at j.
     */
    private void commitEvent(AlertDialog dlg, AowMap m, int index, int[] v, int j, boolean swap) {
        List<int[]> ev = m.script();
        if (index < 0) {
            if (swap && j < ev.size()) ev.set(j, v); else ev.add(Math.min(j, ev.size()), v);
        } else if (index >= ev.size()) {
            toast("Event sudah berubah, buka lagi dari daftar script");
            return;
        } else if (j == index) {
            ev.set(index, v);
        } else if (swap) {
            int[] other = ev.get(j);
            ev.set(index, other);
            ev.set(j, v);
        } else {
            ev.remove(index);
            ev.add(j, v);
        }
        view.checkpoint();
        String err = m.setScript(ev);
        if (err != null) { view.discardCheckpoint(); toast(err); return; }
        view.reload();
        view.selectEvent(j);
        refreshToolLabels();
        info.setText(MapView.describeEvent(j, v));
        dlg.dismiss();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ------------------------------------------------------------------ listrik

    @Override
    public void onMapChanged() { cekListrik(); }

    /**
     * Memberi notifikasi saat listrik sebuah sisi habis (pembangkit lebih kecil dari pemakaian) dan saat kembali cukup.
     * Hanya notifikasi: bangunan tetap bisa dipasang dan tidak dikunci.
     */
    private void cekListrik() {
        if (view == null || view.getMap() == null) return;
        AowMap cur = view.getMap();
        for (int side = 0; side <= 1; side++) {
            int[] pw = Power.balance(cur, side);
            boolean habis = pw[0] < pw[1];
            if (habis == listrikHabis[side]) continue;
            listrikHabis[side] = habis;
            String pihak = side == 0 ? "Pemain" : "Musuh";
            if (habis) {
                toast("Listrik " + pihak + " habis: pembangkit " + pw[0] + ", pemakaian " + pw[1]
                        + " (kurang " + (pw[1] - pw[0]) + "). Bangunan tetap bisa dipasang.");
            } else {
                toast("Listrik " + pihak + " cukup lagi: pembangkit " + pw[0] + ", pemakaian " + pw[1] + ".");
            }
        }
        if (title != null) updateTitle();   // the warning line stays on the title until power is enough
    }

    /** Ekspor file map mentah lewat SAF. BUKAN simpan ke game (itu tombol Save). */
    private void exportMap() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/octet-stream");
        i.putExtra(Intent.EXTRA_TITLE, entry.file);
        startActivityForResult(i, REQ_EXPORT);
    }

    /**
     * Simpan ke area kerja editor: map/K -> commit domain map; misi CC -> byte ke misi lalu commit cc/*.
     * Berlaku di game baru sesudah Terapkan (Session.applyToGame). Null = tersimpan; selain itu
     * pesan penolakan (tidak ada yang diterbitkan, edit in-memory utuh).
     */
    private String saveNow() {
        if (ccIdx >= 0) {
            if (!saveToMission()) return "Misi tidak ditemukan; perubahan belum tersimpan.";
            return Session.commitCampaigns();
        }
        String err = Session.commitMaps();
        if (err == null) {          // snapshot Buang = keadaan tersimpan terakhir
            Session.snapEntry = entry;
            Session.snapMap = entry.map.deepCopy();
            Session.snapName = entry.name;
            roundTrip = entry.map.roundTrip();
            updateTitle();
        }
        return err;
    }

    /** Pesan simpan ditolak; {@code leaveAnyway} bukan null = tawarkan keluar dengan edit in-memory. */
    private void notSaved(String err, final Runnable leaveAnyway) {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Belum tersimpan di editor")
                .setMessage(err + "\n\nPerubahan tetap ada di editor selama aplikasi terbuka; "
                        + "game tetap memakai data lama.")
                .setPositiveButton("Tetap di sini", null);
        if (leaveAnyway != null)
            b.setNegativeButton("Keluar saja", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { leaveAnyway.run(); }
            });
        b.show();
    }

    /** PNG: menyimpan seluruh gambar map sesuai tampilan aktif (lapisan ID / Unit / Route / Zone / Script yang menyala ikut tergambar). */
    private void exportPng() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/png");
        String base = entry.name == null ? "map" : entry.name.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
        if (base.length() == 0) base = "map";
        i.putExtra(Intent.EXTRA_TITLE, base + ".png");
        startActivityForResult(i, REQ_PNG);
    }

    private void writePng(final Uri uri) {
        final android.graphics.Bitmap bmp = view.renderFull(12000000L);   // digambar di UI thread (cat dipakai bersama), dikompres di thread lain
        if (bmp == null) { toast("Gagal membuat gambar PNG (memori kurang)."); return; }
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    OutputStream out = getContentResolver().openOutputStream(uri);
                    try {
                        if (!bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("kompres PNG gagal");
                    } finally {
                        out.close();
                    }
                    msg = "PNG tersimpan (" + bmp.getWidth() + "x" + bmp.getHeight() + " px).";
                } catch (Exception ex) {
                    msg = "Gagal menyimpan PNG: " + ex;
                }
                bmp.recycle();
                final String m = msg;
                runOnUiThread(new Runnable() { public void run() { toast(m); } });
            }
        }).start();
    }

    /** Art dan tabel blokir selalu dari resource game. */
    private JarProject gameSource() {
        return (ccIdx >= 0 && Session.project != null) ? Session.project : project;
    }

    /** Tabel blokir game (d0/ml dari APK). */
    private Passability passability() {
        return Session.passability(gameSource());
    }

    /**
     * Menulis byte peta yang sedang diedit kembali ke misi Custom Campaign (ccIdx). Ukuran di atas batas game tetap
     * disimpan (agar kerja tidak hilang) tetapi diberi peringatan; layar Custom Campaign menandainya merah dan
     * commit ke game menolaknya. Mengembalikan false bila gagal.
     */
    private boolean saveToMission() {
        com.aowmaps.tool.CustomCampaign cc = Session.campaign;
        if (cc == null || ccIdx < 0 || ccIdx >= cc.size()) { toast("Misi tidak ditemukan; perubahan tidak tersimpan."); return false; }
        byte[] bytes;
        try {
            bytes = mapBytes();
        } catch (RuntimeException ex) {
            toast("Gagal menyiapkan map: " + ex);
            return false;
        }
        cc.missions.get(ccIdx).setMapFile(bytes);
        cc.dirty = true;
        savedSnapshot = bytes;
        return true;   // kebesaran dll ditolak commitCampaigns dengan pesan jelas
    }

    private byte[] mapBytes() {
        Passability pass = passability();
        if (pass != null) entry.map.syncPassability(pass);
        return entry.map.toBytes();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PNG) {
            if (res == RESULT_OK && data != null && data.getData() != null) writePng(data.getData());
            return;
        }
        if (req != REQ_EXPORT) return;
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final byte[] bytes;
        try {
            bytes = mapBytes();
        } catch (RuntimeException ex) {
            toast("Gagal menyiapkan map: " + ex);
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    OutputStream out = getContentResolver().openOutputStream(uri);
                    out.write(bytes);
                    out.close();
                    msg = "File map diekspor (" + bytes.length + " byte). Ini bukan simpan ke game; pakai Save untuk itu.";
                } catch (Exception ex) {
                    msg = "Gagal menyimpan file map: " + ex;
                }
                final String m = msg;
                runOnUiThread(new Runnable() { public void run() { toast(m); } });
            }
        }).start();
    }

    // ------------------------------------------------------------------ random generator

    private CheckBox check(LinearLayout parent, String label, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(on);
        parent.addView(c);
        return c;
    }

    /** A labelled slider min..max; read it back with value(bar, min). */
    private SeekBar slider(LinearLayout parent, final String label, final String unit, final int min, int max, int value) {
        final TextView tv = new TextView(this);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(min, Math.min(max, value)) - min);
        tv.setText(label + ": " + (bar.getProgress() + min) + unit);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                tv.setText(label + ": " + (progress + min) + unit);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        parent.addView(tv);
        parent.addView(bar);
        return bar;
    }

    private static int value(SeekBar bar, int min) { return bar.getProgress() + min; }

    private RadioButton[] choices(LinearLayout parent, String[] labels, int selected) {
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(LinearLayout.HORIZONTAL);
        RadioButton[] out = new RadioButton[labels.length];
        for (int i = 0; i < labels.length; i++) {
            out[i] = new RadioButton(this);
            out[i].setId(View.generateViewId());
            out[i].setText(labels[i]);
            group.addView(out[i]);
        }
        group.check(out[selected].getId());
        parent.addView(group);
        return out;
    }

    /** An indented block of settings that is only visible while its check box is on. */
    private LinearLayout section(LinearLayout parent, CheckBox owner) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), 0, 0, dp(6));
        box.setVisibility(owner.isChecked() ? View.VISIBLE : View.GONE);
        owner.setTag(box);                                // a later listener on the same checkbox must keep toggling the section
        owner.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { box.setVisibility(on ? View.VISIBLE : View.GONE); }
        });
        parent.addView(box);
        return box;
    }

    private void randomDialog() {
        final Passability pass = passability();
        if (pass == null) { toast("Data d0/ml game tidak terbaca, fitur acak tidak bisa dipakai"); return; }
        if (!entry.map.structured) { toast("Format peta ini tidak dikenali"); return; }
        final int[] visible = view.visibleCells();
        RandomGen.Options last = genLast;
        if (last == null) {
            last = new RandomGen.Options();
            last.objects = true;
            int enemy = entry.map.countOwner(1);
            if (enemy > 0) last.buildingCount = enemy;
        }

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(16));
        TextView hint = new TextView(this);
        hint.setText("Centang yang mau diacak. Titik spawn unit dan area yang tadinya tersambung dijaga tetap bisa dilewati. "
                + "Hasilnya bisa dibatalkan dengan Undo. Gulir ke bawah untuk pilihan lainnya.");
        hint.setTextSize(12);
        form.addView(hint);

        final CheckBox cDesigned = check(form, "Tata letak terencana (seperti peta buatan tangan)", last.designed);
        TextView designedHint = new TextView(this);
        designedHint.setText("Merencanakan jalan antar basis, hutan berumpun, dan bangunan berbaris. River: sungai dengan tempat "
                + "menyeberang, kolam, dan punggung batu. Mountain: bingkai dan punggung gunung, danau berbingkai gunung, "
                + "lembah dengan jalan rapi. Forest: serba hijau, rumpun-rumpun pohon tersebar merata di seluruh peta dengan celah sempit berkelok, pesisir dan danau, "
                + "padang terbuka di sekitar basis. Desert: pasir coklat, punggung batu, pohon mati jarang, oasis kecil. Matikan untuk acak murni seperti versi lama.");
        designedHint.setTextSize(12);
        designedHint.setPadding(dp(24), 0, 0, dp(6));
        form.addView(designedHint);
        final RadioButton[] layout = choices(form, new String[]{"River", "Mountain", "Forest", "Desert"}, last.layout);
        final CheckBox cSwitch = check(form, "Desert / Forest: pindah peta ke tileset 1 (tanah coklat besar)", genSwitch);
        for (RadioButton rb : layout) rb.setEnabled(cDesigned.isChecked());
        cDesigned.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { for (RadioButton rb : layout) rb.setEnabled(on); }
        });

        final CheckBox cTerrain = check(form, "Terrain (rumput, tanah, air)", last.terrain);
        LinearLayout s1 = section(form, cTerrain);
        final SeekBar sWater = slider(s1, "Air", "%", 0, 40, last.water);
        final SeekBar sDirt = slider(s1, "Tanah", "%", 0, 40, last.dirt);

        final CheckBox cObjects = check(form, "Objek (hutan, gunung, pohon)", last.objects);
        LinearLayout s2 = section(form, cObjects);
        final SeekBar sForest = slider(s2, "Hutan", "%", 0, 80, last.forest);
        final SeekBar sRock = slider(s2, "Gunung / batu", "%", 0, 20, last.rock);
        final CheckBox cReplaceObj = check(s2, "Hapus objek lama dulu", last.replaceObjects);

        // The tileset switch only works for Desert and Forest with terrain and objects (old objects replaced); Undo brings the old tileset back.
        final Runnable switchState = new Runnable() {
            public void run() {
                boolean on = cDesigned.isChecked() && (layout[3].isChecked() || layout[2].isChecked()) && cTerrain.isChecked() && cObjects.isChecked() && cReplaceObj.isChecked();
                cSwitch.setEnabled(on);
            }
        };
        CompoundButton.OnCheckedChangeListener switchListener = new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                if (b.getTag() instanceof View) ((View) b.getTag()).setVisibility(on ? View.VISIBLE : View.GONE);
                switchState.run();
            }
        };
        cDesigned.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { for (RadioButton rb : layout) rb.setEnabled(on); switchState.run(); }
        });
        for (RadioButton rb : layout) rb.setOnCheckedChangeListener(switchListener);
        cTerrain.setOnCheckedChangeListener(switchListener);
        cObjects.setOnCheckedChangeListener(switchListener);
        cReplaceObj.setOnCheckedChangeListener(switchListener);
        switchState.run();

        final CheckBox cBuildings = check(form, "Bangunan", last.buildings);
        LinearLayout s3 = section(form, cBuildings);
        final RadioButton[] side = choices(s3, new String[]{"Pemain", "Musuh"}, last.side);
        final SeekBar sCount = slider(s3, "Jumlah", "", 1, AowMap.MAX_PER_OWNER, last.buildingCount);
        final CheckBox cReplaceBld = check(s3, "Ganti bangunan lama pihak ini (tembok tetap)", last.replaceBuildings);
        final CheckBox cEnemyTypes = check(s3, "Campur bangunan tipe pemain untuk musuh: Infantry Center, Vehicle Factory, Generator, Battle Bunker, Missile Turret (hanya sisi Musuh; produksi unit memakai patch produksi AI yang sudah ada di game)", last.enemyPlayerTypes);
        final CheckBox cVisible = check(s3, "Hanya di area yang terlihat di layar (x " + visible[0] + "-"
                + (visible[0] + visible[2] - 1) + ", y " + visible[1] + "-" + (visible[1] + visible[3] - 1) + ")", genVisibleOnly);

        final CheckBox cPaths = check(form, "Rally Point + Route musuh", last.paths);
        LinearLayout s4 = section(form, cPaths);
        TextView pathHint = new TextView(this);
        pathHint.setText("Titik ini tempat berkumpul unit baru dari Barracks/Factory musuh. Hanya grup yang punya Barracks/Factory yang diubah.");
        pathHint.setTextSize(12);
        s4.addView(pathHint);
        final SeekBar sPoints = slider(s4, "Titik per grup", "", 1, AowMap.MAX_PATH_POINTS, last.pathPoints);
        final RadioButton[] dist = choices(s4, new String[]{"Dekat", "Sedang", "Maju"}, last.pathDistance);

        TextView gapHint = new TextView(this);
        gapHint.setText("Bangunan dan titik kumpul pasukan musuh tidak ditaruh lebih dekat dari jarak ini ke bangunan dan spawn "
                + "pemain (0 = tanpa batas). Kalau areanya terlalu sempit, jarak diturunkan otomatis (paling rendah "
                + RandomGen.MIN_SAFE_GAP + " sel).");
        gapHint.setTextSize(12);
        gapHint.setPadding(0, dp(10), 0, 0);
        form.addView(gapHint);
        final SeekBar sGap = slider(form, "Jarak aman musuh dari pemain", " sel", 0, 40, last.safeGap);

        TextView seedLabel = new TextView(this);
        seedLabel.setText("Seed (kosongkan = acak baru; isi angka yang sama untuk hasil yang sama)");
        form.addView(seedLabel);
        final EditText fSeed = new EditText(this);
        fSeed.setInputType(InputType.TYPE_CLASS_NUMBER);
        form.addView(fSeed);

        ScrollView sv = new ScrollView(this);
        Ui.noScrollBars(sv);
        sv.setFillViewport(false);   // isi lebih tinggi dari dialog: wajib bisa digulir sampai bawah
        sv.addView(form);
        Ui.big(this, new AlertDialog.Builder(this)
                .setTitle("Acak peta")
                .setView(sv)
                .setPositiveButton("Acak", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        RandomGen.Options o = new RandomGen.Options();
                        o.designed = cDesigned.isChecked();
                        o.layout = layout[3].isChecked() ? RandomGen.Options.DESERT : layout[2].isChecked() ? RandomGen.Options.FOREST : layout[1].isChecked() ? RandomGen.Options.MOUNTAIN : RandomGen.Options.RIVER;
                        o.terrain = cTerrain.isChecked();
                        o.objects = cObjects.isChecked();
                        genSwitch = cSwitch.isChecked();
                        o.switchTileset = cSwitch.isEnabled() && genSwitch;
                        o.buildings = cBuildings.isChecked();
                        o.paths = cPaths.isChecked();
                        o.water = value(sWater, 0);
                        o.dirt = value(sDirt, 0);
                        o.forest = value(sForest, 0);
                        o.rock = value(sRock, 0);
                        o.replaceObjects = cReplaceObj.isChecked();
                        o.side = side[0].isChecked() ? 0 : 1;
                        o.buildingCount = value(sCount, 1);
                        o.replaceBuildings = cReplaceBld.isChecked();
                        o.enemyPlayerTypes = cEnemyTypes.isChecked();
                        o.pathPoints = value(sPoints, 1);
                        o.pathDistance = dist[0].isChecked() ? 0 : dist[2].isChecked() ? 2 : 1;
                        o.safeGap = value(sGap, 0);
                        genVisibleOnly = cVisible.isChecked();
                        if (o.buildings && genVisibleOnly) {
                            if (visible[2] < 5 || visible[3] < 5) { toast("Area yang terlihat terlalu kecil, perkecil zoom dulu"); return; }
                            o.area = visible;
                        }
                        String s = fSeed.getText().toString().trim();
                        o.seed = new Random().nextInt(1000000);
                        if (s.length() > 0) {
                            try { o.seed = Long.parseLong(s); } catch (NumberFormatException e) { toast("Seed terlalu besar"); return; }
                        }
                        genLast = o;
                        runRandom(o, pass);
                    }
                })
                .setNegativeButton("Batal", null)
                .show());
    }

    /** Generates on a copy off the UI thread, then applies the result as one undo step. */
    private void runRandom(final RandomGen.Options o, final Passability pass) {
        final AowMap work = entry.map.copy();
        final AowMap spare = o.terrain ? entry.map.copy() : null;   // second try when the first result is too big for the game
        final int tilesetBefore = entry.map.tileset;
        final AlertDialog busy = new AlertDialog.Builder(this).setMessage("Mengacak peta...").setCancelable(false).show();
        new Thread(new Runnable() {
            public void run() {
                String report = null, error = null, note = "";
                AowMap result = work;
                try {
                    report = RandomGen.generate(work, pass, o);
                    // Terrain makes almost one run per cell (about 2 bytes each); a big map can pass the game's buffer (20000 bytes) and
                    // the game then loses the script, zones and briefing. Try again with look-alike ground tiles merged (same seed, same layout).
                    if (spare != null && work.toBytes().length > AowMap.MAX_FILE_BYTES) {
                        o.compactTiles = true;
                        try {
                            report = RandomGen.generate(spare, pass, o);
                            result = spare;
                            note = "\nTile rumput/tanah sejenis digabung supaya peta muat di batas game.";
                        } finally {
                            o.compactTiles = false;
                        }
                    }
                    int size = result.toBytes().length;
                    if (size > AowMap.MAX_FILE_BYTES)
                        note += "\nPERINGATAN: ukuran peta " + size + " byte, melewati batas game " + AowMap.MAX_FILE_BYTES
                                + " byte. Kurangi Hutan / Air / Tanah, lalu acak lagi.";
                } catch (IllegalStateException e) {
                    error = e.getMessage();
                } catch (RuntimeException e) {
                    error = e.toString();
                }
                final String ok = report, bad = error, extra = note;
                final AowMap done = result;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        busy.dismiss();
                        if (bad != null) {
                            info.setText("Gagal mengacak: " + bad);
                            toast("Gagal mengacak: " + bad);
                            return;
                        }
                        view.applyGenerated(done);
                        syncTileset();
                        if (entry.map.tileset != tilesetBefore) toast("Tileset peta diganti ke " + entry.map.tileset + ". Undo mengembalikannya.");
                        updateTitle();
                        refreshToolLabels();
                        cekListrik();
                        info.setText(ok + extra + "\nSeed " + o.seed + ". Tekan Undo untuk membatalkan, atau Acak lagi untuk hasil lain.");
                    }
                });
            }
        }).start();
    }

    // ------------------------------------------------------------------ building dialog

    private ScrollView scrolling(View content) {
        ScrollView sv = new ScrollView(this);
        Ui.noScrollBars(sv);
        sv.addView(content);
        return sv;
    }

    private EditText numField(LinearLayout parent, String label, int value) {
        TextView tv = new TextView(this);
        tv.setText(label);
        parent.addView(tv);
        EditText et = new EditText(this);
        et.setTag(tv);   // caption, for dialogs that rename/disable the field per op
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(value));
        et.setSelectAllOnFocus(true);
        parent.addView(et);
        return et;
    }

    private static int num(EditText et, int def) {
        try { return Integer.parseInt(et.getText().toString().trim()); } catch (NumberFormatException e) { return def; }
    }

    @Override
    public void onBuilding(final int index) {
        final AowMap m = entry.map;
        if (index < 0 || index >= m.buildings.size()) return;
        final int[] b = m.buildings.get(index);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        TextView hint = new TextView(this);
        hint.setText("Ketuk Tipe untuk memilih dari daftar. Grup AI 0-2 menentukan zona/gelombang AI yang memakai bangunan ini.");
        hint.setTextSize(12);
        form.addView(hint);
        final int dk = AowMap.displayKind(b);
        final int dg = AowMap.groupOf(b);
        final ChoiceField fKind = new ChoiceField(this, form, "Tipe (ketuk untuk memilih)", "Pilih Tipe", dk,
                0, 255, false, new ChoiceField.Source() {
            public int[] values() { return AowMap.PALETTE; }      // the same types as the Build+ palette
            public String label(int v) { return AowMap.kindMenuLabel(v); }
        });
        final EditText fX = numField(form, "X", b[1]);
        final EditText fY = numField(form, "Y", b[2]);
        final EditText fG = numField(form, "Grup AI (0-2)", dg);
        new AlertDialog.Builder(this)
                .setTitle((AowMap.isWall(b[0]) ? "Tembok #" : "Bangunan #") + index + "  " + AowMap.footprint(dk)[0] + "x" + AowMap.footprint(dk)[1])
                .setView(scrolling(form))
                .setPositiveButton("Terapkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int k = fKind.get(), x = num(fX, b[1]), y = num(fY, b[2]), g = num(fG, dg);
                        if (g < 0 || g > 2) { Toast.makeText(EditorActivity.this, "Grup AI harus 0-2", Toast.LENGTH_LONG).show(); return; }
                        boolean moved = k != dk || x != b[1] || y != b[2];
                        if (moved) {
                            String why = m.checkBuilding(k, x, y, index);
                            if (why != null) { Toast.makeText(EditorActivity.this, why, Toast.LENGTH_LONG).show(); return; }
                        }
                        if (!moved && g == dg) return;
                        view.checkpoint();
                        // a UI kind 100..114 is stored as kind 0..14 + the owner-flip flag in the group byte
                        b[0] = AowMap.realKind(k); b[1] = x; b[2] = y;
                        int flip = k == dk ? b[3] & AowMap.OWNER_FLIP : AowMap.isVirtual(k) ? AowMap.OWNER_FLIP : 0;
                        b[3] = g | flip;
                        view.select(index);
                        info.setText(MapView.describeBuilding(b));
                        cekListrik();
                    }
                })
                .setNeutralButton("Hapus", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        view.checkpoint();
                        m.buildings.remove(index);
                        view.select(-1);
                        updateTitle();
                        cekListrik();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ------------------------------------------------------------------ AI zone dialogs

    private static String zoneLabel(int i, int[] z) {
        return "#" + (i + 1) + "  Set " + z[0] + "  Grup " + z[1] + "  x=" + z[2] + " y=" + z[3] + "  " + z[4] + "x" + z[5];
    }

    @Override
    public void onZoneCell(final int x, final int y) {
        final AowMap m = entry.map;
        if (!m.scriptEditable()) { toast("Data zona AI peta ini tidak dikenali"); return; }
        final List<int[]> zs = m.aiZones();
        final ArrayList<Integer> here = new ArrayList<Integer>();
        for (int i = 0; i < zs.size(); i++) {
            int[] z = zs.get(i);
            if (x >= z[2] && x < z[2] + z[4] && y >= z[3] && y < z[3] + z[5]) here.add(i);
        }
        final int[] fresh = new int[]{0, 0, x, y, Math.min(8, m.width - x), Math.min(8, m.height - y)};
        if (here.isEmpty()) { view.selectZone(-1); zoneDialog(-1, fresh); return; }
        CharSequence[] items = new CharSequence[here.size() + 1];
        for (int k = 0; k < here.size(); k++) items[k] = zoneLabel(here.get(k), zs.get(here.get(k)));
        items[here.size()] = "+ Zona baru di x=" + x + " y=" + y;
        new AlertDialog.Builder(this)
                .setTitle("Zona AI di x=" + x + " y=" + y)
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which >= here.size()) { view.selectZone(-1); zoneDialog(-1, fresh); return; }
                        int i = here.get(which);
                        view.selectZone(i);
                        zoneDialog(i, zs.get(i));
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Add (index < 0) or edit zone {set, group, x, y, w, h}; Hapus removes it. */
    private void zoneDialog(final int index, final int[] z0) {
        final AowMap m = entry.map;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        TextView hint = new TextView(this);
        hint.setText("Zona = area tempat AI memilih sel acak untuk menaruh bangunan baru atau pengganti. Tiap grup AI punya dua set zona "
                + "(set dipilih menurut kategori bangunan); peta bawaan umumnya memakai satu persegi di set 0 dan 1-3 persegi di set 1. "
                + "Maks " + AowMap.MAX_ZONES_PER_LIST + " zona per set dan grup; zona harus di dalam peta (" + m.width + "x" + m.height + ").");
        hint.setTextSize(12);
        form.addView(hint);
        final ChoiceField fSet = new ChoiceField(this, form, "Set (ketuk untuk memilih)", "Pilih Set", z0[0],
                0, 1, false, new ChoiceField.Source() {
            public int[] values() { return new int[]{0, 1}; }
            public String label(int v) { return "Set " + v + (v == 0 ? " (bawaan: satu persegi per grup)" : " (bawaan: 1-3 persegi per grup)"); }
        });
        final ChoiceField fGroup = new ChoiceField(this, form, "Grup AI (ketuk untuk memilih)", "Pilih Grup AI", z0[1],
                0, 2, false, new ChoiceField.Source() {
            public int[] values() { return new int[]{0, 1, 2}; }
            public String label(int v) { return "Grup " + v + (v == 0 ? " (merah)" : v == 1 ? " (kuning)" : " (biru)"); }
        });
        final EditText fX = numField(form, "X", z0[2]);
        final EditText fY = numField(form, "Y", z0[3]);
        final EditText fW = numField(form, "Lebar", z0[4]);
        final EditText fH = numField(form, "Tinggi", z0[5]);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(index < 0 ? "Zona AI baru" : "Zona AI " + zoneLabel(index, z0).split("  ")[0])
                .setView(scrolling(form))
                .setPositiveButton("Terapkan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int[] nz = new int[]{fSet.get(), fGroup.get(), num(fX, z0[2]), num(fY, z0[3]), num(fW, z0[4]), num(fH, z0[5])};
                        List<int[]> zs = m.aiZones();
                        if (index >= 0 && index < zs.size()) zs.set(index, nz); else zs.add(nz);
                        view.checkpoint();
                        String err = m.setAiZones(zs);
                        if (err != null) { view.discardCheckpoint(); toast(err); return; }
                        view.reload();
                        List<int[]> now = m.aiZones();
                        int sel = -1;
                        for (int i = 0; i < now.size(); i++) if (java.util.Arrays.equals(now.get(i), nz)) sel = i;
                        view.selectZone(sel);
                        refreshToolLabels();
                        info.setText(sel >= 0 ? "Zona " + zoneLabel(sel, nz) : "Zona disimpan.");
                    }
                })
                .setNegativeButton("Batal", null);
        if (index >= 0) {
            b.setNeutralButton("Hapus", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    List<int[]> zs = m.aiZones();
                    if (index >= zs.size()) return;
                    zs.remove(index);
                    view.checkpoint();
                    String err = m.setAiZones(zs);
                    if (err != null) { view.discardCheckpoint(); toast(err); return; }
                    view.reload();
                    view.selectZone(-1);
                    refreshToolLabels();
                    info.setText("Zona #" + (index + 1) + " dihapus (" + zs.size() + " zona tersisa).");
                }
            });
        }
        Ui.big(this, b.create());
    }

    /** True when the map (or its name) differs from what the editor opened with, or from the last saved file in direct mode. */
    private boolean hasUnsavedEdits() {
        try {
            if (direct) {
                return savedSnapshot != null && !java.util.Arrays.equals(savedSnapshot, entry.map.toBytes());
            }
            if (Session.snapEntry != entry || Session.snapMap == null) return false;
            if (Session.snapName != null && !Session.snapName.equals(entry.name)) return true;
            return !java.util.Arrays.equals(Session.snapMap.toBytes(), entry.map.toBytes());
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /** Forgets the opening snapshot and closes the editor. */
    private void closeEditor() {
        if (Session.snapEntry == entry) {
            Session.snapEntry = null;
            Session.snapMap = null;
            Session.snapName = null;
        }
        finish();
    }

    /** Throws away every edit made in this editor session (restores the map and name from the opening snapshot). */
    private void discardEdits() {
        if (Session.snapEntry == entry && Session.snapMap != null) {
            entry.map.restoreFrom(Session.snapMap);
            if (Session.snapName != null) entry.name = Session.snapName;
        }
    }

    /** Back: misi Custom Campaign langsung disimpan ke game (tanpa tanya); selain itu sama dengan Back sistem. */
    private void done() {
        if (ccIdx >= 0) {
            if (hasUnsavedEdits()) {
                String err = saveNow();
                if (err != null) { notSaved(err, new Runnable() { public void run() { closeEditor(); } }); return; }
            }
            closeEditor();
            return;
        }
        leave();
    }

    /** Keluar editor: bila ada perubahan, tanya dulu. Simpan yang ditolak tidak menutup editor diam-diam. */
    private void leave() {
        if (!hasUnsavedEdits()) { closeEditor(); return; }
        String what = ccIdx >= 0 ? "Peta Misi " + (ccIdx + 1) + " sudah diubah. Simpan di editor?"
                : "Map ini sudah diubah. Simpan di editor? Baru berlaku di game sesudah Terapkan ke game.";
        new AlertDialog.Builder(this).setTitle("Simpan perubahan?")
                .setMessage(what)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String err = saveNow();
                        if (err != null) notSaved(err, new Runnable() { public void run() { closeEditor(); } });
                        else closeEditor();
                    }
                })
                .setNegativeButton("Buang", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { discardEdits(); closeEditor(); }
                })
                .setNeutralButton("Batal", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        if (pickDialog != null) { cancelPick(); return; }
        leave();
    }

    private void rename() {
        final EditText et = new EditText(this);
        et.setText(entry.name);
        new AlertDialog.Builder(this)
                .setTitle("Nama map (maks 24, ASCII)")
                .setView(et)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        StringBuilder sb = new StringBuilder();
                        String s = et.getText().toString();
                        for (int i = 0; i < s.length() && sb.length() < 24; i++) {
                            char c = s.charAt(i);
                            sb.append(c >= 32 && c < 127 ? c : '?');
                        }
                        if (sb.toString().trim().length() > 0) entry.name = sb.toString().trim();
                        updateTitle();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public void onPick(int t) {
        tile = t;
        setMode(MapView.PAINT);
    }

    @Override
    public void onInfo(String text) {
        info.setText(text);
        updateTitle();
        refreshToolLabels();
    }
}
