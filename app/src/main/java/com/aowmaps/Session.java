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
import com.aowmod.gl.android.Host;
import com.aowmod.gl.android.MapSync;
import com.aowmod.gl.android.Res;

/**
 * Keadaan editor tertanam antar-layar. Sumber data satu-satunya folder maps/ game
 * (Host.dir("maps"), di-seed MapSync); art d0/i0/ml dari resource game lewat Res.open.
 * Tidak ada aset editor, tidak ada proyek JAR/APK yang dibuka.
 *
 * Proses mati saat editor di depan: static ini hilang, ensureLoaded() memuat ulang dari
 * maps/ (yang sudah tersimpan memang di sana). Edit yang belum disimpan di canvas hilang,
 * tapi tidak pernah dikarang data kosong.
 */
final class Session {
    /** Map game: K1..K7 + semua entri maps.idx dari folder maps/. */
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

    /**
     * Muat dari maps/ bila belum (atau sesudah proses mati). Mengembalikan null bila siap,
     * selain itu pesan kesalahan untuk ditampilkan — pemanggil finish bersih, jangan lanjut kosong.
     */
    static synchronized String ensureLoaded(Context c) {
        init(c);
        if (project != null && store != null) return null;
        try {
            Host.initData(c);   // proses direkreasi dengan editor di depan: root data belum tentu terpilih
            MapSync.ensureSeeded();
            store = new EditorStore(Host.dir("maps"), passability(null), new Runnable() {
                public void run() { MapSync.syncAfterEditorSave(); }
            });
            project = store.load();
            String[] err = new String[1];
            CampaignSet cs = CampaignSet.fromJar(project, err);
            campaignWarning = err[0];
            campaigns = cs;                       // null = belum ada cc/*; set() membuat satu kosong
            campaign = null;
            campaignIdx = 0;
            if (cs != null) select(0);
            direct = null;
            snapEntry = null; snapMap = null; snapName = null;
            return null;
        } catch (Throwable t) {
            project = null;
            return "Map game tidak bisa dimuat: " + (t.getMessage() != null ? t.getMessage() : t);
        }
    }

    /** Buang keadaan in-memory dan muat ulang dari maps/ (sesudah Pulihkan map asli). */
    static synchronized String reload(Context c) {
        project = null; store = null; campaigns = null; campaign = null; direct = null;
        snapEntry = null; snapMap = null; snapName = null;
        return ensureLoaded(c);
    }

    /** Terbitkan domain map ke maps/ + sinkronkan ke game. Null = berlaku; selain itu pesan penolakan. */
    static String commitMaps() {
        if (store == null || project == null) return "Map game belum dimuat";
        MapSync.lastError = null;
        String err = store.commitMaps(project);
        return err != null ? err : syncError();
    }

    private static String syncError() {
        return MapSync.lastError == null ? null
                : "Tersimpan di folder maps, tapi sinkronisasi ke game gagal: " + MapSync.lastError;
    }

    /** Terbitkan cc/* + sinkronkan. Null = berlaku; selain itu kenapa belum berlaku. */
    static String commitCampaigns() {
        if (store == null) return "Map game belum dimuat";
        MapSync.lastError = null;
        String err = store.commitCampaigns(project, set());
        return err != null ? err : syncError();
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
