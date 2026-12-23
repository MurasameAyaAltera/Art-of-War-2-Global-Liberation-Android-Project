package com.aowmod.gl.android;

import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.microedition.lcdui.Canvas;

/**
 * Lapisan gesture sentuh. Semua gesture diterjemahkan jadi aksi yang sudah dikenal game:
 * pindah kursor (set e.as/e.at), tombol OK, tombol angka 1/3/7/9, softkey, dan geser kamera.
 *
 * Konteks (dibaca dari state game):
 *  - PETA     : a.eQ==1 dan e.aL==-1
 *  - POPUP    : a.eQ==1 dan e.aL!=-1 (menu bangunan 135-137, menu perintah 145, dialog, dll)
 *  - PETA BESAR: a.eQ==2 (diteruskan ke kode sentuh bawaan game)
 *  - LAINNYA  : menu utama dsb (swipe = panah, tap = OK)
 */
final class Touch {
    static final int KEY_DOWN = 0, KEY_UP = 1;
    private static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5, SOFT_L = -6, SOFT_R = -7;
    private static final int K0 = 48, K1 = 49, K3 = 51, K7 = 55, K9 = 57;

    // ---- konstanta yang bisa disetel ----
    private static final int LONG_PRESS_MS = 380;
    private static final int SLOP = 6;                 // piksel game: batas tap vs geser
    private static final int MINI_W = Math.round(52 * javax.microedition.lcdui.Bridge.HUD_TOP_ZOOM), MINI_H = Math.round(54 * javax.microedition.lcdui.Bridge.HUD_TOP_ZOOM);   // minimap kiri atas (koordinat game): tap = buka Peta Besar (hanya Soft L)
    // area HUD bawah (softkey + slot 1/3/7/9). Di peta: 15 px di atas dasar viewport (= 305 pada layar 320 px asli).
    // Di layar non-peta (menu, pause, info, peta besar) koordinat tetap 240x320 -> 305.
    static int hudY(boolean map) { return javax.microedition.lcdui.Bridge.viewH - (map && javax.microedition.lcdui.Bridge.hudNew ? 25 : 15); }   // HUD baru: kotak setinggi 25 px game
    /** true = layar peta (eQ==1) atau belum diketahui (perilaku lama). false = layar non-peta yang digambar 240x320 di tengah. */
    private volatile boolean mapNow = true;
    boolean isMapView() { return mapNow; }
    /** Layar yang digambar selebar viewport: peta, Peta Besar, serta layar menu berlatar dunia (Pause, submenu, dialog, Info Bangunan: eQ=0 dan e.dm=false). */
    boolean isFullWidth() {
        if (javax.microedition.lcdui.Bridge.loadingScr) {   // layar loading (/l2): selebar viewport sampai layar globe (menu) pertama muncul
            if (globeScreen()) javax.microedition.lcdui.Bridge.loadingScr = false; else return true;
        }
        return mapNow || bigMapScreen() || worldScreen();
    }
    /** HUD atas (diperbesar) tampil di peta, layar berlatar dunia (Pause dll.) dan Peta Besar; di dua yang terakhir lapisan HUD frame peta terakhir dipakai ulang. */
    /** Pause/Info (dunia di belakang) atau Peta Besar: GameView ikut menghaluskan dunia bila VIEW SMOOTH. */
    boolean worldOrBigMap() { return !javax.microedition.lcdui.Bridge.loadingScr && (worldScreen() || bigMapScreen()); }
    boolean hudTopVisible() { return !javax.microedition.lcdui.Bridge.loadingScr && (mapNow || worldScreen() || bigMapScreen()); }
    /** Popup boleh diperbesar di layar ini (sesudah paint). */
    boolean popupVisible() { return !javax.microedition.lcdui.Bridge.loadingScr && (mapNow || worldScreen()); }
    /** Diisi GameView: popup di layar sedang diperbesar 135% (sentuhan menu bangunan dipetakan balik). */
    volatile boolean popupZoomed;
    private int unzoom(int v, int mid) { return popupZoomed ? Math.round(mid + (v - mid) / javax.microedition.lcdui.Bridge.POPUP_ZOOM) : v; }
    private boolean bigMapScreen() { Object a = canvasObj; return ready && a != null && eq(a) == 2; }
    private boolean worldScreen() { Object a = canvasObj; return ready && a != null && eq(a) == 0 && globeBg(a) == 0; }
    private static final int MENU_L = 40, MENU_W = 160, MENU_H = 135; // kotak menu bangunan (digambar di tengah viewport: top = 94 + midY - 160)
    private static int menuT() { return 94 + javax.microedition.lcdui.Bridge.midY - 160; }
    /** Pergeseran horizontal popup (piksel game) di viewport lebar: popup digambar di x tengah = Bridge.midX (tools/PopupXPatch); 0 pada lebar 240. */
    private static int menuDX() { return javax.microedition.lcdui.Bridge.midX - 120; }
    // menu perintah 1/3/7/9 ditampilkan di tepi kanan (koordinat game), tersusun dari atas ke bawah
    // ikon baru (35x21, aset PNG) digambar 1:1 di tepi kanan; area sentuh tiap tombol lebih tinggi (HIT_H) daripada ikonnya
    private static final int CMD_X = 203, CMD_Y0 = 60, CMD_W = 35, CMD_H = 21, CMD_STEP = 35, HIT_H = 31, HIT_X = 195;
    private static final int SRC_W = 27, SRC_H = 22;     // ukuran tombol asli di bitmap game (hanya untuk cek menu asli sudah hilang)
    // e.eO: 0 = ada unit terpilih yang bisa masuk Siege Mode (tampilkan "Siege Mode"); 1 = semua sudah siege (tampilkan "Cancel Siege Mode")
    private static final int EO_SHOWS_SIEGE = 0;
    // menu bangunan baru (tombol di tepi kanan): Rally Point (1), Info (0), Destroy (3); ikon 35x21 dari assets
    private static final int BLD_X = 204, BLD_Y0 = 18, BLD_STEP = 24, BLD_HIT_X = 200, BLD_W = 35, BLD_H = 21;
    private static final String[] BLD_ICON_FILES = { "hud/bld_0_info.png", "hud/bld_1_rally.png", "hud/bld_3_destroy.png" };   // indeks: 0=Info, 1=Rally, 2=Destroy
    // tipe bangunan (e.eu[5656 + id]) yang punya tombol: 0 Command Center, 4 Tech Research, 8 Headquarters, 12 Laboratory = Info+Destroy;
    // 2 Infantry Center, 3 Vehicle Factory, 10 Barracks, 11 Factory = Rally+Info+Destroy
    private static final int[] BLD_TYPES_2 = { 0, 4, 8, 12 };
    private static final int[] BLD_TYPES_3 = { 2, 3, 10, 11 };
    // dialog "Demolish this building?": false = tap di badan dialog TIDAK mengonfirmasi (hanya tombol centang/silang HUD), cegah bangunan hancur tak sengaja
    private static final boolean DEMOLISH_TAP_CONFIRMS = false;
    private static final String[] ICON_FILES = { "hud/cmd_1_select.png", "hud/cmd_3_move.png", "hud/cmd_7_siege.png", "hud/cmd_7_cancel.png", "hud/cmd_9_fire.png" };

    private final ConcurrentLinkedQueue<int[]> events;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Field fAG, fDM, fDI, fEQ, fFZ, fGB, fA, fBI, fAL, fAS, fAT, fAU, fAV, fAB, fAC, fEV, fEW, fH;
    private Field fGZ;                              // a.gz: tabel data bangunan; gz[18][tipe]=lebar footprint, gz[19][tipe]=tinggi (clamp kotak mode bangun)
    private java.lang.reflect.Method mU, mV, mW, mX, mR;
    private Field fHI, fHJ, fHG, fHH, fHP;
    private Field fIL, fIM, fIN, fIO;
    private Field fDO, fDP, fBR;
    // ---- menu perintah baru (tombol selalu tampil di kotak kanan; aktif hanya bila ditekan) ----
    // Perintah game dijalankan langsung lewat e.P() (bp 0 = mulai kotak seleksi, 1 = gerak, 2 = siege/batal siege, 3 = tembak misil),
    // semuanya bekerja pada petak kursor (e.as/e.at) -- sama seperti tombol 1/3/7/9 di menu 145 asli, tapi tanpa membuka menu itu.
    private java.lang.reflect.Method mP, mSel;       // e.P()V, e.a(IIII)V (seleksi unit dalam kotak petak x1,y1,x2,y2; sama dipanggil e.L() saat kotak seleksi selesai)
    private Field fBPc, fGC;                         // e.bp, a.gc
    private static final int CMD_NONE = 0, CMD_SELECT = 1, CMD_MOVE = 2, CMD_FIRE = 3;
    /** Perintah yang sudah ditekan dan menunggu sentuhan di dunia (box_active menyala terus sampai perintah selesai / dibatalkan). */
    private volatile int armed = CMD_NONE;
    private boolean armedTouch;                      // sentuhan dunia yang sedang berjalan dimulai saat ada perintah aktif
    private int[] armedStart;                        // petak awal kotak seleksi
    private static final int TWO_MIN_MS = 200;       // kotak 2 jari minimal terlihat selama ini
    private boolean twoActive;                       // kotak seleksi 2 jari sedang tampil
    private int twoX, twoY;                          // posisi jari ke-2
    private long twoTime;
    private Runnable twoPending;                     // seleksi 2 jari yang menunggu TWO_MIN_MS
    private Field fEX;
    private boolean twoDone;                         // seleksi 2 jari sudah dijalankan: sisa sentuhan ini diabaikan
    private long downTime;
    private Field fEU, fAX;                          // e.eu (data objek), e.ax (= -id bangunan yang menunya terbuka)
    private final Bitmap[] bldIcon = new Bitmap[3];
    private boolean bldIconsLoaded;
    /** Tombol Rally (1) baru ditekan: game menunggu titik tujuan (kursor + OK). Tap dunia berikutnya langsung memindahkan Rally Point (1 tap). */
    private volatile boolean rallyAsk;
    private volatile long rallyAskMs;
    private static final long RALLY_ASK_TIMEOUT_MS = 20000;
    private volatile boolean demolishAsk;           // tombol Destroy baru ditekan: dialog konfirmasi (aL 139) sedang ditunggu
    private volatile Object canvasObj;
    private Field fDS;                              // e.dS[y][x]: peta hunian petak (bangunan = -id untuk SELURUH footprint, id 1..100 jar lama, 1..200 jar Tahap 4b)
    private final Bitmap[] cmdIcon = new Bitmap[5];   // 0=1 Select, 1=3 Move, 2=7 Siege, 3=7 Cancel Siege, 4=9 Fire Missile
    private boolean iconsLoaded;
    private volatile boolean cmdSiege = true;
    private Field fEO;
    private Field fBE, fBP, fAH, fAI, fC;           // jumlah unit di menu produksi (percepatan saat tahan)
    private final Paint cmdPaint = new Paint();
    private volatile boolean cmdCaptured;
    private boolean cmdSettled;   // menu asli sudah hilang dari layar: pemeriksaan penuh (oldMenuStillShown) dilewati
    private int cmdCount, stableFrames, lastDo = -1, lastDp = -1;
    private boolean swiped;
    private boolean ready;

