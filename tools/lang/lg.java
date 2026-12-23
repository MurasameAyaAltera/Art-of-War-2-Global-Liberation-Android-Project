// Pilihan bahasa (ENGLISH / INDONESIA). Pola sama dengan cht: flag open, ky(I)Z (tombol), pt(Graphics,Canvas) (gambar).
//  - Bahasa disimpan di RMS "aow2lang" (1 record, 1 byte: 0 = EN, 1 = ID). Default ENGLISH.
//  - dir(): folder resource teks game ("/0" = Inggris, "/1" = Indonesia). Dipanggil d.a(I)V (pemuat /s0, /t0, /d0).
//  - t(String): terjemah string bawaan kelas mod (sfx, cht, sted, zs, rmn, CCamp; semua LDC String dibungkus oleh LangPatch).
//    String yang tidak ada di tabel dikembalikan apa adanya, jadi nama RMS/path tidak berubah.
import java.util.Hashtable;
import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;
import javax.microedition.rms.RecordStore;

public class lg {
    static int lang = -1;          // -1 = belum dibaca
    static boolean open;
    static int sel;
    static Hashtable en2id, id2en;

    static final String[] PAIRS = {
        // sfx (ADVANCED SFX)
        "ADVANCED SFX", "SFX LANJUTAN", "OK: CHANGE", "OK: UBAH", "Destroy", "Hancur", "Unit Death", "Unit Mati",
        "SFX Player", "Pemutar SFX", "Music", "Musik", "OFF", "MATI", "ON", "HIDUP", "MED", "MED",
        // cht (CHEAT)
        "NOT IN MISSION", "BUKAN DALAM MISI", "5000 MONEY ADDED", "5000 UANG DITAMBAH", "CLOSE MENU TO WIN", "TUTUP MENU UNTUK MENANG",
        "CHEAT FAILED", "CHEAT GAGAL", "GOD MODE: ", "MODE DEWA: ", "OPEN MAP: ", "BUKA PETA: ", "5000 MONEY", "5000 UANG",
        "INSTANT WIN", "MENANG SEKETIKA", "OK: APPLY", "OK: TERAPKAN",
        // sted (STATUS MODIFIER)
        "PLAYER", "PEMAIN", "ENEMY", "MUSUH", "4 6: CHANGE", "4 6: UBAH", "DAMAGE", "SERANGAN", "SPEED", "KECEPATAN",
        // zs
        "AUTO SIEGE", "SIEGE OTOMATIS", "MANUAL SIEGE", "SIEGE MANUAL",
        // rmn (RANDOM MAP, CUSTOM CAMPAIGN, RECORD)
        "RANDOM MAP", "PETA ACAK", "RANDOM GENERATOR", "GENERATOR ACAK", "START", "MULAI", "SETTINGS", "PENGATURAN", "MAP SETTINGS", "PENGATURAN PETA",
        "CUSTOM CAMPAIGN", "KAMPANYE KUSTOM", "CONTINUE", "LANJUT", "NEW CAMPAIGN", "KAMPANYE BARU", " OF ", " DARI ",
        "RECORD", "REKOR", "ENEMY KILLS", "MUSUH MATI", "DESTROYED", "MENGHANCURKAN", "UNITS LOST", "UNIT HILANG",
        "TOTAL SCORE", "TOTAL SKOR", "PLAY TIME", "WAKTU BERMAIN",
        "Layout", "Tata letak", "Water", "Air", "Dirt", "Tanah", "Forest", "Hutan", "Mountain / Rock", "Gunung / Batu",
        "Enemy Buildings", "Bangunan Musuh",
        // CCamp
        "CAMPAIGN ", "KAMPANYE ", "NO CUSTOM CAMPAIGN", "TIDAK ADA KAMPANYE KUSTOM", "MAP LOAD ERROR", "GAGAL MUAT PETA",
        "EASY", "MUDAH", "HARD", "SULIT",
        // menu OPTIONS (Bridge.optName)
        "VIEW SMOOTH", "TAMPILAN HALUS", "VIEW SHARP", "TAMPILAN TAJAM",
    };
    // Teks Indonesia yang sudah ada di kelas rmn (RANDOM MAP SETTINGS) -> Inggris saat bahasa ENGLISH.
    static final String[] REV = {
        "Luas air di peta", "Water area on map", "AUTO: acak sendiri", "AUTO: random", "Luas tanah kosong", "Dirt area",
        "Kepadatan hutan", "Forest density", "Gunung dan batu", "Mountains and rock", "Jumlah bangunan", "Building count",
        "musuh: 1 sampai 100", "enemy: 1 to 100",
        // keterangan layout baris 0 (crk/RSet.hint, dibungkus lg.t di rmn.pt oleh RandomGeneratorPatch)
        "OFF: acak penuh", "OFF: fully random", "tanpa tata letak", "no layout",
        "RIVER: sungai", "RIVER: river", "tempat menyeberang", "with crossings",
        "MOUNTAIN: gunung", "MOUNTAIN: peaks", "lembah jalan rapi", "valleys, neat roads",
        "FOREST: hutan hijau", "FOREST: green forest", "jalan sempit pohon", "narrow tree paths",
        "DESERT: gurun pasir", "DESERT: sandy desert", "batu pohon mati", "rock, dead trees",
    };

