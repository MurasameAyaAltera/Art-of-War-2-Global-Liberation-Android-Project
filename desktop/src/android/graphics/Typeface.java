package android.graphics;

public class Typeface {
    public static final int NORMAL = 0, BOLD = 1, ITALIC = 2, BOLD_ITALIC = 3;
    public static final Typeface SANS_SERIF = new Typeface(java.awt.Font.SANS_SERIF, 0);
    public static final Typeface MONOSPACE = new Typeface(java.awt.Font.MONOSPACED, 0);
    final String family; final int style;
    private Typeface(String f, int s) { family = f; style = s; }
    public static Typeface create(Typeface t, int style) { return new Typeface(t.family, style); }
}
