package com.aowmaps;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;

import com.aowmaps.tool.CampaignSet;
import com.aowmaps.tool.EditorStore;
import com.aowmaps.tool.JarProject;
import com.aowmaps.tool.Passability;
import com.aowmod.gl.android.DifficultyConfig;
import com.aowmod.gl.android.Host;
import com.aowmod.gl.android.MapSync;
import com.aowmod.gl.android.Res;

/**
 * Keadaan editor tertanam antar-layar. Sumber data editor = AREA KERJA editor-maps/
 * (Host.dir("editor-maps")); game membaca maps/ yang terakhir diterapkan. Save editor
 * hanya menulis area kerja; tombol Terapkan ke game di menu awal (applyToGame) yang
 * mempublikasikannya ke maps/ + MapSync + difficulty.json. Art d0/i0/ml dari resource
 * game lewat Res.open. Tidak ada aset editor, tidak ada proyek JAR/APK yang dibuka.
 *
 * Proses mati saat editor di depan: static ini hilang, ensureLoaded() memuat ulang dari
 * editor-maps/ (perubahan tersimpan yang belum diterapkan tetap ada). Edit yang belum
 * disimpan di canvas hilang, tapi tidak pernah dikarang data kosong.
 */
final class Session {
    /** Map area kerja editor: K1..K7 + semua entri maps.idx dari folder editor-maps/. */
    static JarProject project;
    /** Satu peta misi Custom Campaign yang sedang diedit di canvas. */
    static JarProject direct;
    static EditorStore store;
    /** Pesan bila cc/* di maps/ tidak terbaca saat muat (ditampilkan sekali di daftar campaign). */
    static String campaignWarning;

    static com.aowmaps.tool.CustomCampaign campaign;
    static CampaignSet campaigns;
    static int campaignIdx;

    /** Kumpulan campaign; dibuat (satu campaign kosong) bila game belum punya cc/*. */
    static CampaignSet set() {
        if (campaigns == null) {
            campaigns = new CampaignSet();
            campaigns.items.add(new CampaignSet.Entry("",
                    campaign != null ? campaign : new com.aowmaps.tool.CustomCampaign()));
            campaignIdx = 0;
            campaign = campaigns.items.get(0).cc;
        }
        return campaigns;
    }

    static void select(int idx) {
        CampaignSet s = set();
        if (s.items.isEmpty()) { campaignIdx = 0; campaign = null; return; }
        if (idx < 0) idx = 0;
        if (idx >= s.items.size()) idx = s.items.size() - 1;
        campaignIdx = idx;
        campaign = s.items.get(idx).cc;
    }

    static void setCampaigns(CampaignSet s) {
        campaigns = s;
        select(0);
    }

    /** Ganti isi campaign yang sedang diedit tanpa mengubah nama dan urutan. */
    static void replaceCurrent(com.aowmaps.tool.CustomCampaign c) {
        CampaignSet s = set();
        if (s.items.isEmpty()) s.items.add(new CampaignSet.Entry("", c));
        else s.items.get(Math.min(campaignIdx, s.items.size() - 1)).cc = c;
        select(campaignIdx);
    }

    /** Snapshot "Buang" canvas; statis supaya bertahan saat activity dibuat ulang. */
    static JarProject.Entry snapEntry;
    static com.aowmaps.tool.AowMap snapMap;
    static String snapName;

    private static Context appCtx;
    private static final HashMap<String, byte[]> originals = new HashMap<String, byte[]>();
    private static byte[][] gameArt;
    private static ArtCache art;

    private Session() {}

    static void init(Context c) {
        if (appCtx == null) appCtx = c.getApplicationContext();
    }

    // ---------------------------------------------------------- muat async
    // Buka editor v0.1.4 ANR di HP: migrasi staging (salin 61 berkas + fsync
    // satu-satu di Android/data) + muat 37 map + diff pending dibaca berulang,
    // SEMUA di main thread sebelum frame pertama, jadi layar hitam + dialog
    // "isn't responding". Sekarang layar tampil dulu, kerja berat di thread ini.

