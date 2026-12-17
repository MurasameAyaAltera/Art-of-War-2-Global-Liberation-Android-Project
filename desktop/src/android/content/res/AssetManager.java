package android.content.res;

import java.io.IOException;
import java.io.InputStream;

/** assets/ dibaca dari classpath (folder /assets di dalam jar). */
public class AssetManager {
    public InputStream open(String name) throws IOException {
        InputStream in = AssetManager.class.getResourceAsStream("/assets/" + name);
        if (in == null) throw new java.io.FileNotFoundException(name);
        return new java.io.BufferedInputStream(in);
    }
}
