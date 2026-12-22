package javax.microedition.lcdui;
/** Stub desktop: tidak ada game hidup, jadi MapSync hanya menyinkronkan berkas+RMS. */
public final class Bridge {
    private Bridge() { }
    public static Object current() { return null; }
    public static void postGame(Runnable r) { }
}
