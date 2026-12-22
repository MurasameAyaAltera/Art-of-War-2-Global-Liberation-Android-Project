package com.aowmod.gl.android;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pengaturan Difficulty (14 parameter x 5 level), murni Java tanpa Android supaya
 * bisa diuji desktop (tools/test/DifficultyTest.java).
 *
 * Sumber parameter, batas aman, preset Rebalance, dan format JSON
 * "aow2-difficulty/1" dari script Python user (tools/aow2_difficulty.py).
 * Nilai BAWAAN di sini BUKAN preset "current" script: zd.class jar kita (s6l)
 * ternyata sudah lebih ringan dari JAR EN yang diuji script (mis. Impossible
 * HP musuh 150 bukan 400, tanpa one-hit, jeda gelombang 1000 bukan 187).
 * Bawaan = nilai zd s6l persis, supaya tanpa berkas pengaturan perilaku game
 * tidak berubah sama sekali.
 *
 * Runtime: pengaturan hidup di difficulty.json di root data
 * (Android/data/com.aowmod.gl.android/files/difficulty.json, sejajar rms/ dan
 * maps/ — bukan di maps/ karena bukan map). Host memasangnya ke zd.T
 * (int[70], urutan PARAMS x LEVELS, pct1 disimpan x10) saat boot dan saat
 * kembali dari editor, jadi berlaku mulai misi/load berikutnya, tidak
 * mengubah misi yang sedang berjalan. Berkas rusak/di luar batas aman ->
 * bawaan s6l, game tidak crash.
 */
public final class DifficultyConfig {
    public static final String FORMAT = "aow2-difficulty/1";
    public static final String[] LEVELS = {"Easy", "Normal", "Hard", "Ultimate", "Impossible"};

    /** kind: 0=int, 1=pct1 (1 desimal), 2=bool. lo/hi dalam satuan tampil. */
    public static final class Param {
        public final String key, label, group, help;
        public final int kind;
        public final double lo, hi, step;
        Param(String key, String label, String group, int kind, double lo, double hi, double step, String help) {
            this.key = key; this.label = label; this.group = group; this.kind = kind;
            this.lo = lo; this.hi = hi; this.step = step; this.help = help;
        }
    }

    public static final Param[] PARAMS = {
        new Param("enemy_hp_percent", "HP musuh", "Musuh", 0, 10, 1000, 5,
            "HP musuh dalam persen. 400 = musuh butuh 4x lebih banyak damage."),
        new Param("enemy_production_time_percent", "Waktu produksi musuh", "Musuh", 1, 5, 500, 2.5,
            "Waktu produksi musuh, persen (lebih kecil = lebih cepat). Hasil akhir dibatasi 1..127."),
        new Param("enemy_army_limit_percent", "Batas pasukan musuh", "Musuh", 0, 10, 1000, 5,
            "Pengali batas jumlah pasukan musuh dan ukuran gelombang, persen. Hasil dibatasi 127."),
        new Param("player_damage_percent", "Damage ke pemain", "Pemain", 0, 10, 1000, 5,
            "Damage yang diterima unit pemain, persen. Diabaikan bila mode satu tembakan aktif."),
        new Param("player_one_hit_mode", "Mode satu tembakan", "Pemain", 2, 0, 1, 1,
            "Aktif = setiap tembakan ke unit pemain mengurangi setengah HP unit (tipe 0-5 dan 14 langsung mati), berapa pun damage-nya."),
        new Param("player_production_time_percent", "Waktu produksi pemain", "Pemain", 1, 5, 1000, 2.5,
            "Waktu produksi pemain, persen (lebih besar = lebih lambat). Hasil akhir dibatasi 1..127."),
        new Param("player_income_percent", "Pemasukan pemain", "Pemain", 0, 1, 500, 5,
            "Pemasukan uang berkala pemain, persen. Setiap pemasukan minimal 1."),
        new Param("player_army_limit_percent", "Batas pasukan pemain", "Pemain", 0, 10, 300, 5,
            "Pengali batas pasukan sisi pemain, persen."),
        new Param("player_army_limit_min", "Batas bawah pasukan pemain", "Pemain", 0, 1, 20, 1,
            "Batas bawah pengali pasukan sisi pemain (skala 10 = 1x)."),
        new Param("ai_wave_pause_ticks", "Jeda gelombang AI", "AI", 0, 30, 5000, 10,
            "Jeda antar gelombang serangan AI (tick). Lebih kecil = lebih sering."),
        new Param("ai_special_pause_ticks", "Jeda kemampuan khusus AI", "AI", 0, 40, 2000, 10,
            "Jeda kemampuan khusus AI (tick). Easy tetap 800 di dalam game (nilai Easy diabaikan). Di bawah 40 sebagian kemampuan tidak aktif."),
        new Param("ai_special_level", "Level kemampuan khusus AI", "AI", 0, 0, 9, 1,
            "Peluang AI memakai kemampuan khusus: ambang = 2*(level+1) dari 10. Level 4 ke atas = hampir selalu."),
        new Param("mission_bonus_percent", "Bonus misi", "Lainnya", 0, 0, 300, 5,
            "Seberapa besar bonus bawaan misi ikut diperhitungkan. 100 = penuh."),
        new Param("score_percent", "Skor akhir", "Lainnya", 0, 10, 1000, 5,
            "Pengali skor akhir, persen."),
    };

