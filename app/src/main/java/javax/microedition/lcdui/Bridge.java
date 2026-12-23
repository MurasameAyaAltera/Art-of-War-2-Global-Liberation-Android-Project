package javax.microedition.lcdui;

/** Public entry points for the Android host (the MIDP callbacks are protected). */
public final class Bridge {
    private Bridge() { }

    // ---- Viewport dinamis (Tahap 3): jumlah baris peta terlihat, diset GameView sebelum game dimulai.
    // Dibaca bytecode game lewat GETSTATIC (tools/RowsPatch.java). Default = 240x320 asli.
    public static int mapCols = 8, viewW = 240, bufW = 270, colsPlus1 = 9, colsPlus2 = 10, colsPlus3 = 11, midX = 120;   // landscape (tools/ColsPatch): lebar peta dinamis
    public static int mapRows = 16, viewH = 320, bufH = 340, rowsPlus1 = 17, rowsPlus2 = 18, midY = 160, softY = 305;
    /** y (koordinat buffer) sisi atas progress bar loading; diisi Image.replacementBg dari garis grid bg_loading. 16 baris asli: 312. */
    public static int loadBarY = 312;
    /** Bar loading lebar (tools/LoadBarPatch): X kiri (koordinat buffer) dan lebar total bar, mengikuti sayap GLOBAL pada bg_loading. Diisi Image.replacementBg; loadBarWide=false -> bar asli 100x5. */
    public static int loadBarX = 85, loadBarW = 100;
    public static volatile boolean loadBarWide = false;
    public static final int LOAD_BAR_H = 15, LOAD_BAR_B = 3;   // tinggi total 3x bar asli (5 px); tebal bingkai 3 px
    /** Pengganti Graphics.fillRect di a.b(I)V (5 segmen bar: bingkai h=5, jalur h=3, 3 baris isi h=1 selebar kemajuan 0..98). Memetakan bar asli 100x5 ke bar lebar 3x tinggi. */
    public static void loadRect(Graphics g, int x, int y, int w, int h) {
        if (!loadBarWide) { g.fillRect(x, y, w, h); return; }
        int b = LOAD_BAR_B, inW = loadBarW - 2 * b, dy = y - loadBarY;
        if (h == 5) g.fillRect(loadBarX, loadBarY, loadBarW, LOAD_BAR_H);
        else if (h == 3) g.fillRect(loadBarX + b, loadBarY + b, inW, 9);
        else {
            int fw = Math.min(inW, (w * inW + 49) / 98);
            if (fw > 0) g.fillRect(loadBarX + b, loadBarY + 3 * dy, fw, 3);
        }
    }
    /** true sejak boot dan tiap latar loading (/l2) dibuat, sampai layar globe (menu) pertama tampil: GameView menampilkannya selebar viewport (bukan strip 240 px letterbox). */
    public static volatile boolean loadingScr = true;   // true sejak boot (splash /l0 /l1 juga selebar viewport)
    /** Set jumlah baris peta terlihat (mis. 26 untuk layar 20:9). Panggil SEBELUM startApp(). */
    /** HUD bawah baru (overlay Android) aktif: HUD lama (sprite 134/144) tidak digambar saat mode peta. Lihat tools/HudHidePatch. */
    public static volatile boolean hudNew = true;
    /** true setelah e.f() (Pause/Info) memanggil hudSpriteY; false lagi saat frame peta (eQ 1). Membatasi overlay HUD eQ 0 ke layar Pause/Info saja. */
    public static volatile boolean pauseHud;
    private static java.lang.reflect.Field hudEq;
    private static Class<?> hudEqCls;
    /** Dipanggil e.a(Z)V sebagai argumen y sprite HUD bawah: viewH normal; viewH+4000 (terpotong) bila mode peta atau Peta Besar (a.eQ == 1 atau 2) dan hudNew. */
    public static int hudSpriteY() {
        if (!hudNew) return viewH;
        try {
            Displayable d = Display.cur;
            if (d == null) return viewH;
            Class<?> c = d.getClass();
            if (c != hudEqCls) { hudEqCls = c; hudEq = null; try { hudEq = c.getDeclaredField("eQ"); hudEq.setAccessible(true); } catch (Throwable t) { hudEq = null; } }
            if (hudEq == null) return viewH;
            byte q = hudEq.getByte(d);
            if (q == 0) pauseHud = true; else if (q == 1) pauseHud = false;   // pauseHud: e.f() (Pause/Info) sedang tampil -> overlay HUD baru boleh digambar di eQ 0
            return q == 0 || q == 1 || q == 2 ? viewH + 4000 : viewH;   // Pause (0), peta (1), Peta Besar (2): HUD baru (overlay)
        } catch (Throwable t) { return viewH; }
    }


