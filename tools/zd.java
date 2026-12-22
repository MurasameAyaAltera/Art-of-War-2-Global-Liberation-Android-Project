/** Difficulty game (default package, ikut jar game) — versi s6m yang bisa diatur.
 *
 *  Dipasang oleh DifficultyPatch SEKALI di atas s6l, menggantikan zd.class lama.
 *  Metode dan rumusnya PERSIS zd s6l (yang setara build_zd script Python user
 *  tools/aow2_difficulty.py, kecuali hit() sudah adaptasi limit-100: pembagi
 *  tim 100 bukan 50, h.F short[], offset 4623/3216 — menimpa zd dengan hasil
 *  build_zd script akan merusak itu, jangan).
 *
 *  Bedanya: tabel per level yang dulu string konstanta charAt kini int[70] T
 *  (14 parameter urutan script x 5 level Easy..Impossible, pct1 x10), diisi
 *  host Android dari difficulty.json (DifficultyConfig.applyToGame) saat boot
 *  dan saat kembali dari Map Editor. Nilai awal T = tabel zd s6l persis
 *  (lebih ringan dari preset "current" script: Impossible HP 150, tanpa
 *  one-hit, jeda gelombang 1000, dst), jadi tanpa berkas pengaturan perilaku
 *  game tidak berubah. Indeks parameter: 0 hp musuh, 1 damage pemain,
 *  2 one-hit, 3 prod musuh, 4 prod pemain, 5 income, 6 jeda gelombang,
 *  7 jeda skill, 8 level skill, 9 bonus misi, 10 cap musuh, 11 cap pemain,
 *  12 floor pemain, 13 skor. Level dari e.K (pilihan pemain di menu game).
 *
 *  Kompilasi: javac --release 8 -cp masuk.jar -d keluar tools/zd.java */
final class zd {
    static int k;

    /** Penanda + salinan parameter bawaan untuk script tools/aow2_difficulty.py
     *  (export mengenali zd runtime ini; nilai runtime dari difficulty.json
     *  bisa berbeda dari bawaan ini). */
    static final String DIFF = "AOW2DIFF1:{\"Easy\":{\"ai_special_level\":1,\"ai_special_pause_ticks\":800,\"ai_wave_pause_ticks\":1500,\"enemy_army_limit_percent\":100,\"enemy_hp_percent\":100,\"enemy_production_time_percent\":100,\"mission_bonus_percent\":0,\"player_army_limit_min\":1,\"player_army_limit_percent\":100,\"player_damage_percent\":100,\"player_income_percent\":100,\"player_one_hit_mode\":false,\"player_production_time_percent\":100,\"score_percent\":50},\"Hard\":{\"ai_special_level\":3,\"ai_special_pause_ticks\":300,\"ai_wave_pause_ticks\":1125,\"enemy_army_limit_percent\":100,\"enemy_hp_percent\":125,\"enemy_production_time_percent\":75,\"mission_bonus_percent\":100,\"player_army_limit_min\":1,\"player_army_limit_percent\":100,\"player_damage_percent\":125,\"player_income_percent\":100,\"player_one_hit_mode\":false,\"player_production_time_percent\":100,\"score_percent\":100},\"Impossible\":{\"ai_special_level\":5,\"ai_special_pause_ticks\":250,\"ai_wave_pause_ticks\":1000,\"enemy_army_limit_percent\":100,\"enemy_hp_percent\":150,\"enemy_production_time_percent\":70,\"mission_bonus_percent\":200,\"player_army_limit_min\":1,\"player_army_limit_percent\":100,\"player_damage_percent\":150,\"player_income_percent\":100,\"player_one_hit_mode\":false,\"player_production_time_percent\":100,\"score_percent\":150},\"Normal\":{\"ai_special_level\":2,\"ai_special_pause_ticks\":500,\"ai_wave_pause_ticks\":1312,\"enemy_army_limit_percent\":100,\"enemy_hp_percent\":110,\"enemy_production_time_percent\":87.5,\"mission_bonus_percent\":50,\"player_army_limit_min\":1,\"player_army_limit_percent\":100,\"player_damage_percent\":110,\"player_income_percent\":100,\"player_one_hit_mode\":false,\"player_production_time_percent\":100,\"score_percent\":75},\"Ultimate\":{\"ai_special_level\":4,\"ai_special_pause_ticks\":250,\"ai_wave_pause_ticks\":1100,\"enemy_army_limit_percent\":100,\"enemy_hp_percent\":135,\"enemy_production_time_percent\":70,\"mission_bonus_percent\":150,\"player_army_limit_min\":1,\"player_army_limit_percent\":100,\"player_damage_percent\":135,\"player_income_percent\":100,\"player_one_hit_mode\":false,\"player_production_time_percent\":100,\"score_percent\":125}}";
    static int r0;
    static int r1;

