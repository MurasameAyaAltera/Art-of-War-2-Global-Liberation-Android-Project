package com.aowmod.gl.android;
import java.io.File;
/** Stub desktop untuk MapSyncTest: root bisa diganti per skenario. */
public final class Host {
    public static File root = new File(System.getProperty("aow2.home", "/tmp/aow2-mapsync"));
    private Host() { }
    public static void log(String s) { if (!s.startsWith("rms open")) System.out.println("  [host] " + s); }
    public static File dir(String name) { File d = new File(root, name); d.mkdirs(); return d; }
}