    /** Menu CUSTOM GAME > MAP EDITOR, baris 3 (tools/EditorMenuPatch: rmn.newGame). Tidak memblokir:
     *  host menandai guard lalu membuka EditorHomeActivity di UI thread. Stub simulator hanya mencatat. */
    public static void openEditor() { com.aowmod.gl.android.Host.openEditor(); }

    /** Navigasi daftar menu mod (tools/NavClampPatch): berhenti di ujung seperti menu bawaan, tidak berputar. key 8 = bawah, selain itu atas. */
    public static int navClamp(int cur, int key, int n) {
        if (n <= 0) return 0;
        return key == 8 ? Math.min(cur + 1, n - 1) : Math.max(cur - 1, 0);
    }

    // ---- Dialog mod (ADVANCED SFX = sfx.pt, MAP SETTINGS = rmn.pt) di layar globe: lihat tools/DlgWidePatch.
    /** true bila dialog mod menggambar di frame ini (diisi dlgW; GameView menurunkannya sebelum paint dan membacanya sesudah). Dialog tidak ikut zoom 135%. */
    public static volatile boolean dlgDrawn;
    private static java.lang.reflect.Field dlgFA, dlgFDM, dlgFEQ;
    private static Class<?> dlgCls;
    /**
     * Lebar yang dipakai dialog mod untuk memusatkan kotaknya (pengganti Canvas.getWidth). Layar globe (eQ 0 + e.dm) ditampilkan sebagai strip 240 px
     * di tengah viewport lebar, jadi dialog harus terpusat di 240; latar dunia (Pause > Options) selebar viewport -> lebar penuh.
     */
    public static int dlgW(Canvas c, boolean dialog) {
        int w = c.getWidth();
        if (dialog) dlgDrawn = true;   // false = panel RANDOM MAP (rmn.pt jalur umum): tetap zoom 135%
        try {
            Class<?> k = c.getClass();
            if (k != dlgCls) {
                dlgCls = k; dlgFA = null;
                dlgFEQ = k.getDeclaredField("eQ"); dlgFEQ.setAccessible(true);
                dlgFA = k.getDeclaredField("A"); dlgFA.setAccessible(true);
                dlgFDM = dlgFA.getType().getDeclaredField("dm"); dlgFDM.setAccessible(true);
            }
            if (dlgFA == null) return w;
            Object e = dlgFA.get(c);
            if (e != null && dlgFEQ.getByte(c) == 0 && dlgFDM.getBoolean(e)) return Math.min(w, 240);
        } catch (Throwable t) { dlgFA = null; }
        return w;
    }

    /** true bila MAP SETTINGS terbuka (rmn.mode == 2, sama dengan syarat di rmn.pt). Gagal baca -> false (ukuran asli). */
    public static boolean mapSettingsOpen(Class<?> canvas) {
        try {
            java.lang.reflect.Field f = Class.forName("rmn", false, canvas.getClassLoader()).getDeclaredField("mode");
            f.setAccessible(true);
            return f.getInt(null) == 2;
        } catch (Throwable t) { return false; }
    }

    // ---- Popup dalam misi (dialog, Objectives, Pause, menu bangunan) digambar ke lapisan terpisah lalu diperbesar 135% (tools/PopupZoomPatch).
    public static final float POPUP_ZOOM = 1.35f;   // sama dengan panel Menu Utama (GameView.MENU_ZOOM)
    /** true selagi game menggambar popup: Graphics mengalihkan gambar ke buffer dunia ke lapisan popup. Hanya thread game. */
    static volatile boolean popupOn;
    private static java.lang.reflect.Field popDm, popAl, popAp;
    private static void popupFields(Object e) throws Exception {
        if (popDm != null) return;
        Class<?> k = e.getClass();
        popAl = k.getDeclaredField("aL"); popAl.setAccessible(true);
        popAp = k.getDeclaredField("aP"); popAp.setAccessible(true);
        popDm = k.getDeclaredField("dm"); popDm.setAccessible(true);
    }
    /** Popup di e.f()V: hanya yang berlatar dunia (Pause, submenu, dialog). Latar bola dunia sudah diperbesar oleh GameView. */
    public static void popupBeginMenu(Object e) {
        try { popupFields(e); popupOn = !popDm.getBoolean(e); } catch (Throwable t) { popupOn = false; }
    }
    /** Popup di peta (e.a(Z)V). aL 145 = menu perintah unit (kotak HUD), tidak diperbesar. */
    public static void popupBeginMap(Object e) {
        try { popupFields(e); popupOn = popAp.getShort(e) >= 0 || popAl.getShort(e) != 145; } catch (Throwable t) { popupOn = false; }
    }
    public static void popupEnd() { popupOn = false; }

