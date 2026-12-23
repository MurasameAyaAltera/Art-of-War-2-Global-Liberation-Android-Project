package com.aowmaps;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import com.aowmaps.tool.CustomCampaign;

/**
 * Pratinjau layar teks Custom Campaign dengan tampilan asli game ({@link BriefingPreview}):
 * latar globe, panel ungu berbingkai, judul di atas garis, teks glyph font game huruf besar
 * dibungkus 15 huruf sama dengan game ({@link CustomCampaign#wrap}). Layar bisa digulir
 * 3 baris per ketukan (tombol Atas / Bawah), halaman sama seperti game.
 *
 * Dua mode:
 *   {@link #showIntro}: judul = nama campaign, 6 baris isi.
 *   {@link #showCard}: judul = "MISSION n", kartu = judul misi (maks 2 baris) + 1 baris kosong
 *   + (6 - judul - 1) baris briefing.
 */
final class TextPreview extends LinearLayout {
    private final BriefingPreview screen;
    private final TextView label;
    private final Button prev, next;
    private String title = "";
    private List<String> head = new ArrayList<String>();
    private List<String> lines = new ArrayList<String>();
    private int rows = CustomCampaign.PAGE_ROWS;
    private List<Integer> tops = new ArrayList<Integer>();
    private int idx;

    TextPreview(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        screen = new BriefingPreview(c);
        LayoutParams sp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        addView(screen, sp);

        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        prev = new Button(c);
        prev.setText("\u25B2 Atas");
        prev.setAllCaps(false);
        prev.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (idx > 0) { idx--; render(); } }
        });
        next = new Button(c);
        next.setText("\u25BC Bawah");
        next.setAllCaps(false);
        next.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (idx < tops.size() - 1) { idx++; render(); } }
        });
        label = new TextView(c);
        label.setTextSize(12);
        label.setGravity(Gravity.CENTER);
        bar.addView(prev, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(label, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.4f));
        bar.addView(next, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        addView(bar);
    }

    /** Judul layar seperti game: huruf besar hasil sanitize, satu baris, maks 15 huruf. */
    private static String cleanTitle(String s) {
        String t = CustomCampaign.sanitize(s == null ? "" : s).replace('\n', ' ').trim();
        while (t.contains("  ")) t = t.replace("  ", " ");
        return t.length() > CustomCampaign.WIDTH ? t.substring(0, CustomCampaign.WIDTH).trim() : t;
    }

    /** Layar Intro: judul nama campaign + 6 baris isi. */
    void showIntro(String campaignTitle, String raw) {
        title = cleanTitle(campaignTitle);
        head = new ArrayList<String>();
        lines = CustomCampaign.screenLines(raw);
        rows = CustomCampaign.PAGE_ROWS;
        reset();
    }

    /** Kartu misi: judul "MISSION n", lalu judul misi + briefing. */
    void showCard(int missionNo, String missionTitle, String briefing) {
        title = "MISSION " + missionNo;
        head = CustomCampaign.titleLines(missionTitle);
        lines = CustomCampaign.screenLines(briefing);
        rows = CustomCampaign.briefingRows(head.size());
        reset();
    }

    private void reset() {
        tops = CustomCampaign.screenTops(lines.size(), rows);
        if (idx >= tops.size()) idx = tops.size() - 1;
        if (idx < 0) idx = 0;
        render();
    }

    private void render() {
        int top = tops.isEmpty() ? 0 : tops.get(idx);
        screen.setContent(title, head, lines, top, rows);
        int from = lines.isEmpty() ? 0 : top + 1;
        int to = Math.min(lines.size(), top + rows);
        label.setText("Layar " + (idx + 1) + "/" + tops.size() + "\nbaris " + from + "-" + to + " dari " + lines.size());
        prev.setEnabled(idx > 0);
        next.setEnabled(idx < tops.size() - 1);
    }
}