    static int cur() { if (lang < 0) load(); return lang; }

    static void load() {
        lang = 0;
        try {
            RecordStore rs = RecordStore.openRecordStore("aow2lang", true);
            try {
                if (rs.getNumRecords() > 0) { byte[] b = rs.getRecord(1); if (b != null && b.length > 0 && b[0] == 1) lang = 1; }
            } finally { rs.closeRecordStore(); }
        } catch (Throwable t) { }
    }

    static void save() {
        try {
            RecordStore rs = RecordStore.openRecordStore("aow2lang", true);
            try {
                byte[] b = { (byte) lang };
                if (rs.getNumRecords() > 0) rs.setRecord(1, b, 0, 1); else rs.addRecord(b, 0, 1);
            } finally { rs.closeRecordStore(); }
        } catch (Throwable t) { }
    }

    /** Pengganti LDC "/0" di d.a(I)V: folder teks sesuai bahasa. */
    public static String dir() { return cur() == 1 ? "/1" : "/0"; }

    /** Nama item menu OPTIONS (id 103): hanya LANGUAGE / BAHASA (pilihan ENGLISH/INDONESIA muncul di dialog sesudah ditekan). */
    public static String name() { return cur() == 1 ? "BAHASA INDONESIA" : "LANGUAGE ENGLISH"; }

    /** Pengganti LDC String di kelas mod. */
    public static String t(String s) {
        if (s == null) return null;
        if (en2id == null) init();
        Object r = (cur() == 1 ? en2id : id2en).get(s);
        return r != null ? (String) r : s;
    }

    /** Nama item OPTIONS dari Bridge.optName: VIEW ... dan BRIGHT n. */
    public static String opt(String s) {
        if (cur() == 1 && s != null && s.startsWith("BRIGHT ")) return "TERANG " + s.substring(7);
        return t(s);
    }

    static synchronized void init() {
        Hashtable a = new Hashtable(), b = new Hashtable();
        for (int i = 0; i + 1 < PAIRS.length; i += 2) a.put(PAIRS[i], PAIRS[i + 1]);
        for (int i = 0; i + 1 < REV.length; i += 2) b.put(REV[i], REV[i + 1]);
        id2en = b; en2id = a;
    }

    /** Muat ulang teks game (/s0 /t0 /d0) sesuai bahasa sekarang: sama dengan loop di a.n()V. */
    static void reload() {
        try {
            Canvas c = sfx.cv;
            if (c instanceof a) { a ca = (a) c; for (int i = 0; i < 3; i++) ca.z.a(i); }
        } catch (Throwable t) { }
    }

    static void apply(int l) {
        if (l == cur()) return;
        lang = l;
        save();
        reload();
    }

    /** Pengganti sfx.op() untuk item id 103 (dari vw.go). */
    public static void go() { apply(1 - cur()); repaint(); }

    static void repaint() { if (sfx.cv != null) sfx.cv.repaint(); }

    /** Dipanggil dari cht.ky2. */
    public static boolean ky(int k) {
        if (!open) return false;
        if (k == 2 || k == 8) sel = 1 - sel;
        else if (k == 5 || k == 10) { open = false; apply(sel); }
        else if (k == 11) open = false;
        repaint();
        return true;
    }

    /** Dipanggil dari cht.pt2. */
    public static void pt(Graphics g, Canvas cv) {
        if (!open) return;
        a ca = (a) cv;
        int W = Bridge.dlgW(cv, true), H = cv.getHeight();
        int rh = 14, N = 2;
        int pw = W - 40; if (pw > 200) pw = 200;
        int ph = 21 + N * rh + 28;
        int x0 = (W - pw) / 2;
        int y0 = (H - ph) / 2;
        if (y0 + ph > H) y0 = H - ph;
        if (y0 < 0) y0 = 0;
        g.setClip(0, 0, W, H);
        g.setColor(1968176);  g.fillRect(x0, y0, pw, ph);
        g.setColor(8011716);  g.drawRect(x0, y0, pw - 1, ph - 1);
        g.setColor(4924552);  g.drawRect(x0 + 2, y0 + 2, pw - 5, ph - 5);
        g.fillRect(x0 + 8, y0 + 18, pw - 16, 1);
        sted.txt(ca, g, W / 2, y0 + 7, 1, cur() == 1 ? "BAHASA" : "LANGUAGE");
        int y = y0 + 21;
        for (int i = 0; i < N; i++) {
            if (i == sel) {
                g.setClip(0, 0, W, H);
                g.setColor(4924552);  g.fillRect(x0 + 6, y, pw - 12, rh - 1);
                g.setColor(14269439); g.drawRect(x0 + 6, y, pw - 13, rh - 2);
            }
            sted.txt(ca, g, W / 2, y + 3, 1, i == 0 ? "ENGLISH" : "INDONESIA");
            y += rh;
        }
        g.setClip(0, 0, W, H);
        g.setColor(4924552);  g.fillRect(x0 + 8, y + 2, pw - 16, 1);
        sted.txt(ca, g, W / 2, y + 7, 1, cur() == 1 ? "OK: UBAH" : "OK: CHANGE");
    }