    // ---- Teks glyph diperbesar (panel CHEAT, tools/cht/cht.java): selama aktif, Graphics.drawRegion dari lembar font
    // game (123x36) diskalakan textZoomK terhadap titik tengah (textZoomCX, textZoomCY) koordinat buffer.
    // Hanya dipasang cht.pt mengelilingi satu baris teks lalu dimatikan; teks lain tidak terpengaruh.
    public static volatile float textZoomK = 1f;
    public static volatile int textZoomCX, textZoomCY;
    public static void textZoom(int cx, int cy, float k) { textZoomCX = cx; textZoomCY = cy; textZoomK = k; }
    public static void textZoomOff() { textZoomK = 1f; }

    // ---- HUD atas (minimap + unit/listrik/uang) = satu panggilan e.a(133,0,0,1,0) di e.a(Z)V; dibungkus hudTopBegin/End (tools/HudTopZoomPatch)
    // supaya Graphics menggambarnya ke lapisan terpisah, lalu GameView memperbesarnya 135% terhadap pojok kiri-atas viewport.
    public static final float HUD_TOP_ZOOM = 1.35f;
    /** true selagi game menggambar HUD atas. Hanya thread game. */
    static volatile boolean hudTopOn;
    public static void hudTopBegin() { Graphics.hudFresh(); hudTopOn = true; }
    public static void hudTopEnd() { hudTopOn = false; }
    /** true bila dialog mod yang digambar saat paint sedang terbuka (game tidak menggambar ulang buffer, jadi lapisan popup lama harus disembunyikan). */
    public static boolean modOverlayOpen(Class<?> canvas) {
        for (String n : new String[] { "sfx", "cht", "sted" }) {
            try {
                java.lang.reflect.Field f = Class.forName(n, false, canvas.getClassLoader()).getDeclaredField("open");
                f.setAccessible(true);
                if (f.getBoolean(null)) return true;
            } catch (Throwable ignored) { }
        }
        return false;
    }

    // ---- Kursor panah + angka kuning jumlah unit (e.W()V) disembunyikan di mode peta bila HUD baru aktif (tools/CursorHidePatch); angka tampil di kotak unit HUD (HudOverlay.unitBox).
    private static java.lang.reflect.Field curEq;
    private static Class<?> curEqCls;
    private static java.lang.reflect.Method curO;
    private static Class<?> curOCls;
    /** true bila kursor/angka bawaan game harus disembunyikan: hudNew dan a.eQ == 1 (mode peta) atau 2 (Peta Besar). */
    public static boolean hideMapCursor() {
        if (!hudNew) return false;
        try {
            Displayable d = Display.cur;
            if (d == null) return false;
            Class<?> c = d.getClass();
            if (c != curEqCls) { curEqCls = c; curEq = null; try { curEq = c.getDeclaredField("eQ"); curEq.setAccessible(true); } catch (Throwable t) { curEq = null; } }
            int m = curEq != null ? curEq.getByte(d) : -1; return m == 0 || m == 1;   // 0 = Pause/menu, 1 = peta (kursor & angka disembunyikan); 2 (Peta Besar) dikembalikan: e.o() menulis state e.gZ/e.ha, jadi melewatinya merusak bingkai
        } catch (Throwable t) { return false; }
    }
    /** Pengganti INVOKESPECIAL e.o(IIIII)V pada dua situs kursor di e.W()V. */
    public static void cursorDraw(Object e, int a, int b, int c, int d, int f) {
        if (hideMapCursor()) return;
        try {
            Class<?> k = e.getClass();
            if (k != curOCls) { curOCls = k; curO = k.getDeclaredMethod("o", int.class, int.class, int.class, int.class, int.class); curO.setAccessible(true); }
            curO.invoke(e, a, b, c, d, f);
        } catch (Throwable t) { }
    }
    /** Dipasang setelah BALOAD e.ev[0][50] (jumlah unit terseleksi) di e.W()V: 0 bila disembunyikan, sehingga angka kuning tidak digambar. */
    public static int hideCount(int v) { return hideMapCursor() ? 0 : v; }