    private static final java.util.concurrent.ExecutorService BG =
            java.util.concurrent.Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory() {
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "editor-load");
                    t.setDaemon(true);
                    return t;
                }
            });
    /** Kesalahan muat terakhir (null = bersih), dibaca callback UI. */
    static volatile String loadError;
    /** Peringatan muat terakhir (mis. area kerja rusak sudah diperbaiki), ditampilkan di menu awal. */
    static volatile String loadWarning;
    /** Tahap muat yang sedang jalan, untuk diagnostik di layar Memuat menu awal:
     *  bila buka editor macet lagi di HP, screenshot user menunjukkan tahap persisnya. */
    static volatile String loadStage = "belum mulai";
    static volatile long loadStartedAt;
    private static volatile boolean loading;

    private static void stage(String s) {
        loadStage = s;
        Host.log("editor: " + s);
    }

    /** Tumpukan kesalahan ringkas untuk ditampilkan di layar (bukan hanya pesan). */
    static String stackOf(Throwable t) {
        StringBuilder sb = new StringBuilder(String.valueOf(t));
        StackTraceElement[] st = t.getStackTrace();
        for (int i = 0; i < Math.min(st.length, 6); i++)
            sb.append("\n  ").append(st[i].getClassName()).append('.')
                    .append(st[i].getMethodName()).append(':').append(st[i].getLineNumber());
        return sb.toString();
    }

    static boolean isLoaded() { return project != null && store != null; }

    /**
     * Muat editor di thread latar; {@code ready} dipanggil di UI thread sesudahnya
     * (cek {@link #loadError}). Sudah termuat = ready langsung. Pemanasan ArtCache
     * dan cache pending jalan SESUDAH ready: menu awal tidak menunggu decode art /
     * diff folder, dua kerja yang dulu menahan callback (dan kartu Memuat) di
     * jalur kritis buka editor. Callback dijamin datang (finally), termasuk bila
     * muat melempar Error — tidak ada lagi kartu Memuat selamanya tanpa kabar.
     */
    static void ensureLoadedAsync(final android.app.Activity a, final Runnable ready) {
        if (isLoaded()) { loadError = null; ready.run(); return; }
        if (loading) {   // muat sedang jalan (mis. activity dibuat ulang): antre di belakangnya
            BG.execute(new Runnable() { public void run() {
                a.runOnUiThread(new Runnable() { public void run() { ensureLoadedAsync(a, ready); } });
            } });
            return;
        }
        loading = true;
        loadStartedAt = System.currentTimeMillis();
        BG.execute(new Runnable() { public void run() {
            String err;
            try {
                err = ensureLoaded(a);
            } catch (Throwable t) {
                err = "Map editor gagal dimuat di tahap \"" + loadStage + "\":\n" + stackOf(t);
            } finally {
                loading = false;
            }
            loadError = err;
            final boolean ok = err == null;
            if (!a.isFinishing())
                a.runOnUiThread(new Runnable() { public void run() { if (!a.isFinishing()) ready.run(); } });
            if (ok) {   // pemanasan sesudah menu awal tampil, bukan sebelum
                try { stage("memanaskan art"); art(project); } catch (Throwable ignored) { }
                try { stage("menghitung perubahan belum diterapkan"); computePending(); }
                catch (Throwable ignored) { }
                stage("siap");
            }
        } });
    }

    interface Done { void accept(String err); }

    /** Kerja berat (Terapkan/Buang/Pulihkan) di thread latar; done di UI thread. */
    static void runAsync(final android.app.Activity a, final java.util.concurrent.Callable<String> work,
                         final Done done) {
        BG.execute(new Runnable() { public void run() {
            String err;
            try { err = work.call(); }
            catch (Throwable t) { err = String.valueOf(t.getMessage() != null ? t.getMessage() : t); }
            final String e = err;
            if (!a.isFinishing())
                a.runOnUiThread(new Runnable() { public void run() { if (!a.isFinishing()) done.accept(e); } });
        } });
    }

    /**
     * Muat dari maps/ bila belum (atau sesudah proses mati). Mengembalikan null bila siap,
     * selain itu pesan kesalahan untuk ditampilkan — pemanggil finish bersih, jangan lanjut kosong.
     */
    static synchronized String ensureLoaded(Context c) {
        init(c);
        if (project != null && store != null) return null;
        loadWarning = null;
        try {
            stage("menentukan folder data");
            Host.initData(c);   // proses direkreasi dengan editor di depan: root data belum tentu terpilih
            stage("memastikan maps/ game ter-seed");
            MapSync.ensureSeeded();
            stage("memuat area kerja editor");
            // Migrasi alur lama + perbaikan diri: area kerja rusak diganti salinan
            // data game (lama dipindah ke editor-maps-rusak-<waktu>, tidak dihapus).
            EditorStore.LoadResult r = EditorStore.loadStagingOrRepair(
                    Host.dir("maps"), Host.dir("editor-maps"), passability(null));
            store = r.store;
            project = r.project;
            loadWarning = r.warning;
            stage("memuat daftar campaign");
            String[] err = new String[1];
            CampaignSet cs;
            try {
                cs = CampaignSet.fromJar(project, err);
            } catch (Throwable t) {
                // Campaign rusak tidak boleh menggagalkan seluruh editor:
                // menu awal tetap terbuka, peringatan tampil, Terapkan tetap
                // memvalidasi dari disk dan menolak bila campaign tidak valid.
                cs = null;
                err[0] = "Daftar campaign tidak terbaca: " + t;
            }
            campaignWarning = err[0];
            if (err[0] != null && loadWarning == null) loadWarning = err[0];
            campaigns = cs;                       // null = belum ada cc/*; set() membuat satu kosong
            campaign = null;
            campaignIdx = 0;
            if (cs != null) select(0);
            direct = null;
            snapEntry = null; snapMap = null; snapName = null;
            stage("siap");
            return null;
        } catch (Throwable t) {
            project = null;
            store = null;
            return "Map editor gagal dimuat di tahap \"" + loadStage + "\":\n" + stackOf(t);
        }
    }

    /** Buang keadaan in-memory dan muat ulang dari editor-maps/ (sesudah Pulihkan/Buang). */
    static synchronized String reload(Context c) {
        invalidatePending();
        project = null; store = null; campaigns = null; campaign = null; direct = null;
        snapEntry = null; snapMap = null; snapName = null;
        return ensureLoaded(c);
    }

    /** Simpan domain map ke area kerja editor (belum ke game). Null = tersimpan. */
    static String commitMaps() {
        if (store == null || project == null) return "Map editor belum dimuat";
        String err = store.commitMaps(project);
        invalidatePending();
        return err;
    }

    /** Simpan cc/* ke area kerja editor (belum ke game). Null = tersimpan. */
    static String commitCampaigns() {
        if (store == null) return "Map editor belum dimuat";
        String err = store.commitCampaigns(project, set());
        invalidatePending();
        return err;
    }

    // ---------------------------------------------------------- Terapkan ke game

    static java.io.File gameDir() { return Host.dir("maps"); }
    static java.io.File stagingDir() { return Host.dir("editor-maps"); }
    static java.io.File difficultyApplied() { return Host.rootFile("difficulty.json"); }
    static java.io.File difficultyPendingFile() { return Host.rootFile("difficulty.pending.json"); }

    // Cache pending: diff membaca dua folder penuh, jadi dihitung SEKALI di thread
    // latar (dulu refresh menu awal menghitungnya 4x di main thread). Cache dibuang
    // tiap ada yang menulis area kerja/difficulty/game.
    private static volatile java.util.List<String> cachedPendingFiles;
    private static volatile boolean cachedDifficultyPending;
    private static volatile boolean pendingCacheValid;

    static void invalidatePending() { pendingCacheValid = false; }
    static boolean pendingKnown() { return pendingCacheValid; }

    /** Hitung cache pending (thread latar / jalur Terapkan). */
    static synchronized void computePending() {
        java.util.List<String> f;
        try {
            f = store == null ? java.util.Collections.<String>emptyList()
                    : store.pendingDiff(gameDir());
        } catch (Throwable t) {
            f = java.util.Collections.singletonList("?(" + t.getMessage() + ")");
        }
        boolean d;
        try {
            DifficultyConfig applied = difficultyApplied().isFile()
                    ? DifficultyConfig.load(difficultyApplied()) : DifficultyConfig.defaults();
            DifficultyConfig pending = difficultyPendingFile().isFile()
                    ? DifficultyConfig.load(difficultyPendingFile()) : applied;
            d = !pending.sameAs(applied);
        } catch (Throwable t) {
            d = difficultyPendingFile().isFile();   // rusak: tampil pending, Terapkan akan menolak
        }
        cachedPendingFiles = f;
        cachedDifficultyPending = d;
        pendingCacheValid = true;
    }

    /** Hitung pending di latar lalu panggil done di UI (untuk refresh menu awal). */
    static void refreshPendingAsync(final android.app.Activity a, final Runnable done) {
        if (pendingCacheValid) { done.run(); return; }
        BG.execute(new Runnable() { public void run() {
            computePending();
            if (!a.isFinishing())
                a.runOnUiThread(new Runnable() { public void run() { if (!a.isFinishing()) done.run(); } });
        } });
    }

    /** File map/campaign area kerja yang beda dari game (menunggu Terapkan). Dari cache;
     *  cache kosong dihitung sinkron hanya untuk jalur Terapkan/konfirmasi (bukan refresh). */
    static java.util.List<String> pendingFiles() {
        if (!pendingCacheValid) computePending();
        return cachedPendingFiles;
    }

    /** True bila difficulty tersimpan di editor beda dari yang berlaku di game. */
    static boolean hasDifficultyPending() {
        if (!pendingCacheValid) computePending();
        return cachedDifficultyPending;
    }

    static boolean hasPending() { return !pendingFiles().isEmpty() || hasDifficultyPending(); }

    /** Ringkasan pending untuk dialog konfirmasi Terapkan. */
    static String pendingSummary() {
        java.util.List<String> f = pendingFiles();
        StringBuilder sb = new StringBuilder();
        if (!f.isEmpty()) {
            sb.append(f.size()).append(" berkas map/campaign berubah");
            int show = Math.min(f.size(), 6);
            sb.append(" (");
            for (int i = 0; i < show; i++) { if (i > 0) sb.append(", "); sb.append(f.get(i)); }
            if (f.size() > show) sb.append(", ...");
            sb.append(")");
        }
        if (hasDifficultyPending()) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("Difficulty berubah");
        }
        return sb.length() == 0 ? "Tidak ada perubahan yang belum diterapkan." : sb.toString();
    }

    /**
     * Terapkan semua perubahan tersimpan ke game. Validasi dulu semuanya (campaign
     * in-memory yang belum valid, area kerja, difficulty pending); bila ada yang
     * ditolak, TIDAK ada yang masuk dan perubahan editor tidak hilang. Sesudah
     * publikasikan maps/: MapSync (slot/cache/save terdampak) + difficulty.json.
     * Mengembalikan null bila berhasil, selain itu pesan penolakan/kegagalan.
     */
    static String applyToGame() {
        invalidatePending();
        if (store == null || project == null) return "Map editor belum dimuat";
        try {
            if (campaigns != null && !campaigns.items.isEmpty()) {
                java.util.List<String> e = campaigns.errors();
                if (!e.isEmpty()) return "Campaign belum valid: " + e.get(0)
                        + (e.size() > 1 ? " (+" + (e.size() - 1) + " masalah lain)" : "")
                        + ". Perbaiki dulu; belum ada yang diterapkan.";
            }
            String err = store.validateForApply(gameDir());
            if (err != null) return err;
            DifficultyConfig pendingDiff = null;
            if (difficultyPendingFile().isFile()) {
                try { pendingDiff = DifficultyConfig.load(difficultyPendingFile()); }
                catch (Throwable t) {
                    return "Difficulty tersimpan tidak valid (" + t.getMessage()
                            + "); belum ada yang diterapkan.";
                }
            }
            java.util.List<String> changed = store.applyTo(gameDir());
            if (pendingDiff != null && hasDifficultyPending()) {
                pendingDiff.save(difficultyApplied());
                difficultyPendingFile().delete();
            }
            if (!changed.isEmpty()) {
                MapSync.lastError = null;
                MapSync.syncAfterEditorSave();
                if (MapSync.lastError != null)
                    return "Sudah diterapkan ke folder maps/, tapi sinkronisasi ke game gagal: "
                            + MapSync.lastError;
            }
            Host.applyDifficulty();   // berlaku misi/load berikutnya
            return null;
        } catch (Throwable t) {
            return "Gagal menerapkan: " + (t.getMessage() != null ? t.getMessage() : t)
                    + ". Perubahan editor tidak hilang.";
        }
    }

    /** Buang perubahan belum diterapkan: area kerja + difficulty pending kembali ke game. */
    static String discardPending(Context c) {
        try {
            EditorStore.discardStaging(gameDir(), stagingDir());
            difficultyPendingFile().delete();
            return reload(c);
        } catch (Throwable t) {
            return "Gagal membuang perubahan: " + (t.getMessage() != null ? t.getMessage() : t);
        }
    }

    private static byte[] read(InputStream in) {
        if (in == null) return null;
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } catch (IOException e) {
            return null;
        } finally {
            try { in.close(); } catch (IOException ignored) { }
        }
    }

    /**
     * Resource ASLI dari APK (melewati maps/ dengan sengaja): sumber "map bawaan game" yang tetap
     * bersih sesudah map stok diedit. Nama tanpa garis miring awal, mis. "map1", "maps.idx".
     */
    static synchronized byte[] original(String name) {
        if (!originals.containsKey(name))
            originals.put(name, read(Session.class.getResourceAsStream("/" + name)));
        return originals.get(name);
    }

    /** {i0, d0, ml} game lewat Res.open (selalu dari APK; editor tidak pernah menulisnya). */
    static synchronized byte[][] gameFiles(JarProject p) {
        if (gameArt == null) {
            byte[] i0 = read(Res.open(Session.class, "/i0"));
            byte[] d0 = read(Res.open(Session.class, "/d0"));
            byte[] ml = read(Res.open(Session.class, "/ml"));
            if (i0 != null && d0 != null && ml != null) gameArt = new byte[][]{i0, d0, ml};
        }
        return gameArt;
    }

    static synchronized ArtCache art(JarProject p) {
        byte[][] g = gameFiles(p);
        if (g == null) return null;
        if (art == null) art = ArtCache.create(g[0], g[1], g[2]);
        return art;
    }

    static Passability passability(JarProject p) {
        byte[][] g = gameFiles(p);
        if (g == null) return null;
        try {
            return new Passability(g[1], g[2]);
        } catch (IOException ex) {
            return null;
        }
    }
}