    public static int[] T = {
        100, 110, 125, 135, 150,          // 0 enemy_hp_percent
        100, 110, 125, 135, 150,          // 1 player_damage_percent
        0, 0, 0, 0, 0,                    // 2 player_one_hit_mode
        1000, 875, 750, 700, 700,         // 3 enemy_production_time_percent x10
        1000, 1000, 1000, 1000, 1000,     // 4 player_production_time_percent x10
        100, 100, 100, 100, 100,          // 5 player_income_percent
        1500, 1312, 1125, 1100, 1000,     // 6 ai_wave_pause_ticks
        800, 500, 300, 250, 250,          // 7 ai_special_pause_ticks
        1, 2, 3, 4, 5,                    // 8 ai_special_level
        0, 50, 100, 150, 200,             // 9 mission_bonus_percent
        100, 100, 100, 100, 100,          // 10 enemy_army_limit_percent
        100, 100, 100, 100, 100,          // 11 player_army_limit_percent
        1, 1, 1, 1, 1,                    // 12 player_army_limit_min
        50, 75, 100, 125, 150             // 13 score_percent
    };

    private static int t(int param, int level) {
        int[] a = T;
        if (a == null || a.length < 70) return 100;
        if (level < 0) level = 0;
        if (level > 4) level = 4;
        return a[param * 5 + level];
    }

    static int score(int v, int level) {
        return Math.min(32767, v * t(13, level) / 100);
    }

    static int prod(int v, h h) {
        int lvl = h.b.K;
        int e = h.gE ^ h.a.fg;
        return Math.min(127, Math.max(1,
                v * (t(4, lvl) + e * (t(3, lvl) - t(4, lvl))) / 1000));
    }

    static int gv(h h) {
        int lvl = h.b.K;
        return Math.max(t(12, lvl),
                (10 + (h.gv - 10) * t(9, lvl) / 100) * t(11, lvl) / 100);
    }

    static int gw(h h) {
        int lvl = h.b.K;
        return Math.min(127, Math.max(1,
                (10 + (h.gw - 10) * t(9, lvl) / 100) * t(10, lvl) / 100));
    }

    static int mark(e e) {
        k = e.K;
        return k;
    }

    static int skill() {
        return t(7, k);
    }

    static int fire(e e) {
        return t(8, e.K);
    }

    static int timer(e e) {
        return t(6, e.K);
    }

    static int money(h h, int v) {
        return Math.max(0, Math.min(30000,
                h.I[h.gE][4] + Math.max(Math.min(v, 1), v * t(5, h.b.K) / 100)));
    }

    static void hit(h h, int id, int dmg) {
        int team = (id - 1) / 100;                       // limit-100 (script lama: /50)
        int hpPct = t(0, h.b.K);
        int oneHit = t(2, h.b.K);
        int pdmg = t(1, h.b.K);
        int type = h.F[4623 + id];                       // limit-100 (script lama: 2323, byte[])
        int base = h.r[h.s[42] + type];
        int big = (16447 >> type) & 1;
        int half = big * 127 + (1 - big) * (base + 1) / 2;
        int f5 = 100 + (oneHit * 100 * half + (1 - oneHit) * pdmg - 100) * (1 - team);
        int f6 = 100 + (hpPct - 100) * team;
        int scaled = Math.min(Math.max(dmg, 0),
                1 + 1000 * (1 - oneHit * (1 - team))) * f5;
        int acc = scaled + r0 * (1 - team) + r1 * team;
        r0 = r0 * team + acc % f6 * (1 - team);
        r1 = r1 * (1 - team) + acc % f6 * team;
        int idx = 3216 + id;                             // limit-100 (script lama: 1616)
        h.F[idx] = (short) Math.min(127, Math.max(-1,
                h.F[idx] - acc / f6 - Math.min(dmg, 0)));
    }

    static int bar(int v, e e) {
        return Math.min(127, Math.max(1, v * t(4, e.K) / 1000));
    }
}