    /** Pengganti e.c(Graphics,IIII)V pada klip tepi atas/bawah bingkai Peta Besar (BigMapFrameShiftPatch): geser x sebesar -Q seperti sprite ubin. */
    public static void tileClipH(Graphics g, int x, int y, int w, int h) { g.setClip(x - com.aowmod.gl.android.PanCam.frameQ(), y, w, h); }
    /** Idem untuk tepi kiri/kanan: geser y sebesar -R. */
    public static void tileClipV(Graphics g, int x, int y, int w, int h) { g.setClip(x, y - com.aowmod.gl.android.PanCam.frameR(), w, h); }

    // ---- Peta Besar: zoom ke-3 "pas" (tools/BigMapFitPatch). Level: 1 (-), 2, PAS (+ sekali lagi). Skala pas = fitN/fitD px per petak (pecahan). ----
    /** true = zoom pas aktif; e.eZ dipaksa 1 (loop gambar melangkah per sel), pemetaan petak<->piksel lewat zdiv/zpan/zcur/cell. */
    public static boolean fitOn;
    static int fitN = 1, fitD = 1, fitForceK = 0;
    /** Lebar/tinggi sel (satu petak) yang sedang digambar e.X()V; bukan pas: sama dengan e.eZ. */
    public static int cw = 1, rh = 1;
    /** Uji (simulator): paksa skala pas = k piksel per petak (bilangan bulat); 0 = normal. */
    public static void fitForce(int k) { fitForceK = k; }
    /** Isi panel Peta Besar terbesar (px, tanpa bingkai 5 px per sisi). Portrait 240: 200x280 (asli game). Landscape: bingkai berhenti 80 px dari tepi kiri/kanan
     *  (minimap kiri-atas, kotak unit kanan-atas) dan 37 px dari tepi atas/bawah (bar HUD) = garis merah. */
    public static int capW() { return viewW > 240 ? viewW - 170 : 200; }
    public static int capH() { return viewW > 240 ? viewH - 84 : 280; }
    public static void fitPrep(int g, int h) {
        int w = capW(), t = capH();
        if (fitForceK > 0) { fitN = fitForceK; fitD = 1; }
        else if (g <= 0 || h <= 0) { fitN = 1; fitD = 1; }
        else if ((long) w * h <= (long) t * g) { fitN = w; fitD = g; }   // peta lebar: lebar menyentuh batas kiri/kanan
        else { fitN = t; fitD = h; }                                      // peta tinggi: tinggi menyentuh batas atas/bawah
        if (fitOn && fitN <= 2 * fitD) fitOn = false;                      // pas tidak lebih besar dari zoom 2 (peta sangat besar): tidak dipakai
    }
    /** Pengganti (fZ+1)/2 di e.D()V: abs 1 = tombol -, 2 = tombol +. Mengembalikan eZ baru (pas = 1 dengan fitOn). */
    public static int zoomStep(int abs, int ez, int g, int h) {
        fitPrep(g, h);
        if (abs >= 2) {
            if (fitOn) return 1;
            if (ez >= 2 && fitN > 2 * fitD) { fitOn = true; return 1; }
            return 2;
        }
        if (fitOn) { fitOn = false; return 2; }
        return 1;
    }
    public static void zoomReset() { fitOn = false; }
    /** a / eZ : petak yang memuat piksel a (relatif panel). */
    public static int zdiv(int a, int z) { return fitOn ? (int) ((long) a * fitD / fitN) : a / z; }
    /** t * eZ : ukuran/posisi t petak dalam piksel; pas: dibulatkan ke atas = batas kiri petak t (konsisten dgn zdiv dan cell). */
    public static int zpan(int t, int z) { return fitOn ? (int) (((long) t * fitN + fitD - 1) / fitD) : t * z; }
    /** Posisi kursor Peta Besar: normal t*eZ; pas: tengah sel. */
    public static int zcur(int t, int z) { return fitOn ? (zpan(t, 1) + zpan(t + 1, 1)) / 2 : t * z; }
    /** Lebar/tinggi sel yang dimulai di piksel off (relatif panel): normal eZ; pas: sampai batas petak berikutnya. */
    public static int cell(int off, int z) {
        if (!fitOn) return z;
        int t = (int) ((long) off * fitD / fitN);
        return Math.max(1, (int) (((long) (t + 1) * fitN + fitD - 1) / fitD) - off);
    }
    public static void cellW(int off, int z) { cw = cell(off, z); }
    public static void cellH(int off, int z) { rh = cell(off, z); }

