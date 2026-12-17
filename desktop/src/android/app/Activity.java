package android.app;

import android.content.Context;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;

public class Activity extends Context {
    private View content;
    protected void onCreate(Bundle b) { }
    protected void onPause() { }
    protected void onResume() { }
    protected void onDestroy() { }
    public void onWindowFocusChanged(boolean f) { }
    public boolean dispatchKeyEvent(KeyEvent e) { return false; }
    public Window getWindow() { return new Window(); }
    public void setContentView(View v) { content = v; }
    public View contentView() { return content; }
    public void runOnUiThread(Runnable r) { javax.swing.SwingUtilities.invokeLater(r); }
    public boolean isFinishing() { return true; }
    public void finish() { onDestroy(); System.exit(0); }
}