    // ---- state sentuhan ----
    private int ctx;                 // 0 peta, 1 popup, 2 peta besar, 3 lainnya
    private int startX, startY, lastX, lastY, anchorX, anchorY;
    private boolean moved, longPressed, boxMode, hudTouch, bigMap, miniTouch, bigHud, bigNew, pauseNew;
    private int bigSlot = -1;   // tombol HUD baru di Peta Besar: 1 minus, 2 plus, 4 confirm, 5 cancel, -1 lain
    private boolean hudNewMode;   // sentuhan ini dimulai di mode peta dengan HUD baru (area sentuh = kotak HudOverlay)
    private boolean hudWide;      // sentuhan ini dimulai di mode peta layout 4+4 (4 kotak grup kiri, 4 kotak menu kanan; HudGeom.hit4)
    private int hudSlot = -1;     // 0..3 = kotak 1/3/7/9, 4 = soft kiri, 5 = soft kanan, -1 = bukan tombol (jalur/pojok HUD)
    private boolean holdActive, pendingConfirm;
    private boolean slotHeld;     // tahan di kotak slot 1/3/7/9 sudah menaruh unit terseleksi ke slot (tap saat lepas dibatalkan)
    private int accX, accY;
    private int pressId;
    private int edgeX, edgeY;        // tombol arah yang ditekan berulang saat jari di tepi layar (mode kotak seleksi)
    private boolean edgeOn;
    private static final int EDGE_L = 24, EDGE_M = 24, EDGE_T = 44, EDGE_MS = 100;   // EDGE_M = lebar zona tepi kanan (kanan = viewW - EDGE_M; 216 pada lebar 240)

    private final Runnable edgeTick = new Runnable() {
        public void run() {
            synchronized (Touch.this) {
                if (!boxMode || (edgeX == 0 && edgeY == 0)) { edgeOn = false; return; }
                if (edgeX != 0) key(edgeX);
                if (edgeY != 0) key(edgeY);
            }
            ui.postDelayed(this, EDGE_MS);
        }
    };

    /** Mode kotak seleksi: jari di tepi layar menekan tombol arah berulang, jadi game menggeser kamera dan kotak membesar ke layar sebelah. */
    private void updateEdge(int x, int y) {
        edgeX = x < EDGE_L ? LEFT : x > javax.microedition.lcdui.Bridge.viewW - EDGE_M ? RIGHT : 0;
        edgeY = y < EDGE_T ? UP : y >= javax.microedition.lcdui.Bridge.viewH - 40 ? DOWN : 0;   // = 280 pada 320 px
        if ((edgeX != 0 || edgeY != 0) && !edgeOn) { edgeOn = true; ui.postDelayed(edgeTick, EDGE_MS); }
    }

    Touch(ConcurrentLinkedQueue<int[]> events) { this.events = events; }