    /** Garis silang kursor Peta Besar: sprite 2032 hanya 400x400 (garis +-200 px dari kursor); di panel pas yang lebih lebar garis disambung sampai tepi panel
     *  (putih, alpha 0,7 seperti sprite). sx,sy = argumen x,y sprite; px,py,pw,ph = panel; ep,eq = e.eP/e.eQ. Hanya saat pas. */
    public static void crossExtend(Graphics g, int sx, int sy, int px, int py, int pw, int ph, int ep, int eq) {
        if (!fitOn) return;
        sx--; sy--;                                                          // sprite 2032 punya offset (-1,-1)
        int ox = 15 + ep - com.aowmod.gl.android.PanCam.frameQ(), oy = 10 + eq - com.aowmod.gl.android.PanCam.frameR();
        int lx = sx + 200 + ox, ly = sy + 200 + oy;                        // garis tegak x=lx, garis datar y=ly (buffer)
        int l = 15 + ep + px, t = 10 + eq + py, r = l + pw, b = t + ph;    // panel di buffer (sama dgn klip e.c)
        int sl = sx + ox, st = sy + oy;                                    // sprite menutup [sl, sl+400) x [st, st+400)
        int[] line = new int[Math.max(pw, ph)];
        java.util.Arrays.fill(line, 0xB2FFFFFF);
        if (ly >= t && ly < b) {
            if (sl > l) g.drawRGB(line, 0, pw, l, ly, Math.min(sl, r) - l, 1, true);
            if (sl + 400 < r) g.drawRGB(line, 0, pw, Math.max(sl + 400, l), ly, r - Math.max(sl + 400, l), 1, true);
        }
        if (lx >= l && lx < r) {
            if (st > t) g.drawRGB(line, 0, 1, lx, t, 1, Math.min(st, b) - t, true);
            if (st + 400 < b) g.drawRGB(line, 0, 1, lx, Math.max(st + 400, t), 1, b - Math.max(st + 400, t), true);
        }
    }

    /** Tengah horizontal kotak menu e.f()V (tools/PauseWidePatch): latar dunia (dm false: Pause, dialog, Info) = midX; latar bola dunia (menu utama, kartu misi) = 120. */
    public static int menuX(boolean globe) { return globe ? 120 : midX; }
    /** Teks e.h(): dipakai popup peta (eQ 1) dan layar menu (eQ 0). 120 hanya di layar latar bola dunia (eQ 0 + dm) dan Peta Besar (eQ 2). */
    public static int textX(boolean globe, byte eq) { return eq == 2 || (eq == 0 && globe) ? 120 : midX; }
    public static int menuDx(boolean globe) { return globe ? 0 : midX - 120; }

    /** Landscape: jumlah kolom peta terlihat (8 = portrait asli). Panggil SEBELUM startApp (bersama setRows). */
    public static void setCols(int cols) {
        mapCols = cols; viewW = cols * 30; bufW = (cols + 1) * 30; colsPlus1 = cols + 1; colsPlus2 = cols + 2; colsPlus3 = cols + 3; midX = viewW / 2;   // midX: tengah horizontal popup (tools/PopupXPatch)
        Display.W = viewW;
    }

    public static void setRows(int rows) {
        mapRows = rows; viewH = rows * 20; midY = rows * 10; softY = rows * 20 - 15; bufH = (rows + 1) * 20; rowsPlus1 = rows + 1; rowsPlus2 = rows + 2;
        Display.H = viewH;   // tinggi canvas mengikuti viewport (layar non-peta di-letterbox oleh GameView)
    }

