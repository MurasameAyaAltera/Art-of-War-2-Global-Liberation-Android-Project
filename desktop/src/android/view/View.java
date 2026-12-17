package android.view;

public class View {
    public static final int SYSTEM_UI_FLAG_LAYOUT_STABLE = 0, SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION = 0, SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN = 0,
            SYSTEM_UI_FLAG_HIDE_NAVIGATION = 0, SYSTEM_UI_FLAG_FULLSCREEN = 0, SYSTEM_UI_FLAG_IMMERSIVE_STICKY = 0;
    private int w, h;
    public View(android.content.Context c) { }
    public View() { }
    public int getWidth() { return w; }
    public int getHeight() { return h; }
    public void setSize(int w, int h) { this.w = w; this.h = h; }
    public void setFocusable(boolean b) { }
    public void setSystemUiVisibility(int v) { }
    public WindowInsets getRootWindowInsets() { return null; }
    public WindowInsets onApplyWindowInsets(WindowInsets in) { return in; }
    public boolean onTouchEvent(MotionEvent e) { return false; }
}
