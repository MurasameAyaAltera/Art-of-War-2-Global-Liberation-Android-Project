package android.view;

import android.graphics.Canvas;
import java.awt.image.BufferedImage;

/** Dua buffer: game menggambar ke back, lalu ditukar dan jendela diminta repaint. */
public class SurfaceView extends View {
    private SurfaceHolder.Callback cb;
    private BufferedImage back, front;
    private Canvas backCv;
    private Runnable onPost;
    private final Object swap = new Object();
    public SurfaceView(android.content.Context c) { super(c); }

    private final SurfaceHolder holder = new SurfaceHolder() {
        public void addCallback(Callback c) { cb = c; }
        public Canvas lockCanvas() {
            int w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
            if (back == null || back.getWidth() != w || back.getHeight() != h) back = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            backCv = new Canvas(back);
            return backCv;
        }
        public Canvas lockHardwareCanvas() { return lockCanvas(); }
        public void unlockCanvasAndPost(Canvas c) {
            synchronized (swap) { BufferedImage t = front; front = back; back = t; }
            if (onPost != null) onPost.run();
        }
    };
    public SurfaceHolder getHolder() { return holder; }

    // ---- dipanggil host desktop ----
    public void start(int w, int h, Runnable repaint) {
        onPost = repaint;
        setSize(w, h);
        cb.surfaceCreated(holder);
        cb.surfaceChanged(holder, 0, w, h);
    }
    public void resized(int w, int h) { setSize(w, h); if (cb != null) cb.surfaceChanged(holder, 0, w, h); }
    public void drawFront(java.awt.Graphics g) { synchronized (swap) { if (front != null) g.drawImage(front, 0, 0, null); } }
    public void save(java.io.File f) throws java.io.IOException { synchronized (swap) { if (front != null) javax.imageio.ImageIO.write(front, "png", f); } }
}
