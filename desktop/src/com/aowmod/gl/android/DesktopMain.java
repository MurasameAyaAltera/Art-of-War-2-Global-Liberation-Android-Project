package com.aowmod.gl.android;

import android.content.Context;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.*;
import java.io.File;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Host Windows/PC: menjalankan MainActivity + GameView yang sama dengan APK di atas jendela Swing.
 * Argumen: --window (mulai berjendela), --script berkas (uji tanpa layar: wait ms | tap x y | hold x y ms | drag x1 y1 x2 y2 | shot nama.png | exit).
 */
public final class DesktopMain {
    private static SurfaceView view;
    private static MainActivity act;

    public static void main(String[] args) throws Exception {
        System.setProperty("sun.java2d.uiScale", "1");   // Windows 125%/150%: tetap piksel asli, tidak diburamkan
        boolean windowed = false;
        String script = null;
        for (int i = 0; i < args.length; i++) {
            if ("--window".equals(args[i])) windowed = true;
            else if ("--script".equals(args[i])) script = args[++i];
        }
        act = new MainActivity();
        act.onCreate(null);
        view = (SurfaceView) act.contentView();
        if (script != null) { runScript(new File(script)); System.exit(0); }
        final boolean w = windowed;
        SwingUtilities.invokeLater(() -> open(w));
    }

    private static JFrame frame;
    private static boolean full;

    private static void open(boolean windowed) {
        final JPanel panel = new JPanel() {
            @Override protected void paintComponent(Graphics g) { super.paintComponent(g); view.drawFront(g); }
        };
        panel.setBackground(java.awt.Color.BLACK);
        Dimension s = Context.screenSize();
        panel.setPreferredSize(new Dimension(s.width * 3 / 4, s.height * 3 / 4));
        panel.setFocusable(true);
        MouseAdapter mouse = new MouseAdapter() {
            boolean down;
            private void send(int action, MouseEvent e) { view.onTouchEvent(new MotionEvent(action, 0, e.getX(), e.getY())); }
            @Override public void mousePressed(MouseEvent e) { if (e.getButton() == MouseEvent.BUTTON1) { down = true; send(MotionEvent.ACTION_DOWN, e); } }
            @Override public void mouseDragged(MouseEvent e) { if (down) send(MotionEvent.ACTION_MOVE, e); }
            @Override public void mouseReleased(MouseEvent e) { if (down && e.getButton() == MouseEvent.BUTTON1) { down = false; send(MotionEvent.ACTION_UP, e); } }
        };
        panel.addMouseListener(mouse);
        panel.addMouseMotionListener(mouse);
        panel.addKeyListener(new KeyAdapter() {
            private final java.util.HashSet<Integer> held = new java.util.HashSet<Integer>();
            private void key(int action, int code) { act.dispatchKeyEvent(new KeyEvent(action, code)); }
            @Override public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_F11) { toggleFull(); return; }
                int c = androidKey(e.getKeyCode());
                if (c != 0 && held.add(c)) key(KeyEvent.ACTION_DOWN, c);
            }
            @Override public void keyReleased(java.awt.event.KeyEvent e) {
                int c = androidKey(e.getKeyCode());
                if (c != 0 && held.remove(c)) key(KeyEvent.ACTION_UP, c);
            }
        });
        frame = new JFrame("Art of War 2 - Global Liberation");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setContentPane(panel);
        frame.pack();
        frame.setLocationRelativeTo(null);
        full = false;
        frame.setVisible(true);
        if (!windowed) toggleFull();
        panel.requestFocusInWindow();
        view.start(panel.getWidth(), panel.getHeight(), panel::repaint);
        panel.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { view.resized(panel.getWidth(), panel.getHeight()); }
        });
    }

    private static void toggleFull() {
        full = !full;
        frame.dispose();
        frame.setUndecorated(full);
        frame.setExtendedState(full ? JFrame.MAXIMIZED_BOTH : JFrame.NORMAL);
        if (full) frame.setBounds(frame.getGraphicsConfiguration().getBounds()); else { frame.pack(); frame.setLocationRelativeTo(null); }
        frame.setVisible(true);
        frame.getContentPane().requestFocusInWindow();
    }

    private static int androidKey(int k) {
        switch (k) {
            case java.awt.event.KeyEvent.VK_UP: return KeyEvent.KEYCODE_DPAD_UP;
            case java.awt.event.KeyEvent.VK_DOWN: return KeyEvent.KEYCODE_DPAD_DOWN;
            case java.awt.event.KeyEvent.VK_LEFT: return KeyEvent.KEYCODE_DPAD_LEFT;
            case java.awt.event.KeyEvent.VK_RIGHT: return KeyEvent.KEYCODE_DPAD_RIGHT;
            case java.awt.event.KeyEvent.VK_ENTER: case java.awt.event.KeyEvent.VK_SPACE: return KeyEvent.KEYCODE_ENTER;
            case java.awt.event.KeyEvent.VK_ESCAPE: return KeyEvent.KEYCODE_BACK;
            case java.awt.event.KeyEvent.VK_F1: return KeyEvent.KEYCODE_MENU;
            default:
                if (k >= java.awt.event.KeyEvent.VK_0 && k <= java.awt.event.KeyEvent.VK_9) return KeyEvent.KEYCODE_0 + k - java.awt.event.KeyEvent.VK_0;
                if (k >= java.awt.event.KeyEvent.VK_NUMPAD0 && k <= java.awt.event.KeyEvent.VK_NUMPAD9) return KeyEvent.KEYCODE_0 + k - java.awt.event.KeyEvent.VK_NUMPAD0;
                return 0;
        }
    }

    private static void pointer(int action, float x, float y) { view.onTouchEvent(new MotionEvent(action, 0, x, y)); }

    private static void runScript(File f) throws Exception {
        Dimension s = Context.screenSize();
        view.start(s.width, s.height, () -> { });
        for (String line : java.nio.file.Files.readAllLines(f.toPath())) {
            String[] p = line.trim().split("\\s+");
            if (p[0].equals("wait")) Thread.sleep(Long.parseLong(p[1]));
            else if (p[0].equals("tap") || p[0].equals("hold")) {
                float x = Float.parseFloat(p[1]), y = Float.parseFloat(p[2]);
                pointer(MotionEvent.ACTION_DOWN, x, y);
                Thread.sleep(p.length > 3 ? Long.parseLong(p[3]) : 80);
                pointer(MotionEvent.ACTION_UP, x, y);
            } else if (p[0].equals("drag")) {
                float x1 = Float.parseFloat(p[1]), y1 = Float.parseFloat(p[2]), x2 = Float.parseFloat(p[3]), y2 = Float.parseFloat(p[4]);
                pointer(MotionEvent.ACTION_DOWN, x1, y1);
                for (int i = 1; i <= 10; i++) { Thread.sleep(30); pointer(MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * i / 10, y1 + (y2 - y1) * i / 10); }
                pointer(MotionEvent.ACTION_UP, x2, y2);
            } else if (p[0].equals("shot")) view.save(new File(p[1]));
            else if (p[0].equals("exit")) return;
        }
    }
}
