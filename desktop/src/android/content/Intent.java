package android.content;
import android.net.Uri;
public class Intent {
    public static final String ACTION_VIEW = "view";
    public static final int FLAG_ACTIVITY_NEW_TASK = 1;
    public final Uri uri;
    public Intent(String action, Uri u) { uri = u; }
    public Intent addFlags(int f) { return this; }
}