    /** Urutan tabel zd.T mengikuti urutan PARAMS script Python (bukan urutan tampil di atas). */
    private static final String[] ZD_ORDER = {
        "enemy_hp_percent", "player_damage_percent", "player_one_hit_mode",
        "enemy_production_time_percent", "player_production_time_percent",
        "player_income_percent", "ai_wave_pause_ticks", "ai_special_pause_ticks",
        "ai_special_level", "mission_bonus_percent", "enemy_army_limit_percent",
        "player_army_limit_percent", "player_army_limit_min", "score_percent"};

    /** Nilai mentah per parameter (urutan ZD_ORDER) x level; pct1 x10. Bawaan = zd s6l persis. */
    private static final int[][] DEFAULT_RAW = {
        {100, 110, 125, 135, 150},        // enemy_hp_percent
        {100, 110, 125, 135, 150},        // player_damage_percent
        {0, 0, 0, 0, 0},                  // player_one_hit_mode
        {1000, 875, 750, 700, 700},       // enemy_production_time_percent
        {1000, 1000, 1000, 1000, 1000},   // player_production_time_percent
        {100, 100, 100, 100, 100},        // player_income_percent
        {1500, 1312, 1125, 1100, 1000},   // ai_wave_pause_ticks
        {800, 500, 300, 250, 250},        // ai_special_pause_ticks
        {1, 2, 3, 4, 5},                  // ai_special_level
        {0, 50, 100, 150, 200},           // mission_bonus_percent
        {100, 100, 100, 100, 100},        // enemy_army_limit_percent
        {100, 100, 100, 100, 100},        // player_army_limit_percent
        {1, 1, 1, 1, 1},                  // player_army_limit_min
        {50, 75, 100, 125, 150},          // score_percent
    };

    /** Preset Rebalance script Python (Impossible berat tapi bisa dimenangkan). */
    private static final int[][] REBALANCE_RAW = {
        {100, 110, 125, 150, 200},
        {100, 110, 125, 150, 200},
        {0, 0, 0, 0, 0},
        {1000, 900, 750, 550, 350},
        {1000, 1000, 1000, 1000, 1250},
        {100, 100, 100, 100, 75},
        {1500, 1250, 1000, 750, 500},
        {800, 500, 350, 250, 150},
        {1, 2, 3, 4, 5},
        {0, 50, 100, 150, 100},
        {100, 100, 100, 125, 200},
        {100, 100, 100, 100, 100},
        {1, 1, 1, 1, 1},
        {50, 75, 100, 125, 150},
    };

    /** Nilai tampil [level][param tampil]. */
    public final double[][] v = new double[LEVELS.length][PARAMS.length];

    private DifficultyConfig() { }

