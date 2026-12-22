import com.aowmod.gl.android.DifficultyConfig;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** Uji desktop DifficultyConfig: bawaan s6l, preset, JSON, batas, berkas rusak.
 *  Pakai: javac -cp app/src/main/java -d out tools/test/DifficultyTest.java
 *         java -cp out DifficultyTest   (dari root repo; zd tidak dibutuhkan) */
public class DifficultyTest {
    static int ok, fail;
    static void check(String name, boolean cond) {
        if (cond) ok++; else { fail++; System.out.println("GAGAL " + name); }
    }
    static void expectReject(String name, String json) {
        try {
            DifficultyConfig.fromJson(json, DifficultyConfig.defaults());
            check(name, false);
        } catch (IllegalArgumentException e) {
            check(name + " (" + e.getMessage().split("\n")[0] + ")", true);
        }
    }
    public static void main(String[] a) throws Exception {
        DifficultyConfig def = DifficultyConfig.defaults();
        int[] t = def.flatten();
        check("flatten 70", t.length == 70);
        check("bawaan hp Impossible 150", t[4] == 150);
        check("bawaan one-hit mati", t[2 * 5 + 4] == 0);
        check("bawaan prod musuh Impossible 70.0", t[3 * 5 + 4] == 700);
        check("bawaan wave Impossible 1000", t[6 * 5 + 4] == 1000);
        check("bawaan bonus Impossible 200", t[9 * 5 + 4] == 200);
        check("bawaan valid", def.validate().isEmpty());

        DifficultyConfig reb = DifficultyConfig.rebalance();
        check("rebalance valid", reb.validate().isEmpty());
        check("rebalance hp Impossible 200", reb.flatten()[4] == 200);
        check("rebalance wave Impossible 500", reb.flatten()[6 * 5 + 4] == 500);
        check("rebalance beda bawaan", !reb.sameAs(def));

        String json = def.toJson();
        check("json format", json.contains("\"_format\": \"aow2-difficulty/1\""));
        check("round-trip json", DifficultyConfig.fromJson(json, reb).sameAs(def));
        DifficultyConfig partial = DifficultyConfig.fromJson(
                "{\"impossible\":{\"enemy_hp_percent\":999}}", def);
        check("import parsial", partial.flatten()[4] == 999 && partial.flatten()[0] == 100);
        check("import tidak ubah base", def.flatten()[4] == 150);

        expectReject("di luar batas", "{\"Easy\":{\"enemy_hp_percent\":1001}}");
        expectReject("bukan bulat", "{\"Easy\":{\"enemy_hp_percent\":100.5}}");
        expectReject("pct1 2 desimal", "{\"Easy\":{\"enemy_production_time_percent\":87.55}}");
        expectReject("bool salah", "{\"Easy\":{\"player_one_hit_mode\":\"ya\"}}");
        expectReject("level asing", "{\"Nightmare\":{\"enemy_hp_percent\":100}}");
        expectReject("param asing", "{\"Easy\":{\"god_mode\":true}}");
        expectReject("json rusak", "{bukan json");
        expectReject("bukan objek", "[1,2]");

        File dir = Files.createTempDirectory("difftest").toFile();
        File f = new File(dir, "difficulty.json");
        check("tanpa berkas = bawaan", DifficultyConfig.load(f).sameAs(def));
        reb.save(f);
        check("simpan+muat", DifficultyConfig.load(f).sameAs(reb));
        Files.write(f.toPath(), "{rusak".getBytes("UTF-8"));
        boolean threw = false;
        try { DifficultyConfig.load(f); } catch (Exception e) { threw = true; }
        check("berkas rusak lempar", threw);
        String log = DifficultyConfig.applyFromFile(f);
        check("apply berkas rusak jatuh bawaan: " + log, log.contains("bawaan"));
        check("apply tanpa zd.T tidak crash", !def.applyToGame()
                || Arrays.equals(t, def.flatten()));

        System.out.println("DifficultyTest ok=" + ok + " gagal=" + fail);
        if (fail > 0) System.exit(1);
    }
}
