package android.graphics;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.util.ArrayDeque;

/** android.graphics.Canvas di atas Graphics2D. save/restore menyimpan transform + clip. */
public class Canvas {
    private final Graphics2D g;
    private final ArrayDeque<Object[]> stack = new ArrayDeque<Object[]>();

    public Canvas(Bitmap b) { g = b.img.createGraphics(); init(); }
    public Canvas(java.awt.image.BufferedImage b) { g = b.createGraphics(); init(); }
    private void init() { g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE); }

    public int save() { stack.push(new Object[] { g.getTransform(), g.getClip() }); return stack.size(); }
    public void restore() {
        Object[] s = stack.poll();
        if (s == null) return;
        g.setTransform((AffineTransform) s[0]);
        g.setClip((java.awt.Shape) s[1]);
    }
    public void translate(float x, float y) { g.translate(x, y); }
    public void concat(Matrix m) { g.transform(m.t); }
    public void clipRect(int l, int t, int r, int b) { g.clipRect(l, t, r - l, b - t); }
    public void clipRect(float l, float t, float r, float b) { g.clip(new java.awt.geom.Rectangle2D.Float(l, t, r - l, b - t)); }
    public void clipRect(Rect r) { clipRect(r.left, r.top, r.right, r.bottom); }

    private void use(Paint p) {
        g.setComposite(AlphaComposite.SrcOver);
        int c = p.color;
        if (p.cf != null) {
            c = (c & 0xFF000000) | ((int) (((c >> 16) & 255) * p.cf.r) << 16) | ((int) (((c >> 8) & 255) * p.cf.g) << 8) | (int) ((c & 255) * p.cf.b);
        }
        g.setColor(new java.awt.Color(c, true));
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, p.antiAlias ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setStroke(new BasicStroke(p.strokeWidth));
    }
    private void shape(java.awt.Shape s, Paint p) {
        use(p);
        if (p.style == Paint.Style.FILL) g.fill(s); else g.draw(s);
    }
    public void drawColor(int c) { g.setComposite(AlphaComposite.SrcOver); g.setColor(new java.awt.Color(c, true)); g.fillRect(-10000, -10000, 30000, 30000); }
    public void drawRect(float l, float t, float r, float b, Paint p) {
        if (r > l && b > t) shape(new java.awt.geom.Rectangle2D.Float(l, t, r - l, b - t), p);
    }
    public void drawRect(Rect r, Paint p) { drawRect(r.left, r.top, r.right, r.bottom, p); }
    public void drawRect(RectF r, Paint p) { drawRect(r.left, r.top, r.right, r.bottom, p); }
    public void drawLine(float x1, float y1, float x2, float y2, Paint p) { use(p); g.draw(new java.awt.geom.Line2D.Float(x1, y1, x2, y2)); }
    public void drawPath(Path path, Paint p) { shape(path.p, p); }
    public void drawRoundRect(RectF r, float rx, float ry, Paint p) {
        shape(new java.awt.geom.RoundRectangle2D.Float(r.left, r.top, r.width(), r.height(), rx * 2, ry * 2), p);
    }
    public void drawOval(RectF r, Paint p) { shape(new java.awt.geom.Ellipse2D.Float(r.left, r.top, r.width(), r.height()), p); }
    public void drawArc(RectF r, float start, float sweep, boolean center, Paint p) {
        // Android: searah jarum jam; Java2D: berlawanan
        shape(new java.awt.geom.Arc2D.Float(r.left, r.top, r.width(), r.height(), -start, -sweep,
                center ? java.awt.geom.Arc2D.PIE : java.awt.geom.Arc2D.OPEN), p);
    }
    public void drawText(String s, float x, float y, Paint p) {
        use(p);
        g.setFont(p.awtFont());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, p.antiAlias ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        if (p.align != Paint.Align.LEFT) x -= p.measureText(s) / (p.align == Paint.Align.CENTER ? 2 : 1);
        g.drawString(s, x, y);
    }

    private void blit(Bitmap b, int sx, int sy, int sw, int sh, float dx, float dy, float dw, float dh, Paint p) {
        if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0) return;
        java.awt.image.BufferedImage img = b.img;
        float alpha = 1f;
        boolean filter = false;
        if (p != null) {
            alpha = (p.color >>> 24) / 255f;
            filter = p.filter;
            if (p.cf != null) img = tint(b, p.cf);
        }
        g.setComposite(alpha >= 1f ? AlphaComposite.SrcOver : AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, filter ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (dw == sw && dh == sh && dx == (int) dx && dy == (int) dy) {
            g.drawImage(img, (int) dx, (int) dy, (int) dx + sw, (int) dy + sh, sx, sy, sx + sw, sy + sh, null);
            return;
        }
        AffineTransform old = g.getTransform();
        g.translate(dx, dy);
        g.scale(dw / sw, dh / sh);
        g.drawImage(img, 0, 0, sw, sh, sx, sy, sx + sw, sy + sh, null);
        g.setTransform(old);
    }
    /** Salinan berskala warna; di-cache per bitmap selama isinya sama. */
    private Bitmap tintSrc, tintOut;
    private int[] tintSeen;
    private ColorMatrixColorFilter tintCf;
    private java.awt.image.BufferedImage tint(Bitmap b, ColorMatrixColorFilter f) {
        if (tintSrc != b || tintCf != f || !java.util.Arrays.equals(tintSeen, b.px)) {
            tintSrc = b; tintCf = f; tintSeen = b.px.clone();
            tintOut = new Bitmap(b.getWidth(), b.getHeight(), true);
            int[] out = tintOut.px;
            for (int i = 0; i < out.length; i++) {
                int c = b.px[i];
                int r = Math.min(255, (int) (((c >> 16) & 255) * f.r)), gg = Math.min(255, (int) (((c >> 8) & 255) * f.g)), bb = Math.min(255, (int) ((c & 255) * f.b));
                out[i] = (c & 0xFF000000) | (r << 16) | (gg << 8) | bb;
            }
        }
        return tintOut.img;
    }
    public void drawBitmap(Bitmap b, float x, float y, Paint p) { blit(b, 0, 0, b.getWidth(), b.getHeight(), x, y, b.getWidth(), b.getHeight(), p); }
    public void drawBitmap(Bitmap b, Rect s, Rect d, Paint p) {
        if (s == null) s = new Rect(0, 0, b.getWidth(), b.getHeight());
        blit(b, s.left, s.top, s.width(), s.height(), d.left, d.top, d.width(), d.height(), p);
    }
    public void drawBitmap(Bitmap b, Rect s, RectF d, Paint p) {
        if (s == null) s = new Rect(0, 0, b.getWidth(), b.getHeight());
        blit(b, s.left, s.top, s.width(), s.height(), d.left, d.top, d.width(), d.height(), p);
    }
    public void drawBitmap(int[] colors, int off, int stride, int x, int y, int w, int h, boolean alpha, Paint p) {
        Bitmap b = new Bitmap(w, h, false);
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            int c = colors[off + j * stride + i];
            b.px[j * w + i] = alpha ? c : c | 0xFF000000;
        }
        drawBitmap(b, x, y, p);
    }
}
