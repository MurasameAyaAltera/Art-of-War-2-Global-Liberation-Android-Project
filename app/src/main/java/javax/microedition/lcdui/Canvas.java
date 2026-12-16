package javax.microedition.lcdui;

public abstract class Canvas extends Displayable {
    public static final int KEY_NUM0 = 48, KEY_NUM1 = 49, KEY_NUM2 = 50, KEY_NUM3 = 51, KEY_NUM4 = 52,
            KEY_NUM5 = 53, KEY_NUM6 = 54, KEY_NUM7 = 55, KEY_NUM8 = 56, KEY_NUM9 = 57,
            KEY_STAR = 42, KEY_POUND = 35;
    public static final int UP = 1, LEFT = 2, RIGHT = 5, DOWN = 6, FIRE = 8,
            GAME_A = 9, GAME_B = 10, GAME_C = 11, GAME_D = 12;

    protected Canvas() { }

    protected abstract void paint(Graphics g);

    public void repaint() { Display.repaintFromGame(); }
    public void repaint(int x, int y, int w, int h) { Display.dirty = true; }
    public final void serviceRepaints() { Display.dirty = true; }
    public void setFullScreenMode(boolean mode) { }
    public boolean isDoubleBuffered() { return true; }
    public boolean hasPointerEvents() { return true; }
    public boolean hasPointerMotionEvents() { return true; }
    public boolean hasRepeatEvents() { return false; }

    public int getGameAction(int keyCode) {
        switch (keyCode) {
            case -1: case 50: return UP;
            case -2: case 56: return DOWN;
            case -3: case 52: return LEFT;
            case -4: case 54: return RIGHT;
            case -5: case 53: return FIRE;
            case 49: return GAME_A;
            case 51: return GAME_B;
            case 55: return GAME_C;
            case 57: return GAME_D;
            default: return 0;
        }
    }

    public int getKeyCode(int gameAction) {
        switch (gameAction) {
            case UP: return -1;
            case DOWN: return -2;
            case LEFT: return -3;
            case RIGHT: return -4;
            case FIRE: return -5;
            case GAME_A: return 49;
            case GAME_B: return 51;
            case GAME_C: return 55;
            case GAME_D: return 57;
            default: throw new IllegalArgumentException();
        }
    }

    // The game scans key codes and treats names containing "SOFT" + "1"/"2" as the soft keys.
    public String getKeyName(int keyCode) {
        switch (keyCode) {
            case -6: return "SOFT1";
            case -7: return "SOFT2";
            case -1: return "UP";
            case -2: return "DOWN";
            case -3: return "LEFT";
            case -4: return "RIGHT";
            case -5: return "SELECT";
            case 42: return "*";
            case 35: return "#";
            default:
                if (keyCode >= 48 && keyCode <= 57) return String.valueOf((char) keyCode);
                throw new IllegalArgumentException();
        }
    }

    protected void keyPressed(int keyCode) { }
    protected void keyReleased(int keyCode) { }
    protected void keyRepeated(int keyCode) { }
    protected void pointerPressed(int x, int y) { }
    protected void pointerReleased(int x, int y) { }
    protected void pointerDragged(int x, int y) { }
    protected void showNotify() { }
    protected void hideNotify() { }
}