    public static Param param(String key) {
        for (Param p : PARAMS) if (p.key.equals(key)) return p;
        return null;
    }

    private static int displayIndex(String key) {
        for (int i = 0; i < PARAMS.length; i++) if (PARAMS[i].key.equals(key)) return i;
        return -1;
    }

    private static DifficultyConfig fromRaw(int[][] raw) {
        DifficultyConfig c = new DifficultyConfig();
        for (int zi = 0; zi < ZD_ORDER.length; zi++) {
            Param p = param(ZD_ORDER[zi]);
            int di = displayIndex(ZD_ORDER[zi]);
            for (int lvl = 0; lvl < LEVELS.length; lvl++)
                c.v[lvl][di] = p.kind == 1 ? raw[zi][lvl] / 10.0 : raw[zi][lvl];
        }
        return c;
    }

    public static DifficultyConfig defaults() { return fromRaw(DEFAULT_RAW); }
    public static DifficultyConfig rebalance() { return fromRaw(REBALANCE_RAW); }

    public DifficultyConfig copy() {
        DifficultyConfig c = new DifficultyConfig();
        for (int i = 0; i < LEVELS.length; i++) System.arraycopy(v[i], 0, c.v[i], 0, PARAMS.length);
        return c;
    }

    public boolean sameAs(DifficultyConfig o) {
        for (int i = 0; i < LEVELS.length; i++)
            for (int j = 0; j < PARAMS.length; j++)
                if (v[i][j] != o.v[i][j]) return false;
        return true;
    }

    public boolean levelChangedFromDefault(int lvl) {
        DifficultyConfig d = defaults();
        for (int j = 0; j < PARAMS.length; j++) if (v[lvl][j] != d.v[lvl][j]) return true;
        return false;
    }

    /** Tabel mentah zd.T: 14 parameter (urutan script) x 5 level, pct1 x10. */
    public int[] flatten() {
        int[] t = new int[ZD_ORDER.length * LEVELS.length];
        for (int zi = 0; zi < ZD_ORDER.length; zi++) {
            Param p = param(ZD_ORDER[zi]);
            int di = displayIndex(ZD_ORDER[zi]);
            for (int lvl = 0; lvl < LEVELS.length; lvl++)
                t[zi * LEVELS.length + lvl] = p.kind == 1
                        ? (int) Math.round(v[lvl][di] * 10) : (int) Math.round(v[lvl][di]);
        }
        return t;
    }

    /** Daftar masalah; kosong = valid. Batas aman script ditegakkan. */
    public List<String> validate() {
        List<String> errs = new ArrayList<String>();
        for (int lvl = 0; lvl < LEVELS.length; lvl++) {
            for (int j = 0; j < PARAMS.length; j++) {
                Param p = PARAMS[j];
                double x = v[lvl][j];
                if (p.kind == 2) {
                    if (x != 0 && x != 1) errs.add(LEVELS[lvl] + " / " + p.key + ": harus true atau false");
                    continue;
                }
                if (Double.isNaN(x) || Double.isInfinite(x)) {
                    errs.add(LEVELS[lvl] + " / " + p.key + ": harus angka");
                    continue;
                }
                if (p.kind == 0 && x != Math.floor(x))
                    errs.add(LEVELS[lvl] + " / " + p.key + ": harus bilangan bulat (nilai " + fmt(x) + ")");
                if (p.kind == 1 && Math.abs(x * 10 - Math.round(x * 10)) > 1e-6)
                    errs.add(LEVELS[lvl] + " / " + p.key + ": maksimal 1 angka desimal (nilai " + fmt(x) + ")");
                if (x < p.lo || x > p.hi)
                    errs.add(LEVELS[lvl] + " / " + p.key + ": " + fmt(x)
                            + " di luar batas aman " + fmt(p.lo) + ".." + fmt(p.hi));
            }
        }
        return errs;
    }

    public static String fmt(double x) {
        if (x == Math.floor(x)) return Long.toString((long) x);
        String s = Double.toString(Math.round(x * 10) / 10.0);
        return s;
    }

