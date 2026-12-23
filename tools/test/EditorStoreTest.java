import com.aowmaps.tool.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Test desktop editor tertanam (store + model), tanpa Android.
 * Seed tiruan = himpunan editable resource game disalin ke folder sementara, persis yang
 * MapSync.ensureSeeded() hasilkan. Pakai: EditorStoreTest <folder resource game>
 */
public class EditorStoreTest {
    static Path RES;
    static int pass, fail, syncs;

    static void ck(boolean c, String what) {
        if (c) { pass++; System.out.println("  ok   " + what); }
        else { fail++; System.out.println("  GAGAL " + what); }
    }

    static byte[] res(String n) throws IOException { return Files.readAllBytes(RES.resolve(n)); }

    /** Folder maps/ segar hasil seed tiruan + store-nya. */
    static EditorStore fresh() throws IOException {
        Path d = Files.createTempDirectory("aow2maps");
        try (DirectoryStream<Path> s = Files.newDirectoryStream(RES)) {
            for (Path f : s)
                if (Files.isRegularFile(f) && JarProject.isMapRes(f.getFileName().toString()))
                    Files.copy(f, d.resolve(f.getFileName().toString()));
        }
        Files.createDirectories(d.resolve("cc"));
        try (DirectoryStream<Path> s = Files.newDirectoryStream(RES.resolve("cc"))) {
            for (Path f : s) Files.copy(f, d.resolve("cc").resolve(f.getFileName().toString()));
        }
        Files.write(d.resolve(".seed"), new byte[]{1});
        Files.write(d.resolve(".sync"), new byte[]{2});
        return new EditorStore(d.toFile(), new Passability(res("d0"), res("ml")),
                new Runnable() { public void run() { syncs++; } });
    }

    static Map<String, byte[]> snap(EditorStore st) throws IOException { return st.readAll(); }

    static Set<String> diff(Map<String, byte[]> a, Map<String, byte[]> b) {
        Set<String> out = new TreeSet<String>();
        Set<String> k = new TreeSet<String>(a.keySet()); k.addAll(b.keySet());
        for (String x : k) if (!Arrays.equals(a.get(x), b.get(x))) out.add(x);
        return out;
    }

    static JarProject.Entry byFile(JarProject p, String f) {
        for (JarProject.Entry e : p.maps) if (e.campaign < 0 && e.file.equals(f)) return e;
        return null;
    }

    static JarProject.Entry k(JarProject p, int l) {
        for (JarProject.Entry e : p.maps) if (e.campaign == l) return e;
        return null;
    }

    static AowMap template(JarProject p) {
        for (JarProject.Entry e : p.maps) if (e.map.structured && e.map.briefing() != null) return e.map;
        throw new IllegalStateException("tidak ada template");
    }

    static int otherTile(AowMap m, int x, int y) { return (m.get(x, y) + 1) % 20; }

