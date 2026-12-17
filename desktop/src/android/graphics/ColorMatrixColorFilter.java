package android.graphics;

/** Hanya skala diagonal RGB (satu-satunya bentuk yang dipakai port ini). */
public class ColorMatrixColorFilter {
    final float r, g, b;
    public ColorMatrixColorFilter(float[] m) { r = m[0]; g = m[6]; b = m[12]; }
}