    // ---------------- refleksi ----------------
    private static Field field(Class<?> c, String n) throws Exception {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    private static java.lang.reflect.Method meth(Class<?> c, String n) throws Exception {
        java.lang.reflect.Method m = c.getDeclaredMethod(n);
        m.setAccessible(true);
        return m;
    }

    private void init(Object a) {
        canvasObj = a;
        if (ready) return;
        try {
            Class<?> ac = a.getClass();
            fEQ = field(ac, "eQ");
            fFZ = field(ac, "fZ");
            fGB = field(ac, "gb");
            fBI = field(ac, "bi");
            fA = field(ac, "A");
            Class<?> ec = fA.getType();
            fAL = field(ec, "aL");
            fDI = field(ec, "di");
            try { fDM = field(ec, "dm"); } catch (Throwable t) { fDM = null; Host.log("field e.dm tidak ada: kembali ke pembeda inMission"); }
            fAS = field(ec, "as");
            fAT = field(ec, "at");
            fAU = field(ec, "au");
            try { fAG = field(ec, "aG"); } catch (Throwable t) { fAG = null; Host.log("field e.aG tidak ada: mode bangun tidak dikenali"); }
            try { fGZ = field(ac, "gz"); } catch (Throwable t) { fGZ = null; Host.log("field a.gz tidak ada: kotak bangun tidak dijepit ke tepi peta dari sentuh"); }
            fAV = field(ec, "av");
            fAB = field(ec, "aB");
            fAC = field(ec, "aC");
            fEV = field(ec, "ev");
            fEW = field(ec, "ew"); fEX = field(ec, "ex");
            mU = meth(ec, "u"); mV = meth(ec, "v"); mW = meth(ec, "w"); mX = meth(ec, "x"); mR = meth(ec, "R");
            fH = field(ec, "i");
            Class<?> hc = fH.getType();
            fHI = field(hc, "i");
            fHJ = field(hc, "j");
            fHG = field(hc, "g");
            fHH = field(hc, "h");
            fHP = field(hc, "p");
            fDO = field(ec, "do"); fDP = field(ec, "dp"); fBR = field(ec, "br"); fEO = field(ec, "eO");
            try {
                mP = meth(ec, "P"); fBPc = field(ec, "bp");
                mSel = ec.getDeclaredMethod("a", int.class, int.class, int.class, int.class); mSel.setAccessible(true);
                try { fGC = field(ac, "gc"); } catch (Throwable t2) { fGC = null; }
            } catch (Throwable t) { mP = null; mSel = null; Host.log("menu perintah baru: e.P()/e.a(IIII) tidak ada -> pakai cara lama (tahan)"); }
            fDS = field(ec, "dS");
            fEU = field(ec, "eu"); fAX = field(ec, "ax");
            fIL = field(ec, "il");
            fIM = field(ec, "im");
            fIN = field(ec, "in");
            fIO = field(ec, "io");
            try { fBE = field(ec, "bE"); fBP = field(ec, "bp"); fAH = field(ec, "ah"); fAI = field(ec, "ai"); fC = field(ec, "C"); }
            catch (Throwable t) { fBE = null; Host.log("field jumlah unit tidak ada: tahan atas/bawah tanpa percepatan"); }
            ready = true;
        } catch (Throwable t) {
            Host.reportError("touch-init", t);
        }
    }

    private Object e(Object a) throws Exception { return fA.get(a); }
    private int eq(Object a) { try { return fEQ.getByte(a); } catch (Throwable t) { return -1; } }
    /** e.dm: true bila e.f() menggambar latar GLOBE (menu utama, kartu misi, peta/cerita); false bila dunia game ada di belakang (Pause, Info Bangunan, dialog dalam misi). -1 = tidak terbaca. */
    private int globeBg(Object a) { try { return fDM != null && fDM.getBoolean(e(a)) ? 1 : (fDM != null ? 0 : -1); } catch (Throwable t) { return -1; } }
    /** true bila layar eQ==0 saat ini berlatar globe (menu utama / kartu misi): baris paling bawah bitmap game tidak dicat ulang di layar ini. */
    boolean globeScreen() { Object a = canvasObj; return ready && a != null && eq(a) == 0 && globeBg(a) == 1; }
    private int di(Object a) { try { return fDI.getInt(e(a)); } catch (Throwable t) { return -1; } }
    /** true sejak frame peta (eQ==1) terakhir sampai menu utama (eQ==0, e.di==0) terlihat lagi. aL TIDAK reset saat kembali ke menu utama, jadi dilacak dari urutan layar. */
    private volatile boolean inMission;
    private int menuSeen;
    private int al(Object a) { try { return fAL.getShort(e(a)); } catch (Throwable t) { return -1; } }

    final HudOverlay hud = new HudOverlay();

    /**
     * Daftar seleksi/grup e.ev: byte[5][51] pada jar lama, short[5][51] sesudah BAGIAN 86 (ShortIds).
     * Disalin ke int[][] supaya source ini cocok dengan kedua jar. Id dibaca dengan & 0xFF (maksimum 200).
     */
    private int[][] sel(Object e) throws IllegalAccessException {
        Object[] rows = (Object[]) fEV.get(e);
        int[][] r = new int[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            r[i] = new int[java.lang.reflect.Array.getLength(rows[i])];
            for (int j = 0; j < r[i].length; j++) r[i][j] = java.lang.reflect.Array.getInt(rows[i], j);
        }
        return r;
    }

    /** Sel tabel entitas e.eu (72 kolom). Stride dihitung dari panjang (101 lama, 201 baru); byte[] maupun short[]. */
    private static int cell(Object eu, int col, int row) {
        return java.lang.reflect.Array.getInt(eu, col * (java.lang.reflect.Array.getLength(eu) / 72) + row);
    }

    /** Jumlah unit grup slot 1/3/7/9 (e.ev[1..4][50]); nol bila tidak terbaca. */
    private int[] hudCounts() {
        try {
            int[][] ev = sel(e(canvasObj));
            int cp = ev[0].length - 1;   // slot hitungan = indeks terakhir (50 pada jar lama, 100 pada jar Tahap 4b)
            return new int[] { ev[1][cp], ev[2][cp], ev[3][cp], ev[4][cp] };
        } catch (Throwable t) { return new int[4]; }
    }

    /**
     * Mode softkey HUD baru: ada popup/menu terbuka (e.aL != -1) atau mode khusus (e.ew != -1)
     * -> kiri = Confirm (kirim OK/FIRE), kanan = Cancel (kirim SOFT_R, menutup menu).
     * Selain itu kiri = Map (SOFT_L = Peta Besar), kanan = Pause (SOFT_R).
     */
    /** Tombol menu bangunan per kotak HUD (0 = kosong). 3 tombol: kotak 0..2; 2 tombol: kotak 1..2 (tengah). Null bila bukan menu bangunan. */
    private int[] buildSlots(Object a) {
        int[] bk = buildButtons(a);
        if (bk == null) return null;
        int[] sl = new int[4];
        int off = bk.length == 2 ? 1 : 0;
        for (int i = 0; i < bk.length; i++) sl[off + i] = bk[i];
        return sl;
    }

    private boolean softConfirmMode(Object a) {
        try { return al(a) != -1 || ew(a) != -1; } catch (Throwable t) { return false; }
    }

    /** Soft kanan = Cancel bila mode konfirmasi ATAU ada unit terseleksi; selain itu Pause. */
    private boolean softCancelMode(Object a) {
        try { return softConfirmMode(a) || selCount(a) > 0 || armed != CMD_NONE || placing(a); } catch (Throwable t) { return false; }
    }

    /**
     * Kotak HUD i (0..3 = grup 1/3/7/9) aktif terus bila unit terseleksi (e.ev[0][0..n-1]) persis sama (sebagai himpunan)
     * dengan isi grup itu (e.ev[i+1][0..n-1], n = ev[..][50]). Tidak aktif bila tidak ada seleksi atau grup kosong.
     */
    /** Kotak yang disorot saat jari turun: kotak bertombol di menu perintah unit (hudSlot < cmdCount) atau menu bangunan (tombol != 0); -1 selain itu. */
    private int pressSlot() {
        try {
            if (hudWide) {                                          // layout 4+4: hanya kotak menu kanan (6..9) yang beranimasi
                if (hudSlot < HudGeom.RIGHT0) return -1;
                int j = hudSlot - HudGeom.RIGHT0;
                if (cmdCaptured) return j < cmdCount ? hudSlot : -1;
                int[] bk4 = canvasObj == null ? null : buildSlots(canvasObj);
                if (bk4 != null) return bk4[j] != 0 ? hudSlot : -1;
                if (canvasObj != null && cmdMenuShown(canvasObj)) return cmdKeys(canvasObj)[j] != 0 ? hudSlot : -1;
                return -1;
            }
            if (hudSlot < 0 || hudSlot >= 4) return -1;
            if (cmdCaptured) return hudSlot < cmdCount ? hudSlot : -1;
            int[] bk = canvasObj == null ? null : buildSlots(canvasObj);
            if (bk != null) return bk[hudSlot] != 0 ? hudSlot : -1;
        } catch (Throwable t) { }
        return -1;
    }

    private boolean[] groupActive() {
        boolean[] r = new boolean[4];
        try {
            int[][] ev = sel(e(canvasObj));
            int cp = ev[0].length - 1;
            int n = ev[0][cp];
            if (n <= 0 || n > cp) return r;
            boolean[] sel = new boolean[256];
            for (int j = 0; j < n; j++) sel[ev[0][j] & 0xFF] = true;
            for (int g = 0; g < 4; g++) {
                if (ev[g + 1][cp] != n) continue;
                boolean[] seen = new boolean[256];
                int ok = 0;
                for (int j = 0; j < n; j++) {
                    int u = ev[g + 1][j] & 0xFF;
                    if (!sel[u]) { ok = -1; break; }
                    if (!seen[u]) { seen[u] = true; ok++; }
                }
                r[g] = ok == n || (ok > 0 && ok == countTrue(sel));
            }
        } catch (Throwable t) { }
        return r;
    }

    private static int countTrue(boolean[] b) { int c = 0; for (boolean x : b) if (x) c++; return c; }

    private int selCount(Object a) {
        try {
            int[][] ev = sel(e(a));
            return ev[0][ev[0].length - 1];
        } catch (Throwable t) { return 0; }
    }

    private int[] cursorTile(Object a) {
        try {
            Object e = e(a);
            return new int[] { fAS.getByte(e), fAT.getByte(e) };
        } catch (Throwable t) { return new int[] { -1, -1 }; }
    }

    private static int floorDiv(int a, int b) {
        int d = a / b;
        return (a % b != 0 && ((a < 0) != (b < 0))) ? d - 1 : d;
    }

    private int[] tileAt(Object a, int x, int y) {
        try {
            Object e = e(a), h = fH.get(e);
            int yy = Math.max(15, Math.min(javax.microedition.lcdui.Bridge.viewH - 16, y));   // batas bawah ikut tinggi viewport (= 304 pada 320 px)
            int tx, ty;
            if (pan.active) {                        // kamera sedang di antara dua petak: gambar bergeser sebesar Q/R
                tx = floorDiv(x - pan.curQ, 30) + fHI.getByte(h);
                ty = floorDiv(yy - pan.curR, 20) + fHJ.getByte(h);
            } else {
                tx = (x + fAB.getInt(e)) / 30 + fHI.getByte(h);
                ty = (yy + fAC.getInt(e)) / 20 + fHJ.getByte(h);
            }
            tx = Math.max(0, Math.min(fHG.getByte(h) - 1, tx));
            ty = Math.max(0, Math.min(fHH.getByte(h) - 1, ty));
            return new int[] { tx, ty };
        } catch (Throwable t) { return new int[] { -1, -1 }; }
    }

    /**
     * Mode bangun: jepit jangkar kotak (pojok kiri atas) supaya SELURUH footprint di dalam peta:
     * x ke [0, lebarPeta-gz[18][aG]], y ke [0, tinggiPeta-gz[19][aG]]. Kotak berhenti mepet tepi
     * kanan/bawah, tidak menembus keluar (permintaan user; cermin zr.clamp di jar yang menjaga
     * semua jalur sebelum kotak digambar). Di luar mode bangun petak tidak diubah: kursor normal
     * tetap bisa ke petak tepi terakhir. Mengembalikan array baru bila dijepit.
     */
    private int[] clampBoxTile(Object a, int[] t) {
        try {
            if (t[0] < 0 || fAG == null || fGZ == null || !placing(a)) return t;
            Object e = e(a), h = fH.get(e);
            byte[][] gz = (byte[][]) fGZ.get(a);
            int type = fAG.getByte(e);
            int mx = Math.max(0, fHG.getByte(h) - gz[18][type]);
            int my = Math.max(0, fHH.getByte(h) - gz[19][type]);
            int x = Math.max(0, Math.min(mx, t[0]));
            int y = Math.max(0, Math.min(my, t[1]));
            return x == t[0] && y == t[1] ? t : new int[] { x, y };
        } catch (Throwable ex) { return t; }
    }

    private void moveCursor(Object a, int x, int y) { setCursorTile(a, tileAt(a, x, y)); }

    private void setCursorTile(Object a, int[] t) {
        try {
            if (t[0] < 0) return;
            t = clampBoxTile(a, t);                   // mode bangun: kotak tidak menembus tepi peta
            Object e = e(a);
            fAS.setByte(e, (byte) t[0]); fAT.setByte(e, (byte) t[1]);
            fAU.setByte(e, (byte) t[0]); fAV.setByte(e, (byte) t[1]);
        } catch (Throwable t2) { Host.reportError("touch-cursor", t2); }
    }

    // ---------------- geser kamera ----------------
    // Pan per piksel ada di PanCam (berjalan di thread game, sinkron dengan frame). Di sini hanya meneruskan gerak jari.
    private final PanCam pan = new PanCam();
    private double lastFX, lastFY;           // posisi jari terakhir (piksel game, pecahan)
    private int[] flingTile;                 // sentuhan ini menghentikan luncuran kamera: petak di bawah jari SAAT menyentuh (kamera masih bergerak); tap dihitung ke petak ini

    /** Dipanggil thread render sebelum game melakukan paint (lihat PanCam.beforePaint). */
    void beforePaint(Object a) {
        int q = eq(a);
        mapNow = q == 1 || q < 0;          // eQ==1 = peta (termasuk popup); -1 = tidak terbaca -> anggap peta
        if (ready && fDI != null) {
            if (q == 1) { inMission = true; menuSeen = 0; }
            else if (q == 0 && di(a) == 0) { if (++menuSeen >= 2 && inMission) { inMission = false; Host.log("misi selesai: menu utama terlihat (di=0), HUD menu tanpa frame/kotak"); } }
            else menuSeen = 0;
        }
        pan.beforePaint(a);
    }

    /** Hook per frame dan pengisi waktu tidur game (dipasang oleh GameView). */
    Runnable frameHook() { return pan.frameHook; }
    javax.microedition.lcdui.Bridge.Idle idle() { return pan.idle; }
    boolean camMoving() { return pan.camMoving(); }

    /** Mode bangun: e.aG = jenis bangunan yang sedang ditempatkan (-1 bila tidak). Dipakai game (zm.zone/preview) dan e.y: SOFT_R saat aG >= 0 membatalkan penempatan. */
    private boolean placing(Object a) { try { return fAG != null && fAG.getByte(e(a)) >= 0; } catch (Throwable t) { return false; } }
    private int ew(Object a) { try { return fEW.getByte(e(a)); } catch (Throwable t) { return -1; } }
    private int gb(Object a) { try { return fGB.getInt(a); } catch (Throwable t) { return 0; } }
    private int fz(Object a) { try { return fFZ.getByte(a); } catch (Throwable t) { return -1; } }

    private void setEdgeZones(Object a) {
        try {
            Object e = e(a);
            fIL.setInt(e, 12); fIM.setInt(e, 32); fIN.setInt(e, 228); fIO.setInt(e, javax.microedition.lcdui.Bridge.viewH - 30);   // tepi bawah zona geser = 30 px di atas dasar viewport
        } catch (Throwable ignored) { }
    }

    // ---------------- tombol ----------------
    private void key(final int code, long delay) {
        ui.postDelayed(new Runnable() {
            public void run() {
                events.add(new int[] { KEY_DOWN, code, 0 });
                ui.postDelayed(new Runnable() { public void run() { events.add(new int[] { KEY_UP, code, 0 }); } }, 90);
            }
        }, delay);
    }

    private void key(int code) { key(code, 0); }

    /** Tahan OK seperti tombol fisik: game baru menganggap "tahan" setelah ~4 frame (a.gb == 4). Lepas begitu sudah terbaca. */
    private void holdFire(final Object a) {
        holdActive = true;
        events.add(new int[] { KEY_DOWN, FIRE, 0 });
        final long t0 = System.currentTimeMillis();
        ui.postDelayed(new Runnable() {
            public void run() {
                long dt = System.currentTimeMillis() - t0;
                boolean done = gb(a) >= 6 || (dt > 150 && fz(a) == -1) || dt > 1500;
                if (!done) { ui.postDelayed(this, 25); return; }
                events.add(new int[] { KEY_UP, FIRE, 0 });
                holdActive = false;
                synchronized (Touch.this) {
                    if (pendingConfirm) { pendingConfirm = false; key(FIRE, 140); }
                }
            }
        }, 25);
    }

    // ---------------- gesture ----------------
    /** Return true bila event sudah ditangani (jangan diteruskan ke kode sentuh bawaan game). */
    synchronized boolean handle(Canvas c, int type, int x, int y, int fx16, int fy16) {
        init(c);
        if (type >= 5) {                                  // jari ke-2 (dikirim GameView): 5 turun, 6 geser, 7 angkat
            if (ready) {
                if (type == 5) twoFinger(c, x, y);
                else if (type == 6 && twoActive) { twoX = x; twoY = y; twoBox(c); }
                else if (type == 7) finishTwo(c);
            }
            return true;
        }
        if (!ready) return false;
        final Object a = c;
        boolean down = type == 2, drag = type == 3, up = type == 4;
        final double fx = fx16 / 16.0, fy = fy16 / 16.0;

        if (down) {
            stopRepeat();
            pressId++;
            startX = lastX = anchorX = x; startY = lastY = anchorY = y;
            accX = accY = 0;
            edgeX = edgeY = 0;
            lastFX = fx; lastFY = fy;
            flingTile = pan.flinging ? tileAt(a, x, y) : null;   // menyentuh kamera yang sedang meluncur = menghentikannya DAN tetap tap (ke petak di bawah jari saat ini)
            pan.touchDown();
            moved = false; longPressed = false; boxMode = false; swiped = false; slotHeld = false;
            if (twoPending != null) twoPending.run();    // selesaikan dulu seleksi 2 jari sebelumnya
            armedTouch = false; twoActive = false; twoDone = false; downTime = System.currentTimeMillis();
            int q = eq(a);
            hudGW = q == 1 || q == 2 || worldScreen() ? javax.microedition.lcdui.Bridge.viewW : 240;   // landscape: peta, Peta Besar & Pause selebar viewport, layar lain 240 di tengah
            // q==0 dipakai bersama oleh Pause SUNGGUHAN (dalam misi) dan menu utama/menu lain di luar misi (CAMPAIGN,
            // CUSTOM GAME, OPTIONS dari menu utama, Sound On?, dsb). Bagian 23 memakai al(a)==-1 untuk membedakan
            // keduanya, TAPI al(a) (dan semua field lain yang terbaca lewat refleksi: hi/hj, cur/tgt, identitas objek e/h)
            // TIDAK kembali ke nilai awal setelah kembali ke menu utama dari sebuah misi (diverifikasi lewat sim:
            // al(a) tetap -1 selamanya setelah misi pertama) -- jadi tidak ada cara andal membedakan "Pause sungguhan"
            // dari "menu utama setelah main" lewat field apa pun. Bagian 24: SAMAKAN saja perlakuannya untuk semua
            // q==0 (lihat drawOverlay: showBoxes=false di sana juga), jadi pauseNew tidak lagi bergantung ke al(a).
            pauseNew = q == 0 && javax.microedition.lcdui.Bridge.hudNew && javax.microedition.lcdui.Bridge.pauseHud;
            hudNewMode = (q == 1 || pauseNew) && javax.microedition.lcdui.Bridge.hudNew;
            hudWide = javax.microedition.lcdui.Bridge.hudNew && (q == 1 || q == 2 || pauseNew) && HudGeom.wide4(hudGW);   // layout 4+4: peta, Peta Besar, Pause (hanya bila viewport lebar; layar 240 di-letterbox tetap layout lama)
            hudSlot = hudNewMode ? hudHit(x, y) : -1;
            hudTouch = hudNewMode ? hudStrip(x, y) : y >= hudY(mapNow);
            if (q == 1 && hudNewMode && hudSlot < 0 && placing(a)) hudTouch = false;   // mode bangun: jalur HUD yang BUKAN tombol (celah antar kotak, tepi) diteruskan ke dunia, agar petak di bawah/samping HUD bisa digeser dan disentuh
            hud.pressed = q == 1 ? pressSlot() : -1;   // animasi tap (box_active) hanya untuk kotak MENU: perintah unit & menu bangunan; kotak grup 1/3/7/9 tanpa animasi tap (hanya aktif terus, lihat groupActive)
            if (hud.pressed >= 0) javax.microedition.lcdui.Bridge.requestOverlay();
            bigMap = q == 2;
            if (q == 2) ctx = 2;
            else if (q == 1) ctx = al(a) == -1 ? 0 : 1;
            else ctx = 3;
            if (ctx != 1) demolishAsk = false;
            // Peta Besar: sentuhan di bar HUD bawah ditangani di sini. Kode sentuh bawaan (e.g) membaca e.iu yang tidak pernah diisi (NPE).
            bigNew = ctx == 2 && javax.microedition.lcdui.Bridge.hudNew;
            bigSlot = bigNew ? hudHit(x, y) : -1;
            // Seluruh jalur bawah ditahan, termasuk celah tengah HUD di layar lebar: e.g() menganggap y >= softY && x >= 225 = tombol silang
            // (Peta Besar tertutup) dan sisanya membaca e.iu yang kosong (NPE).
            bigHud = ctx == 2 && ((bigNew && hudStrip(x, y)) || y >= javax.microedition.lcdui.Bridge.viewH - 24);
            if (bigHud) return true;
            if (ctx == 2) { setEdgeZones(a); return false; }
            if (ctx == 1) Host.log("sentuh: popup aL=" + al(a));
            miniTouch = ctx == 0 && x < MINI_W && y < MINI_H;   // minimap hanya aktif di layar peta (bukan popup/menu lain)
            if (miniTouch) return true;                          // tanpa kursor, tanpa tahan/kotak seleksi, tanpa geser kamera
            if (ctx == 1 && !hudTouch && al(a) == 135) scheduleRepeat(a, x, y);   // menu produksi unit: tahan atas/bawah = jumlah naik/turun cepat
            if (ctx == 0 && hudTouch) scheduleSlotHold(a, x);
            if (ctx == 0 && !hudTouch) {
                if (ew(a) != -1) boxMode = true;       // kotak seleksi sedang terbuka di game
                else if (hudWide && mP != null) beginArmed(a, x, y);   // menu perintah baru: tap tahan tidak melakukan apa-apa; perintah hanya lewat tombol kotak kanan
                else scheduleLongPress(a);
            }
            return true;
        }
        if (ctx == 2) {
            if (bigHud) {                              // drag/lepas ikut ditelan; tombol jalan saat jari diangkat di tempat
                if (up && Math.abs(x - startX) <= 2 * SLOP && Math.abs(y - startY) <= 2 * SLOP) { if (bigNew) bigHudNewTap(); else bigHudTap(startX); }
                return true;
            }
            if (up) {                                  // lepas: bebaskan tombol arah/OK yang ditanam kode sentuh bawaan
                ui.postDelayed(new Runnable() {
                    public void run() { try { fFZ.setByte(a, (byte) -1); } catch (Throwable ignored) { } }
                }, 140);
            }
            return false;
        }

        if (drag) {
            if (twoActive) { lastX = x; lastY = y; twoBox(a); return true; }
            if (twoDone) return true;
            if (!moved && Math.abs(x - startX) <= SLOP && Math.abs(y - startY) <= SLOP) return true;
            if (!moved) pressId++;                     // mulai geser: batalkan timer tahan
            moved = true;
            if (hud.pressed != -1) { hud.pressed = -1; javax.microedition.lcdui.Bridge.requestOverlay(); }
            if (hudTouch || miniTouch) return true;
            if (ctx == 0) {
                if (boxMode) { moveCursor(a, x, y); refreshBox(a); updateEdge(x, y); }
                else if (!longPressed) pan.move(fx - lastFX, fy - lastFY);
            } else if (ctx == 1 && al(a) != 145 && !isBuildMenu(al(a))) {
                swipeAsArrow(x, y, 8, 12);
            } else if (ctx == 3) {
                swipeAsArrow(x, y, 14, 24);
            }
            lastX = x; lastY = y; lastFX = fx; lastFY = fy;
            return true;
        }

        if (up) {
            pressId++;                                 // batalkan timer tahan yang belum jalan
            if (hud.pressed != -1) { hud.pressed = -1; javax.microedition.lcdui.Bridge.requestOverlay(); }
            edgeX = edgeY = 0; pan.up();
            if (stopRepeat()) return true;             // tahan atas/bawah selesai: jangan dihitung sebagai tap lagi
            if (miniTouch) {                           // tap minimap = Soft L khusus membuka Peta Besar (OK/aksi lain tidak ikut)
                miniTouch = false;
                if (!moved && ctx == 0 && eq(a) == 1 && al(a) == -1 && ew(a) == -1) { Host.log("sentuh: minimap -> peta besar"); key(SOFT_L); }
                return true;
            }
            if (hudTouch) { if (!moved && !slotHeld) { if (hudNewMode) hudNewTap(); else hudTap(a, x, y); } return true; }
            if (twoActive) finishTwo(a);
            if (twoDone) { twoDone = false; return true; }
            if (ctx == 0 && armedTouch) { armedTouch = false; armedUp(a, x, y); return true; }
            if (ctx == 0) {
                if (boxMode) {
                    if (longPressed && !moved) return true;   // baru dibuka dengan tahan: biarkan terbuka, geser berikutnya menyeleksi
                    if (!moved) { moveCursor(a, x, y); refreshBox(a); }
                    if (holdActive) pendingConfirm = true; else key(FIRE);
                    boxMode = false;
                    return true;
                }
                boolean heldLong = hudWide && mP != null && System.currentTimeMillis() - downTime > LONG_PRESS_MS;   // menu perintah baru: tahan lama di dunia = tidak melakukan apa-apa
                if (!moved && !longPressed && !heldLong) tapMap(a, x, y, flingTile);
            } else if (ctx == 1) {
                if (!moved) tapPopup(a, x, y);
                else if (!swiped && al(a) != 145 && !isBuildMenu(al(a))) flingArrow(x, y);
            } else if (ctx == 3) {
                if (!moved && !cheatTap(x, y)) key(FIRE);
            }
        }
        return true;
    }

    private void refreshBox(Object a) {
        final Object aa = a;
        javax.microedition.lcdui.Bridge.postGame(new Runnable() {
            public void run() { try { if (ew(aa) != -1) mR.invoke(e(aa)); } catch (Throwable ignored) { } }
        });
    }

    private void scheduleLongPress(final Object a) {
        final int id = pressId;
        ui.postDelayed(new Runnable() {
            public void run() {
                synchronized (Touch.this) {
                    if (id != pressId || moved || ctx != 0 || longPressed) return;
                    longPressed = true;
                    moveCursor(a, startX, startY);
                    boolean sel = selCount(a) > 0;
                    holdFire(a);         // tahan OK: tanpa seleksi -> kotak seleksi; dengan seleksi -> menu perintah
                    if (!sel) boxMode = true;
                    Host.log("sentuh: tahan " + (sel ? "-> menu perintah" : "-> kotak seleksi"));
                }
            }
        }, LONG_PRESS_MS);
    }

    /** true bila petak c dan t ditempati bangunan yang SAMA (footprint bangunan, bukan hanya satu petak). */
    private boolean sameBuilding(Object a, int[] c, int[] t) {
        try {
            short[][] dS = (short[][]) fDS.get(e(a));
            if (c[0] < 0 || t[0] < 0 || c[1] >= dS.length || t[1] >= dS.length) return false;
            int vc = dS[c[1]][c[0]], vt = dS[t[1]][t[0]];
            return vc < 0 && vc >= -200 && vc == vt;   // negatif = bangunan; id sama = bangunan yang sama
        } catch (Throwable ex) { return false; }
    }

    private void tapMap(Object a, int x, int y, int[] forced) {
        int[] cur = cursorTile(a), t = forced != null && forced[0] >= 0 ? forced : tileAt(a, x, y);
        if (placing(a)) {                          // mode bangun: tap 1 = pindahkan kotak bangunan ke petak itu; tap lagi di petak pojok kiri atas kotak (= kursor) = bangun. TANPA sameBuilding (kotak sering menimpa bangunan lain) dan tanpa perintah gerak/serang
            t = clampBoxTile(a, t);                // tap di petak tepi terakhir = kotak mepet tepi; tap lagi di situ = bangun (bukan tap pojok yang tak terjangkau)
            if (cur[0] == t[0] && cur[1] == t[1]) { key(FIRE); Host.log("sentuh: bangun (tap pojok kiri atas kotak)"); return; }
            if (forced != null && forced[0] >= 0) setCursorTile(a, forced); else moveCursor(a, x, y);
            revealBox(a);
            return;
        }
        if (rallyAsk) {                            // tombol Rally baru ditekan: 1 tap di dunia = pindahkan kursor ke petak itu + OK (Rally Point pindah)
            boolean fresh = System.currentTimeMillis() - rallyAskMs < RALLY_ASK_TIMEOUT_MS;
            rallyAsk = false;
            if (fresh) {
                if (forced != null && forced[0] >= 0) setCursorTile(a, forced); else moveCursor(a, x, y);
                key(FIRE);
                Host.log("sentuh: rally point dipindah 1 tap ke " + t[0] + "," + t[1]);
                return;
            }
        }
        boolean same = (cur[0] == t[0] && cur[1] == t[1]) || sameBuilding(a, cur, t);
        boolean sel = selCount(a) > 0;
        if (same) { key(FIRE); return; }          // tap kedua di tempat yang sama = OK (pilih / buka menu bangunan)
        if (forced != null && forced[0] >= 0) setCursorTile(a, forced); else moveCursor(a, x, y);
        if (!sel) return;                          // tanpa seleksi: hanya pindahkan kursor
        // ada unit terseleksi: perintahkan bergerak / serang
        key(FIRE, 80);
        final Object aa = a;
        ui.postDelayed(new Runnable() {
            public void run() {
                int l = al(aa);
                if (l == 145) key(K3);                  // menu perintah terbuka (tanah kosong) -> bergerak
                else if (l >= 135 && l <= 137) key(SOFT_R); // ternyata bangunan sendiri: tutup menu, kursor saja
            }
        }, 380);
    }

    /** Footprint terbesar bangunan (Command Center = 4x4 petak). Kotak bangunan = petak kursor (pojok kiri atas) + 3 ke kanan/bawah. */
    private static final int BOX_TILES = 4;

    /**
     * Mode bangun: setelah kotak dipindah, geser kamera (lewat PanCam, 1 dorongan sebesar selisih petak) agar SELURUH kotak 4x4 terlihat:
     * kanan/kiri sampai tepi viewport, bawah menyisakan 2 baris untuk HUD, atas 2 baris. Dibatasi tepi peta oleh PanCam sendiri.
     */
    private void revealBox(Object a) {
        try {
            Object e = e(a), h = fH.get(e);
            int hi = fHI.getByte(h), hj = fHJ.getByte(h), p = fHP.getByte(h);
            int[] c = cursorTile(a);
            int cols = javax.microedition.lcdui.Bridge.mapCols;
            int nx = 0, ny = 0;                                   // petak yang harus digeser (positif = kamera ke kanan/bawah)
            if (c[0] + BOX_TILES - 1 > hi + cols - 1) nx = c[0] + BOX_TILES - 1 - (hi + cols - 1);
            else if (c[0] < hi) nx = c[0] - hi;
            if (c[1] + BOX_TILES - 1 > hj + p - 3) ny = c[1] + BOX_TILES - 1 - (hj + p - 3);
            else if (c[1] < hj + 2) ny = c[1] - (hj + 2);
            if (nx == 0 && ny == 0) return;
            Host.log("sentuh: kamera mengikuti kotak bangunan nx=" + nx + " ny=" + ny);
            pan.touchDown();
            pan.move(-nx * 30.0, -ny * 20.0);                     // isi peta ikut jari: kamera ke kanan = isi ke kiri
            pan.up();
        } catch (Throwable t) { Host.log("revealBox gagal: " + t); }
    }

    private static boolean isBuildMenu(int l) { return l >= 135 && l <= 137; }

    // ---- Panel CHEAT (cht, jar): tap baris = pilih + terapkan baris itu, tap di luar daftar = terapkan pilihan.
    // Geometri baris dihitung cht.tap sendiri (satu sumber dengan gambarnya); di sini hanya cek terbuka + teruskan
    // ke thread game. false = panel Cheat tidak terbuka, tap menu biasa (FIRE) yang berlaku.
    private java.lang.reflect.Field chtOpenF;
    private java.lang.reflect.Method chtTapM;
    private boolean cheatTap(final int x, final int y) {
        try {
            if (chtOpenF == null) {
                Class<?> k = Class.forName("cht", false, Touch.class.getClassLoader());
                chtOpenF = k.getDeclaredField("open"); chtOpenF.setAccessible(true);
                chtTapM = k.getMethod("tap", int.class, int.class, int.class, int.class);
            }
            if (!chtOpenF.getBoolean(null)) return false;
            final int W = javax.microedition.lcdui.Bridge.viewW, H = javax.microedition.lcdui.Bridge.viewH;
            javax.microedition.lcdui.Bridge.postGame(new Runnable() {
                public void run() { try { chtTapM.invoke(null, x, y, W, H); } catch (Throwable ignored) { } }
            });
            Host.log("sentuh: tap panel CHEAT " + x + "," + y);
            return true;
        } catch (Throwable t) { return false; }
    }

    private void tapPopup(Object a, int x, int y) {
        int l = al(a);
        if (l != 139) demolishAsk = false;
        rallyAsk = false;                          // popup muncul: mode Rally (kalau ada) sudah berakhir
        if (l == 145) return;                      // menu perintah unit ada di 4 kotak HUD bawah (hudNewTap); tap lain diabaikan
        if (isBuildMenu(l)) {                      // menu bangunan: OK HANYA di kotak ikon, di luar kotak menu = arah sesuai sisi
            // tombol Rally/Info/Destroy ada di kotak HUD bawah (hudNewTap)
            if (inIcon(l, x, y)) { key(FIRE); Host.log("sentuh: tap OK"); return; }
            int dir = menuArrow(x, y);
            if (dir == 0) return;                  // di dalam kotak menu tetapi di luar ikon: diabaikan
            key(dir);
            Host.log("sentuh: tap " + (dir == LEFT ? "kiri" : dir == RIGHT ? "kanan" : dir == UP ? "atas" : "bawah"));
            return;
        }
        if (demolishAsk && l == 139 && !DEMOLISH_TAP_CONFIRMS) { Host.log("sentuh: tap badan dialog demolish diabaikan"); return; }
        key(FIRE);                                 // dialog lain: tap = OK
    }

    /**
     * Kotak ikon di menu bangunan (koordinat game, diukur dari gambar game): 135 = produksi unit (ikon di kiri kotak jumlah),
     * 136 = bangun gedung, 137 = upgrade (ikon lebih kecil). Dasar ikon selalu di tengah viewport (midY).
     */
    private boolean inIcon(int l, int x, int y) {
        x = unzoom(x, javax.microedition.lcdui.Bridge.midX); y = unzoom(y, javax.microedition.lcdui.Bridge.midY);
        int dx = menuDX();
        int left = (l == 135 ? 73 : l == 136 ? 90 : 99) + dx;
        int right = (l == 135 ? 134 : l == 136 ? 151 : 142) + dx;      // eksklusif
        int mid = javax.microedition.lcdui.Bridge.midY;
        return x >= left && x < right && y >= mid - (l == 137 ? 31 : 39) && y <= mid;
    }

    /** Arah untuk titik di luar kotak menu bangunan (sisi yang paling jauh terlewati), 0 bila di dalam kotak. */
    private int menuArrow(int x, int y) {
        x = unzoom(x, javax.microedition.lcdui.Bridge.midX); y = unzoom(y, javax.microedition.lcdui.Bridge.midY);
        int ml = MENU_L + menuDX();
        int ox = x < ml ? ml - x : x >= ml + MENU_W ? x - (ml + MENU_W) + 1 : 0;
        int top = menuT();
        int oy = y < top ? top - y : y >= top + MENU_H ? y - (top + MENU_H) + 1 : 0;
        if (ox == 0 && oy == 0) return 0;
        if (ox >= oy) return x < ml ? LEFT : RIGHT;
        return y < top ? UP : DOWN;
    }

    // ---------------- tahan atas/bawah di menu produksi unit ----------------
    private static final int TURBO_AFTER_MS = 1200, TURBO_MS = 100, TURBO_STEP = 2;
    private int repeatKey;           // UP/DOWN yang sedang ditahan (0 = tidak ada)

    /**
     * Setelah LONG_PRESS_MS tombol arah DITAHAN: game sendiri mengulang sekitar 10 langkah per detik.
     * Bila masih ditahan TURBO_AFTER_MS lagi, ditambah TURBO_STEP unit per 100 ms (total sekitar 30 per detik).
     */
    private void scheduleRepeat(final Object a, int x, int y) {
        final int dir = menuArrow(x, y);
        if (dir != UP && dir != DOWN) return;
        final int id = pressId;
        ui.postDelayed(new Runnable() {
            public void run() {
                synchronized (Touch.this) {
                    if (id != pressId || moved || repeatKey != 0 || al(a) != 135) return;
                    repeatKey = dir;
                    events.add(new int[] { KEY_DOWN, dir, 0 });
                    Host.log("sentuh: tahan " + (dir == UP ? "atas" : "bawah"));
                    scheduleTurbo(a, pressId, TURBO_AFTER_MS);
                }
            }
        }, LONG_PRESS_MS);
    }

    private void scheduleTurbo(final Object a, final int id, int delay) {
        ui.postDelayed(new Runnable() {
            public void run() {
                synchronized (Touch.this) {
                    if (id != pressId || repeatKey == 0) return;
                    if (al(a) != 135) { stopRepeat(); return; }       // menu tertutup / berganti dialog
                    final int step = repeatKey == UP ? TURBO_STEP : -TURBO_STEP;
                    javax.microedition.lcdui.Bridge.postGame(new Runnable() { public void run() { addCount(a, step); } });
                    scheduleTurbo(a, id, TURBO_MS);
                }
            }
        }, delay);
    }

    /** Di thread game: ubah jumlah unit yang tampil, dibatasi 0..maksimum yang sama dengan yang dipakai game. */
    private void addCount(Object a, int step) {
        if (fBE == null || al(a) != 135) return;
        try {
            Object e = e(a);
            byte[] count = (byte[]) fBE.get(e);
            int i = fBP.getInt(e);
            int max = ((byte[]) fAH.get(e))[((short[]) fAI.get(e))[130] + fC.getInt(e)];
            count[i] = (byte) Math.max(0, Math.min(max, count[i] + step));
        } catch (Throwable t) { Host.reportError("touch-count", t); }
    }

    /** Lepas tombol yang ditahan. True bila memang sedang menahan. */
    private boolean stopRepeat() {
        if (repeatKey == 0) return false;
        events.add(new int[] { KEY_UP, repeatKey, 0 });
        repeatKey = 0;
        return true;
    }

    private static final int[] SLOT_KEYS = { K1, K3, K7, K9 };

    /**
     * Lebar layar game (piksel) tempat sentuhan ini terjadi: peta (eQ 1) = lebar viewport (landscape: lebar); layar non-peta (Pause, Peta Besar)
     * digambar 240 px di tengah (letterbox), jadi HUD-nya memakai geometri 240. Diisi saat jari turun.
     */
    private int hudGW = 240;

    /** Tombol HUD baru di titik game (x,y): 0..3 kotak slot, 4 soft kiri, 5 soft kanan, -1 bukan tombol. Geometri = HudGeom (sama dengan HudOverlay; separuh kanan di tepi kanan viewport lebar). */
    private int hudHit(int x, int y) { return hudWide ? HudGeom.hit4(x, y, hudGW, javax.microedition.lcdui.Bridge.viewH) : HudGeom.hit(x, y, hudGW, javax.microedition.lcdui.Bridge.viewH); }

    /** Sentuhan yang ditelan HUD baru (tidak diteruskan ke peta): tombol, ditambah jalur setinggi kotak di bawah sisi kiri/kanan (celah tengah landscape milik peta). */
    private boolean hudStrip(int x, int y) { return hudWide ? HudGeom.strip4(x, y, hudGW, javax.microedition.lcdui.Bridge.viewH) : HudGeom.strip(x, y, hudGW, javax.microedition.lcdui.Bridge.viewH); }

    /** Menu perintah unit atau menu bangunan sedang tampil di kotak HUD (layout 4+4: kotak grup kiri dimatikan agar tombol 1/3/7/9 tidak tertukar dengan perintah menu). */
    private boolean menuActive() {
        try { return cmdCaptured || (canvasObj != null && buildSlots(canvasObj) != null); } catch (Throwable t) { return false; }
    }

    /** Tap singkat di HUD baru. */
    private void hudNewTap() {
        if (pauseNew) {                                              // Pause/Info: hanya softkey (kiri Confirm = SOFT_L, kanan Cancel = SOFT_R seperti HUD lama); kotak slot tidak berfungsi
            if (hudSlot == 4) key(SOFT_L); else if (hudSlot == 5) key(SOFT_R);
            return;
        }
        if (hudWide && (hudSlot < 4 || hudSlot >= HudGeom.RIGHT0)) {
            if (hudSlot < 0) return;                                  // jalur/celah HUD yang bukan tombol (hudSlot -1): abaikan (sebelumnya SLOT_KEYS[-1] -> ArrayIndexOutOfBounds)
            if (hudSlot < 4) {                                        // kotak grup kiri: panggil grup 1/3/7/9 (tidak aktif selama menu perintah/bangunan tampil)
                if (menuActive()) return;
                key(SLOT_KEYS[hudSlot]);
                return;
            }
            int j = hudSlot - HudGeom.RIGHT0;                         // kotak menu kanan: perintah unit atau menu bangunan; kosong bila tak ada menu
            if (cmdCaptured) {
                if (j >= cmdCount) return;
                key(SLOT_KEYS[j]);
                return;
            }
            int[] bk4 = canvasObj == null ? null : buildSlots(canvasObj);
            if (bk4 == null) { if (mP != null && canvasObj != null && cmdMenuShown(canvasObj)) cmdTap(canvasObj, j); return; }
            int kk = bk4[j];
            if (kk == 0) return;
            if (kk == K3) demolishAsk = true;
            if (kk == K1) { rallyAsk = true; rallyAskMs = System.currentTimeMillis(); }
            key(kk);
            Host.log("sentuh: tombol bangunan " + (kk - K0));
            return;
        }
        if (hudSlot >= 0 && hudSlot < 4) {
            if (cmdCaptured && hudSlot >= cmdCount) return;          // menu perintah aktif: kotak tanpa menu tidak berfungsi
            int[] bk = cmdCaptured || canvasObj == null ? null : buildSlots(canvasObj);
            if (bk != null) {                                         // menu bangunan aktif: kotak = tombol pada slot itu (0 = kosong)
                int kk = bk[hudSlot];
                if (kk == 0) return;
                if (kk == K3) demolishAsk = true;
                if (kk == K1) { rallyAsk = true; rallyAskMs = System.currentTimeMillis(); }
                key(kk);
                Host.log("sentuh: tombol bangunan " + (kk - K0));
                return;
            }
            key(SLOT_KEYS[hudSlot]);
        }
        else if (hudSlot == 4) {                                                                        // Confirm / Map
            // dialog "Demolish this building?" (aL 139) hanya menerima kode tombol game 10 (= soft kiri) untuk konfirmasi; FIRE (5) diabaikan e.y()
            boolean confirm = canvasObj != null && softConfirmMode(canvasObj);
            key(confirm && al(canvasObj) != 139 ? FIRE : SOFT_L);
        }
        else if (hudSlot == 5) { rallyAsk = false; if (armed != CMD_NONE) cancelArmed(); else key(SOFT_R); }           // Cancel / Pause (Cancel juga membatalkan perintah menu yang sedang aktif)
    }

    /** Kode tombol slot HUD (1/3/7/9) di posisi x, atau 0 bila bukan di kotak slot. */
    private int slotKey(int x) {
        if (x >= 55 && x < 88) return K1;
        if (x >= 88 && x < 121) return K3;
        if (x >= 121 && x < 154) return K7;
        if (x >= 154 && x < 187) return K9;
        return 0;
    }

    /**
     * Tahan jari di kotak slot 1/3/7/9 = menaruh unit terseleksi ke slot itu (seperti menahan tombol angka: game menyimpan grup
     * bila tombol tertahan >= 4 tick, e.q -> e.b(0, slot)). Tap singkat tetap memanggil grup (hudTap). Tanpa unit terseleksi: tidak melakukan apa-apa.
     */
    private void scheduleSlotHold(final Object a, int x) {
        final int code = hudNewMode ? (hudSlot >= 0 && hudSlot < 4 ? SLOT_KEYS[hudSlot] : 0) : slotKey(x);
        if (code == 0) return;
        if (hudWide && menuActive()) return;                      // layout 4+4: menahan kotak grup saat menu tampil tidak menyimpan grup
        final int id = pressId;
        ui.postDelayed(new Runnable() {
            public void run() {
                synchronized (Touch.this) {
                    if (id != pressId || moved || ctx != 0 || slotHeld) return;
                    if (selCount(a) <= 0) { Host.log("sentuh: tahan slot " + (char) code + " tanpa unit terseleksi"); return; }
                    slotHeld = true;
                    Host.log("sentuh: tahan slot " + (char) code + " -> taruh unit terseleksi");
                    holdKey(a, code);
                }
            }
        }, LONG_PRESS_MS);
    }

    /** Tahan tombol angka seperti tombol fisik: lepas begitu game sudah membaca tahanan (a.fZ kembali -1) atau habis waktu. */
    private void holdKey(final Object a, final int code) {
        events.add(new int[] { KEY_DOWN, code, 0 });
        final long t0 = System.currentTimeMillis();
        ui.postDelayed(new Runnable() {
            public void run() {
                long dt = System.currentTimeMillis() - t0;
                boolean done = (dt > 150 && fz(a) == -1) || dt > 1500;
                if (!done) { ui.postDelayed(this, 25); return; }
                events.add(new int[] { KEY_UP, code, 0 });
            }
        }, 25);
    }

    private void hudTap(Object a, int x, int y) {
        if (x < 32) key(SOFT_L);
        else if (x >= 208) key(SOFT_R);
        else if (x >= 55 && x < 88) key(K1);
        else if (x >= 88 && x < 121) key(K3);
        else if (x >= 121 && x < 154) key(K7);
        else if (x >= 154 && x < 187) key(K9);
    }

    /** Bar HUD Peta Besar: centang, kotak "1 -" (perkecil), kotak "3 +" (perbesar), silang. Posisi kotak = slot 3 dan 7 HUD dunia. */
    /** Peta Besar dengan HUD baru: sentuhan sudah dipetakan saat jari turun (tanpa sorotan/repaint, agar peta tidak berkedip). */
    private void bigHudNewTap() {
        if (bigSlot == 4) key(SOFT_L);
        else if (bigSlot == 5) key(SOFT_R);
        else if (hudWide) {                                          // layout 4+4: zoom di kotak kanan BIG_MINUS / BIG_PLUS
            if (bigSlot == HudGeom.RIGHT0 + HudGeom.BIG_MINUS) { key(K1); Host.log("sentuh: peta besar 1 (perkecil)"); }
            else if (bigSlot == HudGeom.RIGHT0 + HudGeom.BIG_PLUS) { key(K3); Host.log("sentuh: peta besar 3 (perbesar)"); }
        }
        else if (bigSlot == 1) { key(K1); Host.log("sentuh: peta besar 1 (perkecil)"); }
        else if (bigSlot == 2) { key(K3); Host.log("sentuh: peta besar 3 (perbesar)"); }
    }

    private void bigHudTap(int x) {
        if (x < 32) key(SOFT_L);
        else if (x >= 208) key(SOFT_R);
        else if (x >= 87 && x < 120) { key(K1); Host.log("sentuh: peta besar 1 (perkecil)"); }
        else if (x >= 120 && x < 154) { key(K3); Host.log("sentuh: peta besar 3 (perbesar)"); }
    }

    private void swipeAsArrow(int x, int y, int th, int tw) {
        int dy = y - anchorY, dx = x - anchorX;
        if (Math.abs(dy) >= th && Math.abs(dy) >= Math.abs(dx)) {
            key(dy < 0 ? UP : DOWN); anchorY = y; anchorX = x; swiped = true;
            Host.log("sentuh: geser " + (dy < 0 ? "atas" : "bawah"));
        } else if (Math.abs(dx) >= tw && Math.abs(dx) > Math.abs(dy)) {
            key(dx < 0 ? LEFT : RIGHT); anchorY = y; anchorX = x; swiped = true;
            Host.log("sentuh: geser " + (dx < 0 ? "kiri" : "kanan"));
        }
    }

    /** Sapuan cepat pendek di popup: kirim satu arah berdasarkan total perpindahan. */
    private void flingArrow(int x, int y) {
        int dy = y - startY, dx = x - startX;
        if (Math.abs(dx) >= Math.abs(dy) && Math.abs(dx) >= 5) { key(dx < 0 ? LEFT : RIGHT); Host.log("sentuh: sapu " + (dx < 0 ? "kiri" : "kanan")); }
        else if (Math.abs(dy) >= 5) { key(dy < 0 ? UP : DOWN); Host.log("sentuh: sapu " + (dy < 0 ? "atas" : "bawah")); }
    }

    // ---------------- menu perintah 1/3/7/9 di tepi kanan ----------------
    /** Dipanggil dari render thread setelah game selesai menggambar satu frame. */
    boolean afterPaint(Object canvas, Bitmap screen, Bitmap clean) {
        if (!ready && !canvas.getClass().getName().equals("a")) return false;
        init(canvas);
        if (!ready) return false;
        try {
            Object a = canvas;
            validateArmed(a);
            if (eq(a) == 1 && al(a) == 145) {
                cmdSiege = fEO.getByte(e(a)) == EO_SHOWS_SIEGE;       // ikon tombol 7 mengikuti status unit terpilih (tiap frame)
                if (cmdCaptured) {
                    // Sudah dinyatakan bersih: JANGAN banding seluruh layar tiap frame (4 array besar per frame -> GC, kerja logika 3x,
                    // frame tambahan 60 fps terbuang). Cukup pastikan game tidak mengembalikan menu asli ke dekat kursor (do/dp tetap < 0).
                    if (cmdSettled) {
                        Object e0 = e(a);
                        if (fDO.getInt(e0) < 0 && fDP.getInt(e0) < 0) { holdFrames = 0; return false; }
                        cmdSettled = false;                      // menu asli muncul lagi: periksa ulang seperti semula
                    }
                    // game butuh beberapa frame untuk menghapus menu asli dari layar: tahan frame selama blok menu asli masih terlihat
                    if (oldMenuStillShown(screen, clean)) { javax.microedition.lcdui.Bridge.requestSafeRepaint(); return holdFrame(); }
                    holdFrames = 0; cmdSettled = true; return false;
                }
                Object e = e(a);
                int dox = fDO.getInt(e), dpy = fDP.getInt(e), n = fBR.getInt(e) + 2;
                if (dox < 0 || dpy < 0 || n < 2 || n > 4) { stableFrames = 0; return holdFrame(); }
                if (dox == lastDo && dpy == lastDp) stableFrames++; else { stableFrames = 0; lastDo = dox; lastDp = dpy; }
                if (stableFrames < 2) { javax.microedition.lcdui.Bridge.requestSafeRepaint(); return holdFrame(); }
                cmdCount = n;
                capX = Math.max(0, dox); capY = Math.max(0, dpy);
                capW = Math.min(240 - capX, n * SRC_W); capH = Math.min(javax.microedition.lcdui.Bridge.viewH - capY, SRC_H);
                fDO.setInt(e, -500); fDP.setInt(e, -500);       // sembunyikan menu asli di dekat kursor
                cmdCaptured = true; cmdSettled = false;
                javax.microedition.lcdui.Bridge.requestSafeRepaint();
                Host.log("sentuh: menu perintah dipindah ke kanan (" + n + " tombol)");
                holdFrames = 0;
                return true;                                    // frame ini masih memuat menu di kursor: jangan ditampilkan
            } else if (cmdCaptured || stableFrames != 0) {
                cmdCaptured = false; cmdSettled = false; stableFrames = 0; lastDo = lastDp = -1;
                holdFrames = 0;
            }
        } catch (Throwable t) { Host.reportError("cmd-menu", t); }
        return false;
    }

    private int holdFrames, capX, capY, capW, capH;
    /** Jangan tampilkan frame yang menggambar menu di kursor (maks 45 frame berturut-turut agar layar tidak membeku). */
    private long holdStartMs;
    private boolean holdFrame() {
        if (holdFrames == 0) holdStartMs = System.currentTimeMillis();
        boolean hold = ++holdFrames <= 45;
        // diagnostik: catat setiap kali tahan frame habis (frame ditampilkan walau menu belum stabil)
        if (holdFrames == 46) Host.log("tahan frame habis: 45 frame, " + (System.currentTimeMillis() - holdStartMs) + " ms, menu do=" + lastDo + " dp=" + lastDp);
        return hold;
    }

    /**
     * True bila blok menu asli (n*27 x 22 piksel) masih terlihat di layar. Posisinya di layar bisa bergeser dari (do,dp) sebesar offset kamera Q/R
     * (hingga +-15 / +-10 px), jadi dicari: blok seukuran menu yang >= 60% pikselnya berbeda dari frame bersih terakhir (sebelum menu muncul).
     * Tanpa frame bersih, tahan 3 frame saja.
     */
    private boolean oldMenuStillShown(Bitmap screen, Bitmap clean) {
        if (clean == null || clean.getWidth() != screen.getWidth() || clean.getHeight() != screen.getHeight()) return holdFrames < 3;
        // seluruh area peta (di atas HUD bawah): posisi menu di layar bergeser dari (do,dp) oleh kamera/klem, jadi jangan dibatasi jendela sempit
        final int W = screen.getWidth(), H = screen.getHeight();
        int x0 = 0, y0 = 0, x1 = W, y1 = Math.min(H, hudY(true));
        int rw = x1 - x0, rh = y1 - y0;
        if (rw < capW || rh < capH || capW <= 0 || capH <= 0) return false;
        int[] a = new int[rw * rh], b = new int[rw * rh];
        screen.getPixels(a, 0, rw, x0, y0, rw, rh);
        clean.getPixels(b, 0, rw, x0, y0, rw, rh);
        int[] sum = new int[(rw + 1) * (rh + 1)];             // jumlah piksel berbeda (tabel jumlah area)
        for (int y = 0; y < rh; y++) {
            int row = 0;
            for (int x = 0; x < rw; x++) {
                int p = a[y * rw + x], q = b[y * rw + x];
                int d = Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs((p & 255) - (q & 255));
                if (d > 90) row++;
                sum[(y + 1) * (rw + 1) + x + 1] = sum[y * (rw + 1) + x + 1] + row;
            }
        }
        int need = capW * capH * 6 / 10;
        for (int y = 0; y + capH <= rh; y++)
            for (int x = 0; x + capW <= rw; x++) {
                int c = sum[(y + capH) * (rw + 1) + x + capW] - sum[y * (rw + 1) + x + capW] - sum[(y + capH) * (rw + 1) + x] + sum[y * (rw + 1) + x];
                if (c >= need) return true;
            }
        return false;
    }

    /** Gambar menu perintah di tepi kanan (koordinat layar dihitung dari rect game di layar). */
    void drawOverlay(android.graphics.Canvas c, Rect dst) {
        if (javax.microedition.lcdui.Bridge.hudNew && javax.microedition.lcdui.Bridge.pauseHud && ready && canvasObj != null && eq(canvasObj) == 0) {
            // eQ==0 mencakup beberapa konteks berbeda (dibedakan lewat al(a), lihat bagian 24.2):
            // al==0 = menu utama & turunannya (OPTIONS/RANK/HELP dari menu utama, Sound On?, dsb; belum pernah menyentuh
            //         apa pun di dalam misi) -> TANPA frame/kotak (bagian 24/24.1; showBoxes=false).
            // al!=0 = Pause SUNGGUHAN (al=-1) ATAU layar penuh dari popup/menu di map (mis. Info Bangunan, al=135..137;
            //         lihat Bridge.hudSpriteY & PanCam "layar penuh eQ=0" -- Info Bangunan sebenarnya berpindah ke eQ=0
            //         juga) -> frame + kotak (hudCounts) seperti semula, diminta kembali oleh user (bagian 24.2).
            // CATATAN: al TIDAK reset ke 0 setelah kembali ke menu utama dari sebuah misi (dibuktikan lewat simulator,
            // lihat bagian 24) -- jadi menu utama yang dibuka lewat Pause->MAIN MENU akan ikut dapat frame+kotak di
            // sini juga (al masih -1/135../dst, bukan 0). DIPERBAIKI (bagian 25): inMission dilacak dari urutan layar
            // (eQ==1 -> true; eQ==0 dengan e.di==0 = menu utama -> false), jadi menu utama setelah misi juga tanpa frame/kotak.
            int l = al(canvasObj);
            // BAGIAN 31: kartu misi (judul/cerita/peta, juga setelah Restart dan misi berikutnya) tidak lewat menu utama (di=0),
            // jadi inMission masih true -> frame+kotak ikut tampil. Pembeda andal: e.dm (e.f() menggambar latar globe = layar menu/kartu).
            int gb = globeBg(canvasObj);
            boolean noBoxes = gb >= 0 ? gb == 1 : (l == 0 || !inMission);
            hud.active = null;
            hud.split4 = true;                                       // layout 4+4 (otomatis layout lama bila viewport sempit / layar 240)
            if (noBoxes) hud.draw(c, dst, null, true, true, null, false);
            else hud.draw(c, dst, hudCounts(), true, true, null);
            hud.split4 = false;
            if (!noBoxes && gb == 0 && !javax.microedition.lcdui.Bridge.loadingScr) hud.unitBox(c, dst, selCount(canvasObj), true);   // 64b: kotak unit kanan-atas tetap ada di Pause (selaras HUD atas)
            return;
        }
        if (javax.microedition.lcdui.Bridge.hudNew && ready && canvasObj != null && eq(canvasObj) == 2) {
            hud.active = null;
            hud.split4 = true;
            hud.draw(c, dst, null, true, true, HudGeom.wide4(HudGeom.gameWidth(dst.width(), dst.height(), javax.microedition.lcdui.Bridge.viewH)) ? hud.bigMapIcons4() : hud.bigMapIcons());       // Peta Besar: Confirm, Cancel, minus, plus
            hud.split4 = false;
            if (!javax.microedition.lcdui.Bridge.loadingScr) hud.unitBox(c, dst, selCount(canvasObj), true);   // 64b: kotak unit kanan-atas tetap ada di Peta Besar
            return;
        }
        if (javax.microedition.lcdui.Bridge.hudNew && ready && canvasObj != null && eq(canvasObj) == 1) {
            boolean cm = softConfirmMode(canvasObj), cc = softCancelMode(canvasObj);
            Bitmap[] menu = null;
            if (cmdCaptured) {                       // menu perintah unit: ikon menggantikan angka di 4 kotak HUD bawah
                loadIcons();
                menu = new Bitmap[4];
                for (int i = 0; i < cmdCount && i < 4; i++) menu[i] = cmdIcon[i == 2 ? (cmdSiege ? 2 : 3) : i == 3 ? 4 : i];
            }
            if (menu == null) {                      // menu bangunan: ikon di 4 kotak HUD bawah (Rally / Info / Destroy)
                int[] bk = buildSlots(canvasObj);
                if (bk != null) {
                    loadBuildIcons();
                    menu = new Bitmap[4];
                    for (int i = 0; i < 4; i++) if (bk[i] != 0) menu[i] = bldIcon[bk[i] == K0 ? 0 : bk[i] == K1 ? 1 : 2];
                }
            }
            boolean wide = HudGeom.wide4(HudGeom.gameWidth(dst.width(), dst.height(), javax.microedition.lcdui.Bridge.viewH));
            boolean newMenu = false;
            if (menu == null && wide && mP != null && cmdMenuShown(canvasObj)) {   // menu perintah baru: ikon selalu tampil di kotak kanan (1 select, 3 move, 7 siege/cancel, 9 fire)
                menu = cmdIcons(cmdKeys(canvasObj));
                newMenu = true;
            }
            hud.split4 = true;                       // mode peta: layout 4+4 (dipakai bila viewport cukup lebar, lihat HudGeom.wide4)
            hud.active = (menu == null || wide) ? groupActive() : null;   // kotak grup tetap aktif selama seleksi = isi grup (layout 4+4: juga saat menu tampil, menu ada di kotak kanan)
            hud.activeR = newMenu ? armedActive() : null;                 // box_active menyala terus selama perintah (select/move/fire) belum berakhir
            hud.draw(c, dst, hudCounts(), cm, cc, menu);
            hud.activeR = null;
            hud.split4 = false;
            hud.unitBox(c, dst, selCount(canvasObj));   // BAGIAN 34: jumlah unit terseleksi (angka kuning bawaan game disembunyikan)
        }
    }

    // ---------------- menu perintah baru ----------------
    /** Menu perintah baru tampil: layar peta tanpa popup/menu lama. */
    private boolean cmdMenuShown(Object a) {
        try { return ready && a != null && eq(a) == 1 && al(a) == -1 && !cmdCaptured && !placing(a); } catch (Throwable t) { return false; }
    }

    /**
     * Keadaan unit terseleksi, dibaca dengan rumus yang sama dengan e.M() (pembuka menu 145 asli):
     * r[0] = jumlah unit terseleksi, r[1] = unit yang bisa masuk siege (belum siege), r[2] = unit yang sudah siege,
     * r[3] = unit yang bisa menembakkan misil (peluncur misil yang sudah siege, ah[ai[58]+tipe] >= 2). Unit yang sedang berganti bentuk (flag 96) dilewati.
     */
    private int[] cmdInfo(Object a) {
        int[] r = new int[4];
        try {
            Object e = e(a);
            int[][] ev = sel(e);
            int cp = ev[0].length - 1;
            int n = ev[0][cp];
            if (n <= 0 || n > cp) return r;
            r[0] = n;
            Object eu = fEU.get(e); byte[] ah = (byte[]) fAH.get(e);
            short[] ai = (short[]) fAI.get(e);
            for (int i = 0; i < n; i++) {
                int u = ev[0][i] & 0xFF;
                if ((cell(eu, 29, u) & 96) != 0) continue;
                int t = cell(eu, 23, u);
                int tg = ah[ai[52] + t];
                if (tg >= 0) { if (tg > t) r[1]++; else if (tg < t) r[2]++; }
                if (ah[ai[58] + t] >= 2) r[3]++;
            }
        } catch (Throwable t) { }
        return r;
    }

    /** Tombol menu perintah baru per kotak kanan 0..3 (kode tombol game 1/3/7/9; 0 = kosong). Juga mengisi cmdSiege (ikon kotak ke-3). */
    private int[] cmdKeys(Object a) {
        int[] in = cmdInfo(a);
        int[] k = new int[4];
        k[0] = K1;                                   // select: selalu ada (ada atau tidak ada unit terseleksi)
        if (in[0] > 0) k[1] = K3;                    // move: hanya bila ada unit terseleksi
        if (in[1] > 0) { k[2] = K7; cmdSiege = true; }          // siege: ada unit yang belum siege
        else if (in[2] > 0) { k[2] = K7; cmdSiege = false; }    // cancel siege: semua yang bisa siege sudah siege
        if (in[3] > 0) k[3] = K9;                    // fire: minimal 1 peluncur misil sudah siege (yang lain boleh belum)
        return k;
    }

    private Bitmap[] cmdIcons(int[] k) {
        loadIcons();
        Bitmap[] m = new Bitmap[4];
        if (k[0] != 0) m[0] = cmdIcon[0];
        if (k[1] != 0) m[1] = cmdIcon[1];
        if (k[2] != 0) m[2] = cmdIcon[cmdSiege ? 2 : 3];
        if (k[3] != 0) m[3] = cmdIcon[4];
        return m;
    }

    private boolean[] armedActive() {
        boolean[] r = new boolean[4];
        int ar = armed;
        if (ar == CMD_SELECT) r[0] = true; else if (ar == CMD_MOVE) r[1] = true; else if (ar == CMD_FIRE) r[3] = true;
        return r;
    }

    /** Perintah aktif dibatalkan bila layar bukan peta / popup terbuka, atau syaratnya hilang (unit mati/tidak terseleksi, peluncur batal siege). */
    private void validateArmed(Object a) {
        int ar = armed;
        if (ar == CMD_NONE) return;
        if (eq(a) != 1 || al(a) != -1 || placing(a)) { armed = CMD_NONE; armedTouch = false; return; }
        if (ar == CMD_SELECT) return;
        int[] in = cmdInfo(a);
        if ((ar == CMD_MOVE && in[0] <= 0) || (ar == CMD_FIRE && in[3] <= 0)) { armed = CMD_NONE; armedTouch = false; javax.microedition.lcdui.Bridge.requestOverlay(); }
    }

    private void cancelArmed() {
        boolean wasBox = armed == CMD_SELECT && armedTouch;
        armed = CMD_NONE; armedTouch = false; twoActive = false;
        if (wasBox) { boxMode = false; final Object a = canvasObj; postGameTask(a, new int[0], -1); }
        javax.microedition.lcdui.Bridge.requestOverlay();
    }

    /** Tap tombol kotak kanan j (0 select, 1 move, 2 siege/cancel siege, 3 fire). */
    private void cmdTap(Object a, int j) {
        int[] k = cmdKeys(a);
        if (j < 0 || j > 3 || k[j] == 0) return;
        if (j == 2) {                                // siege / batal siege: langsung dijalankan
            armed = CMD_NONE;
            final int eo = cmdInfo(a)[1] > 0 ? 0 : 1;   // sama dengan e.M(): eO = 0 -> yang belum siege masuk siege; 1 -> yang sudah siege batal
            postGameTask(a, new int[0], 2 + 10 * eo);
            Host.log("sentuh: tombol 7 " + (eo == 0 ? "siege" : "batal siege"));
        } else {
            int c = j == 0 ? CMD_SELECT : j == 1 ? CMD_MOVE : CMD_FIRE;
            armed = armed == c ? CMD_NONE : c;       // tekan lagi = batal
            Host.log("sentuh: perintah " + (armed == CMD_NONE ? "dibatalkan" : "aktif " + armed));
        }
        javax.microedition.lcdui.Bridge.requestOverlay();
    }

    /** Jari turun di dunia saat ada perintah aktif. SELECT: kotak seleksi dimulai di petak ini; MOVE/FIRE: dijalankan saat jari diangkat (tap). */
    private void beginArmed(Object a, int x, int y) {
        int ar = armed;
        if (ar == CMD_NONE) return;
        armedTouch = true;
        if (ar == CMD_SELECT) {
            armedStart = tileAt(a, x, y);
            boxMode = true;                          // drag/lepas memakai jalur kotak seleksi yang ada (kursor mengikuti jari, tepi layar menggeser kamera)
            moveCursor(a, x, y);
            postGameTask(a, armedStart, 0);          // game: e.P() bp 0 = mulai kotak seleksi di kursor
        }
    }

    /** Jari diangkat saat ada perintah aktif. */
    private void armedUp(Object a, int x, int y) {
        int ar = armed;
        if (ar == CMD_SELECT) {
            int[] t0 = armedStart != null ? armedStart : tileAt(a, x, y), t1 = tileAt(a, x, y);
            boxMode = false; armed = CMD_NONE;
            postGameTask(a, new int[] { t0[0], t0[1], t1[0], t1[1] }, 100);
            Host.log("sentuh: seleksi kotak selesai");
        } else if (ar == CMD_MOVE || ar == CMD_FIRE) {
            if (moved) return;                       // jari menggeser kamera: perintah tetap aktif
            int[] t = flingTile != null && flingTile[0] >= 0 ? flingTile : tileAt(a, x, y);
            armed = CMD_NONE;
            setCursorTile(a, t);
            postGameTask(a, t, ar == CMD_MOVE ? 1 : 3);
            Host.log("sentuh: " + (ar == CMD_MOVE ? "gerak" : "tembak") + " ke petak " + t[0] + "," + t[1]);
        }
        javax.microedition.lcdui.Bridge.requestOverlay();
    }

    /** Dua jari saat perintah seleksi aktif: kotak seleksi ditampilkan dari jari ke jari, seleksi dijalankan saat salah satu jari diangkat. */
    private void twoFinger(Object a, int x2, int y2) {
        if (!(armed == CMD_SELECT && armedTouch && boxMode && hudWide && mP != null)) return;
        if (hudStrip(x2, y2)) return;
        twoActive = true; twoX = x2; twoY = y2; twoTime = System.currentTimeMillis(); edgeX = edgeY = 0;
        twoBox(a);
        Host.log("sentuh: kotak 2 jari");
    }

    private void twoBox(Object a) {
        int[] t1 = tileAt(a, lastX, lastY), t2 = tileAt(a, twoX, twoY);
        postGameTask(a, new int[] { t1[0], t1[1], t2[0], t2[1] }, 101);
    }

    private void finishTwo(final Object a) {
        if (!twoActive) return;
        twoActive = false;
        if (armed != CMD_SELECT) return;
        final int[] t1 = tileAt(a, lastX, lastY), t2 = tileAt(a, twoX, twoY);
        armed = CMD_NONE; armedTouch = false; boxMode = false; twoDone = true; edgeX = edgeY = 0;
        twoPending = new Runnable() {
            public void run() {
                synchronized (Touch.this) {
                    if (twoPending != this) return;
                    twoPending = null;
                    postGameTask(a, new int[] { t1[0], t1[1], t2[0], t2[1] }, 100);
                    Host.log("sentuh: seleksi 2 jari");
                    javax.microedition.lcdui.Bridge.requestOverlay();
                }
            }
        };
        ui.postDelayed(twoPending, Math.max(0, TWO_MIN_MS - (System.currentTimeMillis() - twoTime)));
    }

    /**
     * Jalankan perintah di thread game (urutan terjaga). cmd: 0 = mulai kotak seleksi di petak t, 1/3 = gerak/tembak ke petak t (kursor = t),
     * 2 / 12 = siege (eO 0) / batal siege (eO 1), 100 = selesaikan kotak seleksi t = {x1,y1,x2,y2}, 101 = gambar kotak t = {x1,y1,x2,y2}, -1 = batalkan kotak seleksi.
     */
    private void postGameTask(final Object a, final int[] t, final int cmd) {
        javax.microedition.lcdui.Bridge.postGame(new Runnable() {
            public void run() {
                try {
                    Object e = e(a);
                    if (cmd == 0 || cmd == 1 || cmd == 3) {
                        setCursorTile(a, t);
                        fBPc.setInt(e, cmd);
                        mP.invoke(e);
                    } else if (cmd == 2 || cmd == 12) {
                        fEO.setByte(e, (byte) (cmd == 12 ? 1 : 0));
                        fBPc.setInt(e, 2);
                        mP.invoke(e);
                    } else if (cmd == 101) {                             // hanya tampilkan kotak: sudut awal ew/ex, sudut lain = kursor
                        if (fEW.getByte(e) != -1) {
                            fEW.setByte(e, (byte) t[0]); fEX.setByte(e, (byte) t[1]);
                            setCursorTile(a, new int[] { t[2], t[3] });
                            mR.invoke(e);
                        }
                    } else if (cmd == 100) {
                        mSel.invoke(e, t[0], t[1], t[2], t[3]);          // sama dengan e.L(): e.a(ew, ex, as, at)
                        fEW.setByte(e, (byte) -1);
                        if (fGC != null) fGC.setByte(a, (byte) 0);
                        fAS.setByte(e, (byte) t[2]); fAT.setByte(e, (byte) t[3]); fAU.setByte(e, (byte) t[2]); fAV.setByte(e, (byte) t[3]);
                    } else if (cmd == -1) {
                        fEW.setByte(e, (byte) -1);
                        if (fGC != null) fGC.setByte(a, (byte) 0);
                    }
                } catch (Throwable ex) { Host.reportError("menu-perintah " + cmd, ex); }
            }
        });
    }

    /** Kode tombol yang tampil untuk menu bangunan yang sedang terbuka (urut atas->bawah), atau null bila bukan menu bangunan bertombol. */
    private int[] buildButtons(Object a) {
        try {
            if (!ready || a == null || eq(a) != 1 || !isBuildMenu(al(a))) return null;
            Object e = e(a);
            int id = -fAX.getShort(e);
            if (id < 1 || id > 200) return null;   // 1..100 jar lama; sampai 200 pada jar Tahap 4b
            int type = cell(fEU.get(e), 56, id) & 255;
            for (int t : BLD_TYPES_3) if (t == type) return new int[] { K1, K3, K0 };   // Rally, Destroy, Info
            for (int t : BLD_TYPES_2) if (t == type) return new int[] { K3, K0 };       // Destroy, Info
        } catch (Throwable ignored) { }
        return null;
    }

    private void loadBuildIcons() {
        if (bldIconsLoaded) return;
        bldIconsLoaded = true;
        for (int i = 0; i < BLD_ICON_FILES.length; i++) {
            try {
                java.io.InputStream in = Host.openAsset(BLD_ICON_FILES[i]);
                try {
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inScaled = false;
                    bldIcon[i] = android.graphics.BitmapFactory.decodeStream(in, null, o);
                    HudOverlay.tryOneX(bldIcon[i], BLD_ICON_FILES[i]);
                } finally { in.close(); }
            } catch (Throwable t) { Host.reportError("bld-icon " + BLD_ICON_FILES[i], t); }
        }
    }

    /** Muat ikon menu perintah baru dari assets (sekali). */
    private void loadIcons() {
        if (iconsLoaded) return;
        iconsLoaded = true;
        for (int i = 0; i < ICON_FILES.length; i++) {
            try {
                java.io.InputStream in = Host.openAsset(ICON_FILES[i]);
                try {
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inScaled = false;
                    cmdIcon[i] = android.graphics.BitmapFactory.decodeStream(in, null, o);
                    HudOverlay.tryOneX(cmdIcon[i], ICON_FILES[i]);
                } finally { in.close(); }
            } catch (Throwable t) { Host.reportError("cmd-icon " + ICON_FILES[i], t); }
        }
    }
}