    public static void main(String[] a) throws Exception {
        RES = Paths.get(a.length > 0 ? a[0] : "app/src/main/resources");

        System.out.println("[muat + round-trip]");
        EditorStore st = fresh();
        JarProject p = st.load();
        Map<String, byte[]> disk0 = snap(st);
        ck(p.maps.size() == 37, "37 baris (K1..K7 + 30 custom), dapat " + p.maps.size());
        ck(k(p, 3).origBase == 3 && k(p, 4).origBase == 3, "K4/K5 berbagi m3");
        ck(p.randomSlot() == 0, "slot acak dikunci 0");
        int identik = 0, custom = 0;
        for (JarProject.Entry e : p.maps) if (e.campaign < 0) {
            custom++;
            if (Arrays.equals(e.map.toBytes(), disk0.get(e.file))) identik++;
        }
        ck(identik == custom, "map tak diubah byte-identik " + identik + "/" + custom);
        CampaignSet cs = CampaignSet.fromJar(p, new String[1]);
        ck(cs != null && cs.size() == 2 && cs.totalMissions() == 14, "CC 2 campaign / 14 misi");
        syncs = 0;
        ck(st.commitMaps(p) == null && st.commitCampaigns(p, cs) == null, "commit tanpa perubahan = sukses");
        ck(diff(disk0, snap(st)).isEmpty(), "commit tanpa perubahan tidak menyentuh disk: " + diff(disk0, snap(st)));
        ck(syncs == 0, "tanpa perubahan tidak memanggil sync");

        System.out.println("[edit satu map]");
        int v0 = p.version;
        JarProject.Entry m1 = byFile(p, "map1");
        int t = otherTile(m1.map, 2, 2); m1.map.set(2, 2, t);
        ck(st.commitMaps(p) == null, "commit edit map1");
        Set<String> d1 = diff(disk0, snap(st));
        ck(d1.equals(new TreeSet<String>(Arrays.asList("map1", "maps.idx"))), "hanya map1+maps.idx berubah: " + d1);
        ck(p.version == v0 + 1, "versi idx naik 1");
        ck(syncs == 1, "sync dipanggil sekali");
        JarProject p2 = st.load();
        ck(byFile(p2, "map1").map.get(2, 2) == t, "muat ulang: tile hasil edit ada");
        ck(st.commitMaps(p) == null && syncs == 1, "commit kedua tanpa edit = no-op");
        // ganti nama saja
        byFile(p, "map1").name = "Ford Baru";
        ck(st.commitMaps(p) == null, "commit rename");
        ck(diff(snap(st), snap(st)).isEmpty() && byFile(st.load(), "map1").name.equals("Ford Baru"), "rename persisten");

        System.out.println("[K4/K5 berbagi base]");
        st = fresh(); p = st.load(); disk0 = snap(st); v0 = p.version; syncs = 0;
        int t4 = otherTile(k(p, 3).map, 3, 3); k(p, 3).map.set(3, 3, t4);
        ck(st.commitMaps(p) == null, "commit terrain K4");
        Map<String, byte[]> dk = snap(st);
        ck(dk.containsKey("m6") && (dk.get("mi3")[0] & 255) == 6, "K4 dapat m6 sendiri");
        ck(Arrays.equals(dk.get("m3"), disk0.get("m3")) && Arrays.equals(dk.get("mi4"), disk0.get("mi4")), "K5/m3 tak berubah");
        ck(Arrays.equals(dk.get("maps.idx"), disk0.get("maps.idx")) && p.version == v0, "edit K saja: maps.idx/versi tak berubah");
        int t4b = otherTile(k(p, 3).map, 4, 4); k(p, 3).map.set(4, 4, t4b);
        ck(st.commitMaps(p) == null, "commit K4 kedua");
        ck(!snap(st).containsKey("m7"), "commit kedua tidak membuat m7 (baseline terupdate)");
        int t5 = otherTile(k(p, 4).map, 5, 5); k(p, 4).map.set(5, 5, t5);
        ck(st.commitMaps(p) == null, "commit terrain K5 sesudah K4 pisah");
        p2 = st.load();
        ck(k(p2, 3).map.get(3, 3) == t4 && k(p2, 3).map.get(4, 4) == t4b, "muat ulang K4 utuh");
        ck(k(p2, 4).map.get(5, 5) == t5, "muat ulang K5 utuh");
        ck(k(p2, 3).origBase != k(p2, 4).origBase, "base K4/K5 kini terpisah: " + k(p2, 3).origBase + "/" + k(p2, 4).origBase);

        System.out.println("[map baru, hapus, pakai ulang slot]");
        st = fresh(); p = st.load(); syncs = 0;
        JarProject.Entry nw = p.add("Uji Baru", AowMap.blank(40, 40, 0, template(p)));
        ck(nw.slot == 31 && nw.id == 32 && nw.file.equals("map32"), "map baru slot31/id32/map32, dapat " + nw.slot + "/" + nw.id + "/" + nw.file);
        ck(st.commitMaps(p) == null && snap(st).containsKey("map32"), "map32 di disk");
        p.remove(byFile(p, "map31"));
        p.remove(byFile(p, "map32"));
        ck(st.commitMaps(p) == null, "commit hapus");
        ck(!snap(st).containsKey("map31") && !snap(st).containsKey("map32"), "file terhapus tidak jadi hantu");
        ck(st.load().maps.size() == 36, "muat ulang 36 baris");
        JarProject.Entry re = p.add("Pakai Ulang", AowMap.blank(30, 30, 1, template(p)));
        ck(re.slot == 30 && re.file.equals("map31"), "slot bebas terkecil dipakai ulang: " + re.slot + "/" + re.file);
        ck(st.commitMaps(p) == null && byFile(st.load(), "map31").name.equals("Pakai Ulang"), "map pakai ulang persisten");
        boolean refused = false;
        try { p.remove(byFile(p, "map1")); } catch (IllegalStateException e) { refused = true; }
        ck(refused, "map stok id<=15 tidak bisa dihapus");

        System.out.println("[tidak valid = tidak terbit]");
        st = fresh(); p = st.load(); disk0 = snap(st); syncs = 0;
        AowMap big = AowMap.blank(120, 120, 0, template(p));
        for (int y = 0; y < 120; y++) for (int x = 0; x < 120; x++) big.set(x, y, (x + y) % 2 + 1);
        p.add("Raksasa", big);
        String err = st.commitMaps(p);
        ck(err != null && err.contains("20000"), "map >20000 ditolak: " + err);
        ck(diff(disk0, snap(st)).isEmpty() && syncs == 0, "disk utuh, sync tidak dipanggil");
        ck(byFile(p, "map32") != null, "in-memory tidak dibuang");
        p.remove(byFile(p, "map32"));
        cs = CampaignSet.fromJar(p, new String[1]);
        cs.add("Kosong", new CustomCampaign());
        err = st.commitCampaigns(p, cs);
        ck(err != null, "campaign kosong ditolak: " + err);
        ck(diff(disk0, snap(st)).isEmpty(), "cc lama di disk tetap yang dimainkan");
        ck(st.commitMaps(p) == null, "domain map tetap bisa simpan walau CC invalid");
        cs.remove(2);

        System.out.println("[CC 2->1, teks, hapus semua]");
        cs.items.get(0).cc.missions.get(0).title = "JUDUL BARU";
        ck(st.commitCampaigns(p, cs) == null, "commit judul misi");
        Set<String> dc = diff(disk0, snap(st));
        ck(dc.equals(Collections.singleton("cc/c")), "hanya cc/c berubah: " + dc);
        cs.remove(1);
        ck(st.commitCampaigns(p, cs) == null, "commit 2->1 campaign");
        Map<String, byte[]> d = snap(st);
        boolean ghost = false;
        for (String x : d.keySet()) if (x.equals("cc/i") || x.equals("cc/c2") || x.startsWith("cc/m2_")) ghost = true;
        ck(!ghost, "cc/i, cc/c2, cc/m2_* hilang semua");
        CampaignSet back = CampaignSet.fromJar(st.load(), new String[1]);
        ck(back != null && back.size() == 1 && back.totalMissions() == 10, "muat ulang 1 campaign/10 misi");
        ck(back.items.get(0).cc.missions.get(0).title.equals("JUDUL BARU"), "judul persisten");
        // misi kebesaran
        CampaignMission mm = cs.items.get(0).cc.missions.get(0);
        byte[] goodMap = mm.mapFile();
        AowMap big2 = AowMap.blank(120, 120, 0, template(p));
        for (int y = 0; y < 120; y++) for (int x = 0; x < 120; x++) big2.set(x, y, (x + y) % 2 + 1);
        mm.setMapFile(big2.toBytes());
        Map<String, byte[]> before = snap(st);
        ck(st.commitCampaigns(p, cs) != null && diff(before, snap(st)).isEmpty(), "peta misi kebesaran ditolak, disk utuh");
        mm.setMapFile(goodMap);
        cs.remove(0);
        ck(st.commitCampaigns(p, cs) != null && diff(before, snap(st)).isEmpty(), "hapus semua campaign tidak diterbitkan");

        System.out.println("[area kerja + Terapkan ke game]");
        EditorStore game = fresh(); File gameDir = game.dir();
        File stagingDir = Files.createTempDirectory("aow2staging").toFile();
        EditorStore.ensureStaging(gameDir, stagingDir);
        EditorStore staging = new EditorStore(stagingDir, new Passability(res("d0"), res("ml")), null);
        ck(diff(snap(game), snap(staging)).isEmpty(), "migrasi: area kerja = maps/ game");
        ck(staging.pendingDiff(gameDir).isEmpty(), "migrasi: tidak ada pending");
        p = staging.load(); Map<String, byte[]> game0 = snap(game);
        int tm = otherTile(byFile(p, "map1").map, 2, 2); byFile(p, "map1").map.set(2, 2, tm);
        ck(staging.commitMaps(p) == null, "save edit map1 ke area kerja");
        ck(diff(game0, snap(game)).isEmpty(), "save tanpa Terapkan: data game byte-identik");
        ck(staging.pendingDiff(gameDir).contains("map1"), "pending terdeteksi: " + staging.pendingDiff(gameDir));
        // buka-tutup editor: store baru dari folder yang sama, pending tetap ada
        EditorStore staging2 = new EditorStore(stagingDir, new Passability(res("d0"), res("ml")), null);
        ck(byFile(staging2.load(), "map1").map.get(2, 2) == tm, "pending persisten sesudah buka ulang");
        List<String> changed = staging.applyTo(gameDir);
        ck(changed.contains("map1") && byFile(game.load(), "map1").map.get(2, 2) == tm,
                "Terapkan: game berubah " + changed);
        ck(staging.pendingDiff(gameDir).isEmpty(), "sesudah Terapkan tidak ada pending");
        ck(staging.applyTo(gameDir).isEmpty(), "Terapkan kedua tanpa perubahan = no-op");
        // buang pending
        p = staging.load(); int tm2 = otherTile(byFile(p, "map1").map, 3, 3);
        byFile(p, "map1").map.set(3, 3, tm2);
        ck(staging.commitMaps(p) == null && !staging.pendingDiff(gameDir).isEmpty(), "pending kedua dibuat");
        EditorStore.discardStaging(gameDir, stagingDir);
        ck(staging.pendingDiff(gameDir).isEmpty()
                && byFile(staging.load(), "map1").map.get(3, 3) != tm2, "buang pending: area kerja = game lagi");
        // data tidak valid di area kerja (diutak-atik manual) ditolak saat Terapkan, game utuh
        game0 = snap(game);
        Files.write(new File(stagingDir, "map1").toPath(), new byte[30000]);
        boolean rejected = false;
        try { staging.applyTo(gameDir); } catch (IOException e) { rejected = true; }
        ck(rejected && diff(game0, snap(game)).isEmpty(), "Terapkan data tidak valid ditolak, game utuh");
        EditorStore.discardStaging(gameDir, stagingDir);
        ck(staging.pendingDiff(gameDir).isEmpty(), "sesudah buang, bersih lagi");

        System.out.println("[migrasi staging terputus dilanjutkan]");
        File staging3Dir = Files.createTempDirectory("aow2staging3").toFile();
        // Tiru ANR/tutup app di tengah migrasi pertama: sebagian berkas tersalin,
        // penanda .staging belum ada. Buka berikutnya harus melengkapi, bukan macet.
        Files.copy(new File(gameDir, "maps.idx").toPath(), new File(staging3Dir, "maps.idx").toPath());
        Files.copy(new File(gameDir, "map1").toPath(), new File(staging3Dir, "map1").toPath());
        EditorStore.ensureStaging(gameDir, staging3Dir);
        EditorStore staging3 = new EditorStore(staging3Dir, null, null);
        ck(diff(snap(game), snap(staging3)).isEmpty(), "migrasi terputus: area kerja lengkap = maps/ game");
        ck(new File(staging3Dir, EditorStore.STAGING_MARKER).isFile(), "migrasi terputus: penanda .staging tertulis");
        ck(staging3.pendingDiff(gameDir).isEmpty(), "migrasi terputus: tidak ada pending palsu");
        EditorStore.ensureStaging(gameDir, staging3Dir);
        ck(staging3.pendingDiff(gameDir).isEmpty(), "ensureStaging kedua = no-op");

        System.out.println("[area kerja rusak diperbaiki sendiri]");
        // Tiru berkas area kerja terpotong (migrasi terputus ANR): editor harus
        // tetap bisa dibuka dari data game yang sehat, area kerja lama dipindah
        // ke folder -rusak-, bukan dihapus dan bukan menggagalkan buka editor.
        File staging4Dir = Files.createTempDirectory("aow2staging4").toFile();
        EditorStore.ensureStaging(gameDir, staging4Dir);
        Files.write(new File(staging4Dir, "map1").toPath(), new byte[17]);
        EditorStore.LoadResult lr = EditorStore.loadStagingOrRepair(gameDir, staging4Dir, null);
        ck(lr.project.maps.size() == 37 && lr.warning != null,
                "area kerja rusak: editor tetap termuat dari data game + peringatan");
        ck(lr.store.pendingDiff(gameDir).isEmpty(), "area kerja hasil perbaikan = data game");
        boolean rusakAda = false;
        File[] saudara = staging4Dir.getParentFile().listFiles();
        if (saudara != null) for (File f : saudara)
            if (f.getName().startsWith(staging4Dir.getName() + "-rusak-")) rusakAda = true;
        ck(rusakAda, "area kerja lama dipindah ke folder -rusak-, tidak dihapus");
        EditorStore.LoadResult lr2 = EditorStore.loadStagingOrRepair(gameDir, staging4Dir, null);
        ck(lr2.warning == null && lr2.project.maps.size() == 37,
                "muat berikutnya bersih tanpa perbaikan lagi");

        System.out.println("[impor arsip + art game]");
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(bo);
        z.putNextEntry(new ZipEntry("classes.dex")); z.write(new byte[]{0}); z.closeEntry();
        for (Map.Entry<String, byte[]> e : disk0.entrySet()) {
            z.putNextEntry(new ZipEntry(e.getKey())); z.write(e.getValue()); z.closeEntry();
        }
        z.finish();
        JarProject imp = new JarProject(new ByteArrayInputStream(bo.toByteArray()));
        ck(imp.maps.size() == 37, "arsip APK impor terbaca 37 map");
        final Art art = new Art(res("i0"), res("d0"), res("ml"), new Art.Png() {
            public int[] decode(byte[] dd, int off, int len, int[] wh) throws IOException {
                java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(new ByteArrayInputStream(dd, off, len));
                if (im == null) throw new IOException("PNG gagal");
                wh[0] = im.getWidth(); wh[1] = im.getHeight();
                return im.getRGB(0, 0, wh[0], wh[1], null, 0, wh[0]);
            }
        });
        ck(art.tilesetCount() >= 2 && art.tile(0, 1) != null && art.tile(1, 1) != null,
                "i0/d0/ml game terkini terdekode (tileset " + art.tilesetCount() + ")");
        ck(art.kindImage(0) != null && art.object(0, 0) != null, "sprite bangunan/objek ada");

        System.out.println("\n" + pass + " lulus, " + fail + " gagal");
        if (fail > 0) System.exit(1);
    }
}
