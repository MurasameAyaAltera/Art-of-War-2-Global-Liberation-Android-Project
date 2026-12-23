package com.aowmaps;

import com.aowmaps.tool.CustomCampaign;

import java.util.Arrays;
import java.util.List;

/**
 * Test desktop pratinjau Intro/kartu misi (tanpa Android; hanya logika teks + tabel glyph).
 * Teks contoh = Intro campaign MIRROR WAR dari screenshot editor + layar briefing game:
 * 6 baris pertama harus persis TAHUN 2155, / PERANG PANJANG / MEMBUAT / CONFEDERATION /
 * DAN RESISTANCE / MELEMAH.
 * Kompilasi: javac -cp android.jar:app/libs/AoW2_GL_classes.jar -sourcepath app/src/main/java
 *   -d out tools/test/TextPreviewTest.java
 * Jalankan: java -cp out:android.jar com.aowmaps.TextPreviewTest
 */
public class TextPreviewTest {
    static int pass, fail;

    static void ck(boolean c, String what) {
        if (c) { pass++; System.out.println("  ok   " + what); }
        else { fail++; System.out.println("  GAGAL " + what); }
    }

    public static void main(String[] args) {
        String intro = "Tahun 2155, perang panjang membuat Confederation dan Resistance melemah. "
                + "Tiba-tiba, pasukan Hijau misterius menyerang kedua kubu dengan tiruan markas dan pasukan kita. "
                + "Demi bertahan hidup, musuh lama bersatu di bawah bendera Ungu. Kamu memimpin komando gabungan ini. "
                + "Pimpin kedua faksi, tentukan strategimu sendiri, dan hancurkan pasukan kembar Hijau!";
        List<String> ln = CustomCampaign.screenLines(intro);
        List<String> first6 = Arrays.asList("TAHUN 2155,", "PERANG PANJANG", "MEMBUAT",
                "CONFEDERATION", "DAN RESISTANCE", "MELEMAH.");
        ck(ln.size() >= 6 && ln.subList(0, 6).equals(first6),
                "6 baris pertama Intro MIRROR WAR persis screenshot game: " + ln.subList(0, Math.min(6, ln.size())));
        ck(ln.size() == 29, "Intro contoh 29 baris layar (label editor), dapat " + ln.size());
        ck(CustomCampaign.screenTops(ln.size(), CustomCampaign.PAGE_ROWS).size() == 9,
                "Intro contoh 9 layar (label editor)");

        // kartu misi: judul 1 baris -> 4 baris briefing, gulir 3 baris
        List<String> head = CustomCampaign.titleLines("Purple Pact");
        ck(head.equals(Arrays.asList("PURPLE PACT")), "judul kartu 1 baris: " + head);
        ck(CustomCampaign.briefingRows(head.size()) == 4, "sisa baris briefing kartu = 4");
        ck(CustomCampaign.screenTops(12, 4).equals(Arrays.asList(0, 3, 6, 8)),
                "tops kartu 12 baris/4 per layar: " + CustomCampaign.screenTops(12, 4));

        // tabel glyph font game: semua karakter sanitize punya glyph, lebar masuk akal, baris 15 huruf muat panel
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 .,!?:-'/()";
        boolean allOk = true;
        for (int i = 0; i < chars.length(); i++) {
            int w = BriefingPreview.glyphWidth(chars.charAt(i));
            if (w < 2 || w > 10) allOk = false;
        }
        ck(allOk, "lebar glyph semua karakter sanitize 2..10 piksel logis (W=10)");
        ck(BriefingPreview.glyphWidth('I') == 6 && BriefingPreview.glyphWidth('M') == 9
                && BriefingPreview.glyphWidth(' ') == 7, "lebar I=6 M=9 spasi=7 sesuai tabel font game");
        for (String s : first6)
            ck(BriefingPreview.textWidth(s) <= 129,
                    "baris \"" + s + "\" lebar " + BriefingPreview.textWidth(s) + " <= lebar dalam panel 129");
        ck(BriefingPreview.textWidth("MIRROR WAR") <= 129, "judul MIRROR WAR muat panel");

        System.out.println(pass + " ok, " + fail + " gagal");
        if (fail > 0) System.exit(1);
    }
}
