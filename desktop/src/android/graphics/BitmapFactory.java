package android.graphics;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import javax.imageio.ImageIO;

public final class BitmapFactory {
    public static class Options { public boolean inScaled; public Bitmap.Config inPreferredConfig; }
    public static Bitmap decodeStream(InputStream in, Rect pad, Options o) {
        try {
            java.awt.image.BufferedImage b = ImageIO.read(in);
            return b == null ? null : Bitmap.of(b);
        } catch (Exception e) { return null; }
    }
    public static Bitmap decodeByteArray(byte[] d, int off, int len, Options o) {
        return decodeStream(new ByteArrayInputStream(d, off, len), null, o);
    }
}
