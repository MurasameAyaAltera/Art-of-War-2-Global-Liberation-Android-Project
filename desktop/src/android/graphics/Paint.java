package android.graphics;

import java.awt.font.FontRenderContext;

public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public enum Style { FILL, STROKE }
    public enum Align { LEFT, CENTER, RIGHT }
    public static class FontMetrics { public float ascent, descent, top, bottom, leading; }

    int color = 0xFF000000;
    boolean antiAlias, filter;
    Style style = Style.FILL;
    Align align = Align.LEFT;
    float strokeWidth = 1, textSize = 12;
    Typeface face = Typeface.SANS_SERIF;
    ColorMatrixColorFilter cf;
    private java.awt.Font font;

    public Paint() { }
    public Paint(int flags) { antiAlias = (flags & ANTI_ALIAS_FLAG) != 0; }
    public void setColor(int c) { color = c; }
    public void setAlpha(int a) { color = (color & 0xFFFFFF) | (a << 24); }
    public void setAntiAlias(boolean v) { antiAlias = v; }
    public void setFilterBitmap(boolean v) { filter = v; }
    public void setDither(boolean v) { }
    public void setStyle(Style s) { style = s; }
    public void setStrokeWidth(float w) { strokeWidth = w; }
    public void setTextAlign(Align a) { align = a; }
    public void setTextSize(float s) { textSize = s; font = null; }
    public void setTypeface(Typeface t) { face = t; font = null; }
    public void setUnderlineText(boolean v) { }
    public void setColorFilter(ColorMatrixColorFilter f) { cf = f; }
    java.awt.Font awtFont() {
        if (font == null) font = new java.awt.Font(face.family, face.style, 12).deriveFont(textSize);
        return font;
    }
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    public float measureText(String s) { return (float) awtFont().getStringBounds(s, FRC).getWidth(); }
    public float measureText(char[] c, int off, int len) { return measureText(new String(c, off, len)); }
    public float measureText(String s, int start, int end) { return measureText(s.substring(start, end)); }
    public float getFontMetrics(FontMetrics m) {
        java.awt.font.LineMetrics lm = awtFont().getLineMetrics("Ag", FRC);
        m.ascent = -lm.getAscent(); m.descent = lm.getDescent(); m.leading = lm.getLeading();
        m.top = m.ascent; m.bottom = m.descent;
        return m.descent - m.ascent;
    }
    public float ascent() { FontMetrics m = new FontMetrics(); getFontMetrics(m); return m.ascent; }
    public float descent() { FontMetrics m = new FontMetrics(); getFontMetrics(m); return m.descent; }
}