    // Teks briefing/tujuan yang tertanam di berkas peta hasil RANDOM MAP (17 string, sama di semua template map1..15).
    // Kunci = teks Inggris persis (aowtool.AowMap.briefing()); string ke-16 (spasi) tidak diubah. ";&" = pindah baris.
    static final String[] MAPT = {
        "- Destroy the enemy base.", "- Hancurkan markas musuh.",
        "- Destroy the enemy base;&- All command centers must survive.", "- Hancurkan markas musuh;&- Semua Command Center harus bertahan.",
        "- Organize a defense;&- Hold out until reinforcements arrive.", "- Atur pertahanan;&- Bertahan sampai bala bantuan tiba.",
        "- Prevent the enemy from destroying Captain Rogers' base;&- Destroy the enemy bases.", "- Cegah musuh menghancurkan markas Kapten Rogers;&- Hancurkan markas-markas musuh.",
        "Captain on the line. Urgent message!", "Kapten menelepon. Pesan mendesak!",
        "Connect me immediately.", "Sambungkan saya segera.",
        "General, our base is under attack from two sides. We are cornered and cannot destroy the enemy alone. Please help us!",
        "Jenderal, markas kami diserang dari dua sisi. Kami terkepung dan tidak bisa menghancurkan musuh sendirian. Tolong bantu kami!",
        "Hold on, Captain! We will do everything possible to get you out of this hell!",
        "Bertahanlah, Kapten! Kami akan berusaha sekuat tenaga mengeluarkan Anda dari neraka itu!",
        "General! Enemy attacks are growing stronger. We will soon be unable to hold them back!",
        "Jenderal! Serangan musuh makin kuat. Sebentar lagi kami tak sanggup menahannya!",
        "It's rough for us too, but we will get you out! Hold on to the very end!",
        "Kami juga kesulitan, tetapi kami akan menyelamatkan Anda! Bertahanlah sampai akhir!",
        "You have saved us, General! We owe you our lives.",
        "Anda menyelamatkan kami, Jenderal! Kami berutang nyawa kepada Anda.",
        "No thanks needed, Captain. The Confederation owes you just as much! You risked your life and your people's lives again and again.",
        "Tak perlu berterima kasih, Kapten. Confederation berutang sebanyak itu kepada Anda! Berkali-kali Anda mempertaruhkan nyawa Anda dan anak buah Anda.",
        "Senator, our column was advancing to the target when the vanguard reported sudden enemy forces. We are surrounded and attacked from all sides. We must set up a base and defend ourselves. Send reinforcements now! We cannot handle this alone.",
        "Senator, pasukan kami sedang maju ke sasaran ketika barisan depan melaporkan pasukan musuh yang muncul tiba-tiba. Kami terkepung dan diserang dari segala arah. Kami harus mendirikan markas dan bertahan. Kirim bala bantuan sekarang! Kami tak sanggup sendirian.",
        "Sending reinforcements immediately, General! Hold on.", "Bala bantuan segera dikirim, Jenderal! Bertahanlah.",
        "General, reinforcements have arrived, but the enemy assault is not letting up.", "Jenderal, bala bantuan sudah tiba, tetapi serangan musuh tidak mereda.",
        "No matter, we can handle it now!", "Tidak masalah, sekarang kami sanggup menghadapinya!",
    };

    /** Terjemahkan briefing peta hasil RANDOM MAP saat bahasa INDONESIA. Gagal/di luar batas ukuran -> peta asli dikembalikan. */
    public static byte[] fm(byte[] b) {
        if (b == null || cur() != 1) return b;
        try {
            aowtool.AowMap m = aowtool.AowMap.parse(b);
            java.util.List l = m.briefing();
            if (l == null) return b;
            Hashtable h = new Hashtable();
            for (int i = 0; i + 1 < MAPT.length; i += 2) h.put(MAPT[i], MAPT[i + 1]);
            java.util.ArrayList o = new java.util.ArrayList();
            int n = 0;
            for (int i = 0; i < l.size(); i++) {
                String s = (String) l.get(i), r = (String) h.get(s);
                if (r != null) n++;
                o.add(r != null ? r : s);
            }
            if (n == 0 || m.setBriefing(o) != null) return b;
            byte[] x = m.toBytes();
            return x != null && x.length <= 19900 ? x : b;
        } catch (Throwable t) { return b; }
    }
}
