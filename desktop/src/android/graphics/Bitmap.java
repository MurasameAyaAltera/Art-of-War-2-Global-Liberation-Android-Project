package android.graphics;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** android.graphics.Bitmap di atas BufferedImage TYPE_INT_ARGB (ARGB tidak premultiplied, sama dengan getPixels Android). */
public final class Bitmap {
    public enum Config { ARGB_8888 }
    final BufferedImage img;
    final int[] px;
    private final boolean mutable;

    Bitmap(int w, int h, boolean mutable) {
        img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        this.mutable = mutable;
    }
    static Bitmap of(BufferedImage src) {
        Bitmap b = new Bitmap(src.getWidth(), src.getHeight(), false);
        src.getRGB(0, 0, b.getWidth(), b.getHeight(), b.px, 0, b.getWidth());
        return b;
    }
    public BufferedImage awt() { return img; }
    public static Bitmap createBitmap(int w, int h, Config c) { return new Bitmap(w, h, true); }
    public static Bitmap createBitmap(int[] colors, int w, int h, Config c) {
        Bitmap b = new Bitmap(w, h, false);
        System.arraycopy(colors, 0, b.px, 0, w * h);
        return b;
    }
    public static Bitmap createBitmap(Bitmap src, int x, int y, int w, int h) {
        Bitmap b = new Bitmap(w, h, true);
        for (int j = 0; j < h; j++) System.arraycopy(src.px, (y + j) * src.getWidth() + x, b.px, j * w, w);
        return b;
    }
    public static Bitmap createScaledBitmap(Bitmap src, int w, int h, boolean filter) {
        Bitmap b = new Bitmap(w, h, true);
        java.awt.Graphics2D g = b.img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, filter
                ? java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR : java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(src.img, 0, 0, w, h, null);
        g.dispose();
        return b;
    }
    public int getWidth() { return img.getWidth(); }
    public int getHeight() { return img.getHeight(); }
    public Config getConfig() { return Config.ARGB_8888; }
    public boolean isMutable() { return mutable; }
    public Bitmap copy(Config c, boolean mutable) {
        Bitmap b = new Bitmap(getWidth(), getHeight(), mutable);
        System.arraycopy(px, 0, b.px, 0, px.length);
        return b;
    }
    public void recycle() { }
    public void eraseColor(int c) { java.util.Arrays.fill(px, c); }
    public void getPixels(int[] out, int off, int stride, int x, int y, int w, int h) {
        for (int j = 0; j < h; j++) System.arraycopy(px, (y + j) * getWidth() + x, out, off + j * stride, w);
    }
    public void setPixels(int[] in, int off, int stride, int x, int y, int w, int h) {
        for (int j = 0; j < h; j++) System.arraycopy(in, off + j * stride, px, (y + j) * getWidth() + x, w);
    }
}
