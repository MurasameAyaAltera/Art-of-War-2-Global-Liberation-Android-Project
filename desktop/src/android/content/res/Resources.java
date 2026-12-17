package android.content.res;
import android.util.DisplayMetrics;
public class Resources {
    private final DisplayMetrics dm;
    public Resources(DisplayMetrics dm) { this.dm = dm; }
    public DisplayMetrics getDisplayMetrics() { return dm; }
}
