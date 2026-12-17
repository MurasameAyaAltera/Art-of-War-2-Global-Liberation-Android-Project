package android.os;
public class Process {
    public static final int THREAD_PRIORITY_DISPLAY = -4;
    public static void setThreadPriority(int p) { }
    public static int myPid() { return 0; }
    public static void killProcess(int pid) { System.exit(0); }
}
