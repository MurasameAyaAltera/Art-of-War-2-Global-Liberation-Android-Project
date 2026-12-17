package android.view;
public class KeyEvent {
    public static final int ACTION_DOWN = 0, ACTION_UP = 1;
    public static final int KEYCODE_BACK = 4, KEYCODE_0 = 7, KEYCODE_9 = 16, KEYCODE_STAR = 17, KEYCODE_POUND = 18,
            KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22, KEYCODE_DPAD_CENTER = 23,
            KEYCODE_ENTER = 66, KEYCODE_MENU = 82;
    private final int action, code;
    public KeyEvent(int action, int code) { this.action = action; this.code = code; }
    public int getKeyCode() { return code; }
    public int getAction() { return action; }
    public int getRepeatCount() { return 0; }
}
