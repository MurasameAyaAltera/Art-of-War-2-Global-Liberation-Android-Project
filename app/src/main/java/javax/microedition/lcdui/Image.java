package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.IOException;
import java.io.InputStream;

public class Image {
    Bitmap bmp;
    boolean menuBg;   // bg menu utama pengganti (digambar per potongan oleh game; lihat Graphics.drawRegion)
    private final boolean mutable;

    private Image(Bitmap b, boolean mutable) { this.bmp = b; this.mutable = mutable; }

    private static BitmapFactory.Options opts() {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return o;
    }

    private static Bitmap argb(Bitmap b) {
        if (b.getConfig() == Bitmap.Config.ARGB_8888) return b;
        Bitmap c = b.copy(Bitmap.Config.ARGB_8888, true);
        b.recycle();
        return c;
    }

    public static Image createImage(int w, int h) {
        if (w <= 0 || h <= 0) throw new IllegalArgumentException();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFFFFFFF);
        return new Image(b, true);
    }

    // ---- Latar pengganti (loading /l2 dan bg menu utama = entri 0 paket i0), diskalakan "cover" ke 240 x tinggi viewport ----
    private static final int MENU_BG_LEN = 29745;
    private static final long MENU_BG_CRC = 2570962344L;
    // Ukuran dalam piksel bg_loading.png (1536x720): sayap GLOBAL (kiri/kanan, bagian ungu terang) dan tepi bawah LIBERATION termasuk outline hitam.
    private static final int LOAD_WING_L_SRC = 309, LOAD_WING_R_SRC = 1213, LOAD_LIB_BOTTOM_SRC = 601;

    /** Latar menu selebar viewport (landscape); potongan tengah 240 px = bg yang digambar game, jadi sambungannya rata. */
    private static volatile Bitmap menuWide;
    public static Bitmap menuWide() { return menuWide; }

    private static Image replacementBg(String res, boolean menu) {
        InputStream is = null;
        try {
            is = com.aowmod.gl.android.Res.open(Image.class, res);
            if (is == null) return null;
            Bitmap src = BitmapFactory.decodeStream(is, null, opts());
            if (src == null) return null;
            int W = Math.max(240, Bridge.viewW), H = Bridge.viewH > 0 ? Bridge.viewH : 320;
            float sc = Math.max(W / (float) src.getWidth(), H / (float) src.getHeight());
            int tw = Math.max(W, Math.round(src.getWidth() * sc)), th = Math.max(H, Math.round(src.getHeight() * sc));
            Bitmap cur = src;
            if (sc < 0.5f) cur = Bitmap.createScaledBitmap(cur, Math.max(tw, cur.getWidth() / 2), Math.max(th, cur.getHeight() / 2), true);   // dua langkah: kurangi aliasing
            Bitmap scaled = Bitmap.createScaledBitmap(cur, tw, th, true);
            // bg_menu dijangkar ke ATAS (permintaan user 2026-12-23): judul GLOBAL
            // LIBERATION utuh, yang terpotong bagian bawah globe. Crop tengah lama
            // memotong ~9 px game dari atas di cols 24 (judul kepotong di fullscreen).
            // bg_loading tetap crop tengah (bar loading dihitung dari posisi itu).
            Bitmap out = Bitmap.createBitmap(scaled, (tw - W) / 2, menu ? 0 : (th - H) / 2, W, H);
            if (!menu) {   // bar loading (tools/LoadBarPatch): selebar sayap GLOBAL, tinggi 3x, tengah vertikal antara tepi bawah LIBERATION dan batas bawah layar
                int cx = (tw - W) / 2, cy = (th - H) / 2;
                int xl = Math.max(12, Math.round(LOAD_WING_L_SRC * sc) - cx), xr = Math.min(W - 12, Math.round(LOAD_WING_R_SRC * sc) - cx);
                float libB = LOAD_LIB_BOTTOM_SRC * sc - cy;
                Bridge.loadBarX = 15 + xl;            // koordinat buffer = layar + 15 (margin H)
                Bridge.loadBarW = Math.max(40, xr - xl);
                Bridge.loadBarY = 10 + Math.round((libB + H) / 2f - Bridge.LOAD_BAR_H / 2f);   // koordinat buffer = layar + 10 (margin V)
                Bridge.loadBarWide = true;
            }
            if (menu) {
                out = argb(out);
                menuWide = out;
                if (W > 240) out = Bitmap.createBitmap(out, (W - 240) / 2, 0, 240, H);
            }
            Image im = new Image(argb(out), false);
            im.menuBg = menu;
            return im;
        } catch (Throwable t) {
            com.aowmod.gl.android.Host.log("bg pengganti gagal " + res + ": " + t);
            return null;
        } finally {
            try { if (is != null) is.close(); } catch (IOException ignored) { }
        }
    }

    public static Image createImage(String name) throws IOException {
        if ("/l2".equals(name)) Bridge.loadingScr = true;
        if ("/l2".equals(name)) { Image r = replacementBg("/bg_loading.png", false); if (r != null) return r; }
        InputStream is = com.aowmod.gl.android.Res.open(Image.class, name);
        if (is == null) {
            if (!"/l0".equals(name)) com.aowmod.gl.android.Host.log("MISSING resource " + name);   // /l0 (splash pertama) memang tidak ada di jar; game menangkap IOException-nya, jadi tidak perlu dilog
            throw new IOException("resource not found: " + name);
        }
        try {
            Bitmap b = BitmapFactory.decodeStream(is, null, opts());
            if (b == null) { com.aowmod.gl.android.Host.log("DECODE FAIL " + name); throw new IOException("cannot decode: " + name); }
            return new Image(argb(b), false);
        } finally {
            try { is.close(); } catch (IOException ignored) { }
        }
    }

    public static Image createImage(byte[] data, int off, int len) {
        if (len == MENU_BG_LEN) {
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(data, off, len);
            if (crc.getValue() == MENU_BG_CRC) { Image r = replacementBg("/bg_menu.png", true); if (r != null) return r; }
        }
        Bitmap b = BitmapFactory.decodeByteArray(data, off, len, opts());
        if (b == null) { com.aowmod.gl.android.Host.log("DECODE FAIL bytes len=" + len); throw new IllegalArgumentException("cannot decode image"); }
        return new Image(argb(b), false);
    }

    public static Image createImage(Image src) {
        return new Image(src.bmp.copy(Bitmap.Config.ARGB_8888, false), false);
    }

    public static Image createRGBImage(int[] rgb, int w, int h, boolean processAlpha) {
        if (w <= 0 || h <= 0) throw new IllegalArgumentException();
        int[] c = new int[w * h];
        System.arraycopy(rgb, 0, c, 0, Math.min(c.length, rgb.length));
        if (!processAlpha) for (int i = 0; i < c.length; i++) c[i] |= 0xFF000000;
        return new Image(Bitmap.createBitmap(c, w, h, Bitmap.Config.ARGB_8888), false);
    }

    public Graphics getGraphics() {
        if (!bmp.isMutable()) bmp = bmp.copy(Bitmap.Config.ARGB_8888, true);
        Graphics g = new Graphics(new android.graphics.Canvas(bmp), bmp.getWidth(), bmp.getHeight());
        g.owner = this;
        return g;
    }

    public boolean isMutable() { return mutable; }
    public int getWidth() { return bmp.getWidth(); }
    public int getHeight() { return bmp.getHeight(); }

    public void getRGB(int[] rgb, int offset, int scanlength, int x, int y, int w, int h) {
        bmp.getPixels(rgb, offset, scanlength, x, y, w, h);
    }
}
