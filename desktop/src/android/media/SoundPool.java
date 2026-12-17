package android.media;

import java.io.File;
import java.util.HashMap;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

/** SoundPool di atas javax.sound Clip: tiap sampel punya sampai 4 Clip (dibuka saat pertama dibutuhkan). */
public class SoundPool {
    public interface OnLoadCompleteListener { void onLoadComplete(SoundPool p, int sampleId, int status); }
    public static class Builder {
        public Builder setMaxStreams(int n) { return this; }
        public Builder setAudioAttributes(AudioAttributes a) { return this; }
        public SoundPool build() { return new SoundPool(); }
    }
    private static final int VOICES = 4;
    private static final class Sample { javax.sound.sampled.AudioFormat fmt; byte[] pcm; final Clip[] clips = new Clip[VOICES]; int next; }
    private final HashMap<Integer, Sample> samples = new HashMap<Integer, Sample>();
    private final HashMap<Integer, Clip> streams = new HashMap<Integer, Clip>();
    private OnLoadCompleteListener listener;
    private int ids, streamIds;

    public void setOnLoadCompleteListener(OnLoadCompleteListener l) { listener = l; }
    public int load(String path, int priority) {
        final int id;
        int status = 0;
        Sample s = new Sample();
        try (AudioInputStream in = AudioSystem.getAudioInputStream(new File(path))) {
            javax.sound.sampled.AudioFormat f = in.getFormat();
            AudioInputStream use = in;
            if (f.getEncoding() != javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED || f.getSampleSizeInBits() != 16) {
                f = new javax.sound.sampled.AudioFormat(f.getSampleRate(), 16, f.getChannels(), true, false);
                use = AudioSystem.getAudioInputStream(f, in);
            }
            s.fmt = f;
            s.pcm = use.readAllBytes();
        } catch (Exception e) { System.out.println("sfx decode: " + e); status = 1; }
        synchronized (this) { id = ++ids; samples.put(id, s); }
        final int st = status;
        // seperti Android: listener dipanggil setelah load() kembali
        Thread t = new Thread(() -> { try { Thread.sleep(5); } catch (InterruptedException e) { } if (listener != null) listener.onLoadComplete(this, id, st); });
        t.setDaemon(true);
        t.start();
        return id;
    }
    public synchronized int play(int id, float l, float r, int priority, int loop, float rate) {
        Sample s = samples.get(id);
        if (s == null || s.pcm == null) return 0;
        try {
            int i = s.next;
            s.next = (i + 1) % VOICES;
            Clip c = s.clips[i];
            if (c == null) { c = AudioSystem.getClip(); c.open(s.fmt, s.pcm, 0, s.pcm.length); s.clips[i] = c; }
            c.stop();
            c.setFramePosition(0);
            volume(c, l);
            if (loop == 0) c.start(); else c.loop(loop < 0 ? Clip.LOOP_CONTINUOUSLY : loop);
            streams.put(++streamIds, c);
            return streamIds;
        } catch (Exception e) { return 0; }
    }
    private static void volume(Clip c, float v) {
        if (!c.isControlSupported(FloatControl.Type.MASTER_GAIN)) return;
        FloatControl g = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
        float db = (float) (20 * Math.log10(Math.max(0.0001f, v)));
        g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), db)));
    }
    public synchronized void stop(int stream) { Clip c = streams.remove(stream); if (c != null) c.stop(); }
    public synchronized void setVolume(int stream, float l, float r) { Clip c = streams.get(stream); if (c != null) volume(c, l); }
}
