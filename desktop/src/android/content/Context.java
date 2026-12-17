package android.content;

import android.content.pm.ApplicationInfo;
import android.content.res.AssetManager;
import android.content.res.Resources;

import java.io.File;
import java.util.Properties;

/** Penyimpanan: %APPDATA%\AoW2GL (Windows) atau ~/.aow2gl; bisa ditimpa dengan -Daow.data=folder. */
public class Context {
    public static final int MODE_PRIVATE = 0;
    public static final String POWER_SERVICE = "power";

    public static File dataRoot() {
        String d = System.getProperty("aow.data");
        if (d != null) return new File(d);
        String appdata = System.getenv("APPDATA");
        return appdata != null ? new File(appdata, "AoW2GL") : new File(System.getProperty("user.home"), ".aow2gl");
    }
    private static File sub(String n) { File f = new File(dataRoot(), n); f.mkdirs(); return f; }
    public File getFilesDir() { return sub("files"); }
    public File getCacheDir() { return sub("cache"); }
    public Context getApplicationContext() { return this; }
    public ApplicationInfo getApplicationInfo() { return new ApplicationInfo(); }
    public AssetManager getAssets() { return new AssetManager(); }
    public Object getSystemService(String n) { return new android.os.PowerManager(); }
    public Resources getResources() {
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        java.awt.Dimension s = screenSize();
        dm.widthPixels = s.width; dm.heightPixels = s.height;
        return new Resources(dm);
    }
    /** Ukuran layar (piksel); -Daow.size=1280x720 menimpa. */
    public static java.awt.Dimension screenSize() {
        String s = System.getProperty("aow.size");
        if (s != null) { String[] p = s.split("x"); return new java.awt.Dimension(Integer.parseInt(p[0]), Integer.parseInt(p[1])); }
        return java.awt.GraphicsEnvironment.isHeadless() ? new java.awt.Dimension(1280, 720) : java.awt.Toolkit.getDefaultToolkit().getScreenSize();
    }
    public void startActivity(Intent i) {
        try { java.awt.Desktop.getDesktop().browse(java.net.URI.create(i.uri.s)); } catch (Exception ignored) { }
    }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        final File file = new File(sub("prefs"), name + ".properties");
        final Properties p = new Properties();
        try (java.io.InputStream in = new java.io.FileInputStream(file)) { p.load(in); } catch (Exception ignored) { }
        return new SharedPreferences() {
            public boolean getBoolean(String k, boolean d) { String v = p.getProperty(k); return v == null ? d : Boolean.parseBoolean(v); }
            public int getInt(String k, int d) { try { return Integer.parseInt(p.getProperty(k)); } catch (Exception e) { return d; } }
            public Editor edit() {
                return new Editor() {
                    public Editor putBoolean(String k, boolean v) { p.setProperty(k, String.valueOf(v)); return this; }
                    public Editor putInt(String k, int v) { p.setProperty(k, String.valueOf(v)); return this; }
                    public void apply() { try (java.io.OutputStream o = new java.io.FileOutputStream(file)) { p.store(o, null); } catch (Exception ignored) { } }
                };
            }
        };
    }
}