    public static Displayable current() { return Display.cur; }
    /** Cek dulu, hapus hanya bila true: "d = dirty; dirty = false" menimpa permintaan repaint game yang masuk di sela baca dan tulis (permintaan hilang -> a.p() menunggu paint yang tidak pernah jalan). */
    public static boolean takeRepaint() { if (!Display.dirty) return false; Display.dirty = false; return true; }
    /** Ada permintaan repaint yang belum diambil thread render? (dibaca StallWatch) */
    public static boolean repaintPending() { return Display.dirty; }
    /** Cacah paint game yang selesai (dibaca StallWatch). */
    public static long paintCount() { return Display.paintSeq; }
    public static void requestRepaint() { Display.dirty = true; }
    private static volatile boolean overlayDirty;
    /** Minta tampil ulang gambar terakhir + overlay Android TANPA frame game (a.paint() mereset Q/R -> dunia bergeser bila kamera tidak di tepi petak). */
    public static void requestOverlay() { overlayDirty = true; }
    public static boolean takeOverlay() { if (!overlayDirty) return false; overlayDirty = false; return true; }
    // ---- repaint tambahan yang aman: dijalankan THREAD GAME lewat jalur repaint normal (paint -> frameHook memasang Q/R lagi), saat game tidur ----
    private static volatile boolean safePending;
    /** Minta satu repaint tambahan; thread game melakukannya sendiri di sela tidur (tidak menangkap frame setengah jadi dan Q/R kamera tetap benar). */
    public static void requestSafeRepaint() { safePending = true; wakeIdle(); }
    /** Jalankan r di thread game, tepat setelah update frame berikutnya (aman terhadap state game). */
    public static void postGame(Runnable r) { Display.gameTasks.add(r); }
    public static Object lock() { return Display.lock; }
    /** Thread render memanggil ini tepat setelah Canvas.paint() game selesai: game (yang menunggu di repaint()) boleh lanjut. */
    public static void setSnap(Image src, Image dst, int q, int r) { Display.snapSrc = src; Display.snapDst = dst; Display.snapQ = q; Display.snapR = r; Display.snapArm = Display.snapHits; Display.showArm = Display.showHits; }
    public static int snapHits() { return Display.snapHits; }
    public static int showHits() { return Display.showHits; }
    public static void paintDone() { Display.paintDone(); }
    public static void setRenderThread(Thread t) { Display.renderThread = t; }
    /** Hook per frame di thread game (setelah paint, sebelum gambar frame berikutnya). */
    public static void setFrameHook(Runnable r) { Display.frameHook = r; }

    /** Pengisi waktu tidur game: dipakai untuk frame tambahan saat kamera digeser (gerak 60 fps, bukan 20 fps milik game). */
    public interface Idle {
        boolean active();
        /** Boleh menggambar satu frame tambahan; budgetMs = sisa waktu tidur game. Harus tidur sendiri bila tidak menggambar. */
        void frame(long budgetMs);
    }
    private static volatile Idle idle;
    private static final Object idleMon = new Object();
    public static void setIdle(Idle i) { idle = i; }
    /** Bangunkan thread game yang sedang tidur (misalnya jari mulai menggeser peta). */
    public static void wakeIdle() { synchronized (idleMon) { idleMon.notifyAll(); } }

    /**
     * Pengganti a.a(long) milik game (patch jar, lihat tools/PatchSleep.java): tidur ms milidetik (minimal 1), tetapi bila
     * Idle aktif, waktu tidurnya dipakai untuk menggambar frame tambahan. Logika game tetap berjalan pada kecepatan aslinya
     * karena total waktu tidur tidak berubah.
     */
    public static void sleep(long ms) {
        boolean prof = profEnter(ms);
        if (prof) beatNs = System.nanoTime();
        try { sleep0(ms); } finally { if (prof) { pLastExit = System.nanoTime(); beatNs = pLastExit; } }
    }

