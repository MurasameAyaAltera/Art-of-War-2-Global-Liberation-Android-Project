package javax.microedition.media;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class Manager {
    public static final String TONE_DEVICE_LOCATOR = "device://tone";
    private Manager() { }

    public static Player createPlayer(InputStream stream, String type) throws IOException, MediaException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = stream.read(buf)) > 0) bo.write(buf, 0, n);
        byte[] data = bo.toByteArray();
        // WAV pendek (efek suara) -> SoundPool: tanpa antrean/prepare per slot. Selain itu (musik, midi, mp3) tetap MediaPlayer.
        if (type != null && type.toLowerCase().contains("wav")) return new SfxPlayer(data, type);
        // BGM folder data: game selalu menyebut audio/midi, jadi kenali MP3 dari magic-nya.
        if (com.aowmod.gl.android.BgmFolder.isMp3(data)) type = "audio/mpeg";
        else if (com.aowmod.gl.android.BgmFolder.isMidi(data)) type = "audio/midi";
        return new AndroidPlayer(new ByteArrayInputStream(data), type);
    }

    public static Player createPlayer(String locator) throws IOException, MediaException {
        throw new MediaException("unsupported locator: " + locator);
    }

    public static String[] getSupportedContentTypes(String protocol) {
        return new String[] { "audio/x-wav", "audio/midi", "audio/mpeg" };
    }
}