    // ------------------------------------------------------------------ JSON

    /** Bentuk ekspor yang sama dengan script Python (to_display). */
    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"_format\": \"").append(FORMAT).append("\",\n");
        sb.append("  \"_catatan\": \"Edit nilai saja. Kunci berawalan _ diabaikan saat import. ")
          .append("Import boleh parsial: tulis hanya level/parameter yang mau diubah.\",\n");
        sb.append("  \"_bantuan\": {");
        for (int j = 0; j < PARAMS.length; j++) {
            if (j > 0) sb.append(", ");
            sb.append('"').append(PARAMS[j].key).append("\": \"").append(esc(PARAMS[j].help)).append('"');
        }
        sb.append("}");
        for (int lvl = 0; lvl < LEVELS.length; lvl++) {
            sb.append(",\n  \"").append(LEVELS[lvl]).append("\": {");
            boolean first = true;
            for (String key : ZD_ORDER) {
                Param p = param(key);
                double x = v[lvl][displayIndex(key)];
                if (!first) sb.append(", ");
                first = false;
                sb.append('"').append(key).append("\": ");
                if (p.kind == 2) sb.append(x != 0 ? "true" : "false");
                else sb.append(fmt(x));
            }
            sb.append("}");
        }
        sb.append("\n}\n");
        return sb.toString();
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * Gabungkan JSON (boleh parsial, format script) ke salinan base.
     * Melempar IllegalArgumentException dengan pesan jelas bila tidak valid;
     * base tidak diubah.
     */
    public static DifficultyConfig fromJson(String text, DifficultyConfig base) {
        Object doc = new Json(text).parse();
        if (!(doc instanceof Map)) throw new IllegalArgumentException("JSON harus berupa objek");
        DifficultyConfig c = base.copy();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) doc).entrySet()) {
            String key = String.valueOf(e.getKey());
            if (key.startsWith("_")) continue;
            int lvl = -1;
            for (int i = 0; i < LEVELS.length; i++)
                if (LEVELS[i].equalsIgnoreCase(key)) lvl = i;
            if (lvl < 0) throw new IllegalArgumentException(
                    "level tidak dikenal: " + key + " (harus salah satu dari Easy, Normal, Hard, Ultimate, Impossible)");
            if (!(e.getValue() instanceof Map))
                throw new IllegalArgumentException("isi level " + LEVELS[lvl] + " harus berupa objek");
            for (Map.Entry<?, ?> pe : ((Map<?, ?>) e.getValue()).entrySet()) {
                String pk = String.valueOf(pe.getKey());
                if (pk.startsWith("_")) continue;
                Param p = param(pk);
                if (p == null) throw new IllegalArgumentException(
                        "parameter tidak dikenal: " + LEVELS[lvl] + " / " + pk);
                Object val = pe.getValue();
                if (p.kind == 2) {
                    if (val instanceof Boolean) c.v[lvl][displayIndex(pk)] = (Boolean) val ? 1 : 0;
                    else if (val instanceof Number && (((Number) val).doubleValue() == 0
                            || ((Number) val).doubleValue() == 1))
                        c.v[lvl][displayIndex(pk)] = ((Number) val).doubleValue();
                    else throw new IllegalArgumentException(
                            LEVELS[lvl] + " / " + pk + ": harus true atau false");
                } else {
                    if (!(val instanceof Number))
                        throw new IllegalArgumentException(LEVELS[lvl] + " / " + pk + ": harus angka");
                    c.v[lvl][displayIndex(pk)] = ((Number) val).doubleValue();
                }
            }
        }
        List<String> errs = c.validate();
        if (!errs.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String s : errs) { if (sb.length() > 0) sb.append('\n'); sb.append(s); }
            throw new IllegalArgumentException(sb.toString());
        }
        return c;
    }

    /** Parser JSON minimal (objek/string/angka/bool/null/array). */
    private static final class Json {
        private final String s;
        private int i;
        Json(String s) { this.s = s == null ? "" : s; }
        Object parse() {
            Object o = value();
            ws();
            if (i != s.length()) throw new IllegalArgumentException("JSON tidak valid di posisi " + i);
            return o;
        }
        private void ws() { while (i < s.length() && s.charAt(i) <= ' ') i++; }
        private Object value() {
            ws();
            if (i >= s.length()) throw new IllegalArgumentException("JSON terpotong");
            char c = s.charAt(i);
            if (c == '{') {
                i++;
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                ws();
                if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    ws();
                    String k = string();
                    ws();
                    if (i >= s.length() || s.charAt(i) != ':')
                        throw new IllegalArgumentException("JSON tidak valid: ':' diharapkan di posisi " + i);
                    i++;
                    m.put(k, value());
                    ws();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                    throw new IllegalArgumentException("JSON tidak valid di posisi " + i);
                }
            }
            if (c == '[') {
                i++;
                List<Object> l = new ArrayList<Object>();
                ws();
                if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    l.add(value());
                    ws();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                    throw new IllegalArgumentException("JSON tidak valid di posisi " + i);
                }
            }
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw new IllegalArgumentException("JSON tidak valid di posisi " + i);
            try { return Double.valueOf(s.substring(start, i)); }
            catch (NumberFormatException e) {
                throw new IllegalArgumentException("angka JSON tidak valid: " + s.substring(start, i));
            }
        }
        private String string() {
            if (i >= s.length() || s.charAt(i) != '"')
                throw new IllegalArgumentException("JSON tidak valid: string diharapkan di posisi " + i);
            i++;
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\' && i < s.length()) {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n': sb.append('\n'); break;
                        case 't': sb.append('\t'); break;
                        case 'r': sb.append('\r'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'u':
                            if (i + 4 > s.length()) throw new IllegalArgumentException("escape \\u terpotong");
                            sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: sb.append(e);
                    }
                } else sb.append(c);
            }
            throw new IllegalArgumentException("string JSON terpotong");
        }
    }

    // ---------------------------------------------------------------- berkas

    public static String readText(File f) throws java.io.IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[(int) Math.min(Math.max(f.length(), 0), 1 << 20)];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            return new String(b, 0, n, "UTF-8");
        } finally { in.close(); }
    }

    /** Tulis atomik (tmp + rename + sync), pola DataRoot.writeText. */
    public void save(File f) throws java.io.IOException {
        List<String> errs = validate();
        if (!errs.isEmpty()) throw new IllegalArgumentException(errs.get(0));
        File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(toJson().getBytes("UTF-8"));
            out.getFD().sync();
        } finally { out.close(); }
        if (!tmp.renameTo(f)) {
            f.delete();
            if (!tmp.renameTo(f)) throw new java.io.IOException("rename " + tmp + " gagal");
        }
    }

    /** Muat dari berkas; tidak ada = bawaan. Rusak/di luar batas = lempar. */
    public static DifficultyConfig load(File f) throws java.io.IOException {
        if (f == null || !f.isFile()) return defaults();
        return fromJson(readText(f), defaults());
    }

    /**
     * Pasang ke zd.T game (refleksi: zd di default package jar). Jar lama tanpa
     * zd.T (sebelum s6m) -> false, game jalan dengan nilai bawaan jar itu.
     */
    public boolean applyToGame() {
        try {
            Class<?> zd = Class.forName("zd");
            java.lang.reflect.Field t = zd.getField("T");
            t.setAccessible(true);   // zd package-private di jar
            t.set(null, flatten());
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Boot/resume: berkas rusak -> bawaan s6l, tidak pernah crash. Kembalikan pesan log. */
    public static String applyFromFile(File f) {
        try {
            DifficultyConfig c = load(f);
            boolean ok = c.applyToGame();
            return "difficulty: " + (f != null && f.isFile() ? "dari " + f.getName() : "bawaan s6l")
                    + (ok ? "" : " (jar tanpa zd.T, diabaikan)");
        } catch (Throwable e) {
            defaults().applyToGame();
            return "difficulty: berkas rusak (" + e.getMessage() + "), pakai bawaan s6l";
        }
    }
}