    // ---- profiler beban logika game (thread game): waktu kerja di antara dua panggilan sleep = biaya satu putaran loop game ----
    /** Denyut thread game (nanoTime saat masuk/keluar sleep terakhir); dibaca StallWatch. */
    public static volatile long beatNs;
    private static long pLastExit, pWinStart, pSumWork, pMaxWork, pSumReq;
    private static int pN, pLateN;
    private static Thread pThread;
    /** Hasil jendela 1 detik terakhir (dibaca thread render untuk overlay): putaran/dtk, kerja rata-rata & maks (us), telat (permintaan tidur <= 0), tidur rata-rata (ms). */
    /** Thread game yang sedang diprofil (untuk sampler tumpukan di overlay); null bila belum ada. */
    public static Thread profThread() { return pThread; }
    public static volatile int profLoops, profWorkAvgUs, profWorkMaxUs, profLate, profReqAvgMs;
    /** true bila pemanggil adalah thread game yang diprofil (thread render dan thread lain diabaikan). */
    private static boolean profEnter(long reqMs) {
        long now = System.nanoTime();
        Thread cur = Thread.currentThread();
        if (cur == Display.renderThread) return false;
        if (pThread != null && pThread != cur && pThread.isAlive()) return false;   // hanya satu thread (thread game pertama) yang diprofil
        if (pThread != cur) {                              // thread game: naikkan prioritas sekali saja
            pThread = cur;
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY); } catch (Throwable ignored) { }
            pLastExit = 0; pWinStart = now; pN = 0; pLateN = 0; pSumWork = pMaxWork = pSumReq = 0;
        }
        if (pLastExit != 0) {
            long w = now - pLastExit;
            if (w < 5000000000L) { pSumWork += w; if (w > pMaxWork) pMaxWork = w; pN++; pSumReq += Math.max(reqMs, 0); if (reqMs <= 0) pLateN++; }
        }
        if (now - pWinStart >= 1000000000L) {
            int n = Math.max(pN, 1);
            profLoops = pN; profWorkAvgUs = (int) (pSumWork / n / 1000L); profWorkMaxUs = (int) (pMaxWork / 1000L);
            profLate = pLateN; profReqAvgMs = (int) (pSumReq / n);
            pWinStart = now; pN = 0; pLateN = 0; pSumWork = pMaxWork = pSumReq = 0;
        }
        return true;
    }

    private static void sleep0(long ms) {
        if (ms <= 0) ms = 1;
        Idle f = idle;
        if (f == null) { try { Thread.sleep(ms); } catch (InterruptedException e) { } return; }
        long end = System.nanoTime() + ms * 1000000L;
        try {
            for (;;) {
                long left = (end - System.nanoTime()) / 1000000L;
                if (left <= 0) return;
                if (f.active()) { f.frame(left); continue; }
                if (safePending && Thread.currentThread() != Display.renderThread) { safePending = false; Display.repaintFromGame(); continue; }
                synchronized (idleMon) { if (!f.active() && !safePending) idleMon.wait(left); }
            }
        } catch (InterruptedException e) { }
    }
    /** Posisi gambar unit untuk animasi 60 fps (tools/UnitSmoothPatch, lihat UnitSmooth). */
    public static int unitX(int sx, int off, int id) { return com.aowmod.gl.android.UnitSmooth.x(sx, off, id); }
    public static int unitY(int sy, int off, int id) { return com.aowmod.gl.android.UnitSmooth.y(sy, off, id); }

    public static int width() { return Display.W; }
    public static int height() { return Display.H; }
    public static Graphics createGraphics(android.graphics.Canvas c, int w, int h) { return new Graphics(c, w, h); }
    public static void resetGraphics(Graphics g) { g.reset(); }

    public static void paint(Canvas c, Graphics g) { c.paint(g); }
    public static void keyPressed(Canvas c, int k) { c.keyPressed(k); }
    public static void keyReleased(Canvas c, int k) { c.keyReleased(k); }
    public static void pointerPressed(Canvas c, int x, int y) { c.pointerPressed(x, y); }
    public static void pointerDragged(Canvas c, int x, int y) { c.pointerDragged(x, y); }
    public static void pointerReleased(Canvas c, int x, int y) { c.pointerReleased(x, y); }
    public static void showNotify(Canvas c) { c.showNotify(); }
    public static void hideNotify(Canvas c) { c.hideNotify(); }

    // ---- Menu OPTIONS: VIEW SMOOTH/SHARP + BRIGHT n (tools/OptViewPatch; id 123/124). GameView membaca, menyimpan ke SharedPreferences. ----
    public static volatile boolean viewSharp = false;
    public static volatile int gainSmooth = 115, gainSharp = 100;   // persen terang peta per mode
    public static volatile boolean viewDirty = false;
    public static String optName(int id) {
        if (id == 100) return viewSharp ? "VIEW SHARP" : "VIEW SMOOTH";
        return "BRIGHT " + (viewSharp ? gainSharp : gainSmooth);
    }
    public static void optGo(int id) {
        if (id == 100) viewSharp = !viewSharp;
        else if (viewSharp) gainSharp = gainSharp >= 140 ? 90 : gainSharp + 5;
        else gainSmooth = gainSmooth >= 140 ? 90 : gainSmooth + 5;
        viewDirty = true;
    }
}
