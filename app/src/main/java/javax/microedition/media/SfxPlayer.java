package javax.microedition.media;

import android.media.AudioAttributes;
import android.media.SoundPool;

import com.aowmod.gl.android.Host;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import javax.microedition.media.control.VolumeControl;

/**
 * Player efek suara (WAV pendek) di atas SoundPool. Beda dengan AndroidPlayer (MediaPlayer, satu thread audio, antrean):
 * - WAV di-decode SEKALI ke memori dan dibagi ke semua slot Player yang berisi data sama (game membuat 4 slot per suara),
 * - play()/stop() tidak lewat antrean sehingga tidak telat dan tidak ada efek yang dibuang karena antrean penuh,
 * - tidak ada 116 instance MediaPlayer (batas sistem -> prepare gagal -> slot bisu selamanya),
 * - start() saat masih berbunyi = ulang dari awal (efek berulang cepat tetap terdengar), tanpa seek/prepare.
 * State STARTED dihitung dari durasi WAV (SoundPool tidak punya callback selesai).
 */
final class SfxPlayer implements Player, VolumeControl {
    private static final int MAX_STREAMS = 24;
    /** Bila sampel belum selesai dimuat, permintaan play yang lebih tua dari ini dibuang (jangan bunyi telat). */
    private static final long PENDING_MAX_MS = 400;

    private static final class Sample {
        int id;                       // soundId SoundPool (diisi thread loader)
        volatile boolean loaded;
        volatile boolean failed;
        long durMs;
        // permintaan play yang tertunda selama memuat (hanya yang terakhir)
        SfxPlayer pendingOwner;
        long pendingAt;
    }

    private static final HashMap<Long, Sample> CACHE = new HashMap<Long, Sample>();
    private static final HashMap<Integer, Sample> BY_ID = new HashMap<Integer, Sample>();
    private static SoundPool pool;
    private static int counter;
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(new ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r, "AoW-SfxLoad"); t.setDaemon(true); return t; }
    });

    private static synchronized SoundPool pool() {
        if (pool == null) {
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            SoundPool sp = new SoundPool.Builder().setMaxStreams(MAX_STREAMS).setAudioAttributes(aa).build();
            sp.setOnLoadCompleteListener(new SoundPool.OnLoadCompleteListener() {
                public void onLoadComplete(SoundPool p, int sampleId, int status) { loadDone(sampleId, status); }
            });
            pool = sp;
        }
        return pool;
    }

    private static void loadDone(int sampleId, int status) {
        Sample s;
        SfxPlayer owner = null;
        synchronized (SfxPlayer.class) {
            s = BY_ID.get(Integer.valueOf(sampleId));
            if (s == null) return;
            if (status == 0) s.loaded = true; else { s.failed = true; Host.log("sfx load FAIL status=" + status); }
            if (s.loaded && s.pendingOwner != null && System.currentTimeMillis() - s.pendingAt <= PENDING_MAX_MS) owner = s.pendingOwner;
            s.pendingOwner = null;
        }
        if (owner != null) owner.playNow();
    }

    private static Sample obtain(final byte[] data) {
        long key = ((long) Arrays.hashCode(data) << 32) ^ data.length;
        final Sample s;
        synchronized (SfxPlayer.class) {
            Sample old = CACHE.get(Long.valueOf(key));
            if (old != null) return old;
            s = new Sample();
            s.durMs = wavDurationMs(data);
            CACHE.put(Long.valueOf(key), s);
            counter++;
        }
        final int n;
        synchronized (SfxPlayer.class) { n = counter; }
        LOADER.execute(new Runnable() {
            public void run() {
                try {
                    File f = new File(Host.cacheDir(), "sfx" + n + ".wav");
                    FileOutputStream os = new FileOutputStream(f);
                    try { os.write(data); } finally { os.close(); }
                    SoundPool sp = pool();
                    synchronized (SfxPlayer.class) {
                        int id = sp.load(f.getPath(), 1);
                        s.id = id;
                        BY_ID.put(Integer.valueOf(id), s);
                    }
                    Host.log("sfx load " + data.length + "B " + s.durMs + "ms");
                } catch (Throwable t) {
                    s.failed = true;
                    Host.log("sfx load FAIL " + t);
                }
            }
        });
        return s;
    }

    /** Durasi WAV PCM dari header (ms); 0 bila tidak terbaca. */
    private static long wavDurationMs(byte[] d) {
        try {
            if (d.length < 44 || d[0] != 'R' || d[1] != 'I' || d[2] != 'F' || d[3] != 'F') return 0;
            int pos = 12;
            long byteRate = 0, dataLen = 0;
            while (pos + 8 <= d.length) {
                int len = (d[pos + 4] & 255) | (d[pos + 5] & 255) << 8 | (d[pos + 6] & 255) << 16 | (d[pos + 7] & 255) << 24;
                boolean fmt = d[pos] == 'f' && d[pos + 1] == 'm' && d[pos + 2] == 't';
                boolean dat = d[pos] == 'd' && d[pos + 1] == 'a' && d[pos + 2] == 't' && d[pos + 3] == 'a';
                if (fmt) {
                    byteRate = (d[pos + 16] & 255) | (d[pos + 17] & 255) << 8 | (d[pos + 18] & 255) << 16 | (long) (d[pos + 19] & 255) << 24;
                } else if (dat) {
                    dataLen = len < 0 || pos + 8 + len > d.length ? d.length - pos - 8 : len;
                    break;
                }
                if (len < 0) break;
                pos += 8 + len + (len & 1);
            }
            return byteRate > 0 ? dataLen * 1000L / byteRate : 0;
        } catch (Throwable t) { return 0; }
    }

    // ---- instance ----
    private final String type;
    private final Sample sample;
    private volatile int state = UNREALIZED;
    private int loops = 1;
    private int level = 100;
    private boolean muted;
    private PlayerListener listener;
    private int streamId;
    private volatile long endAt;

    SfxPlayer(byte[] data, String type) {
        this.type = type;
        this.sample = obtain(data);
    }

    private float vol() { synchronized (this) { return muted ? 0f : level / 100f; } }

    /** Bunyikan sekarang (boleh dari thread game atau callback load). */
    private void playNow() {
        Sample s = sample;
        if (!s.loaded) return;
        int lp;
        float v;
        synchronized (this) {
            if (state == CLOSED) return;
            lp = loops == -1 ? -1 : Math.max(0, loops - 1);
            v = vol();
            if (streamId != 0) { try { pool().stop(streamId); } catch (Throwable ignored) { } streamId = 0; }
        }
        int sid = 0;
        try { sid = pool().play(s.id, v, v, 1, lp, 1f); } catch (Throwable t) { Host.log("sfx play FAIL " + t); }
        synchronized (this) {
            streamId = sid;
            if (state != CLOSED) state = STARTED;
            endAt = loops == -1 ? Long.MAX_VALUE : System.currentTimeMillis() + Math.max(1, s.durMs) * Math.max(1, loops);
        }
    }

    private void ensure() {
        if (state == CLOSED) throw new IllegalStateException("closed");
        if (state == UNREALIZED) state = PREFETCHED;
    }

    public void realize() throws MediaException { ensure(); }
    public void prefetch() throws MediaException { ensure(); }

    public void start() throws MediaException {
        PlayerListener l;
        synchronized (this) {
            ensure();
            l = listener;
            state = STARTED;
            endAt = loops == -1 ? Long.MAX_VALUE : System.currentTimeMillis() + Math.max(1, sample.durMs) * Math.max(1, loops);
        }
        if (sample.loaded) {
            playNow();
        } else if (!sample.failed) {
            synchronized (SfxPlayer.class) {
                if (sample.loaded) { /* selesai tepat sekarang */ } else { sample.pendingOwner = this; sample.pendingAt = System.currentTimeMillis(); }
            }
            if (sample.loaded) playNow();
        }
        if (l != null) l.playerUpdate(this, PlayerListener.STARTED, Long.valueOf(0));
    }

    public void stop() throws MediaException {
        PlayerListener l;
        int sid;
        synchronized (this) {
            if (state != STARTED) return;
            state = PREFETCHED;
            l = listener;
            sid = streamId;
            streamId = 0;
        }
        if (sid != 0) { try { pool().stop(sid); } catch (Throwable ignored) { } }
        if (l != null) l.playerUpdate(this, PlayerListener.STOPPED, Long.valueOf(0));
    }

    public void deallocate() {
        try { stop(); } catch (Exception ignored) { }
    }

    public void close() {
        PlayerListener l;
        int sid;
        synchronized (this) {
            if (state == CLOSED) return;
            state = CLOSED;
            l = listener;
            sid = streamId;
            streamId = 0;
        }
        if (sid != 0) { try { pool().stop(sid); } catch (Throwable ignored) { } }
        if (l != null) l.playerUpdate(this, PlayerListener.CLOSED, null);
    }

    public int getState() {
        int st = state;
        if (st == STARTED && System.currentTimeMillis() >= endAt) {
            synchronized (this) { if (state == STARTED && System.currentTimeMillis() >= endAt) { state = PREFETCHED; streamId = 0; } }
            st = state;
        }
        return st;
    }

    public void setLoopCount(int count) {
        if (count == 0) throw new IllegalArgumentException();
        synchronized (this) { loops = count; }
    }

    public long getDuration() { return sample.durMs > 0 ? sample.durMs * 1000L : TIME_UNKNOWN; }
    public long getMediaTime() { return 0; }
    /** Efek pendek selalu diputar dari awal pada start(); seek tidak perlu. */
    public long setMediaTime(long now) throws MediaException { ensure(); return now; }
    public String getContentType() { return type; }
    public synchronized void addPlayerListener(PlayerListener l) { listener = l; }
    public synchronized void removePlayerListener(PlayerListener l) { if (listener == l) listener = null; }

    public Control[] getControls() { return new Control[] { this }; }
    public Control getControl(String name) {
        if (name != null && name.endsWith("VolumeControl")) return this;
        return null;
    }

    private void volumeChanged() {
        int sid;
        float v = vol();
        synchronized (this) { sid = state == STARTED ? streamId : 0; }
        if (sid != 0) { try { pool().setVolume(sid, v, v); } catch (Throwable ignored) { } }
    }
    public void setMute(boolean m) { synchronized (this) { muted = m; } volumeChanged(); }
    public boolean isMuted() { return muted; }
    public int setLevel(int l) {
        synchronized (this) { level = Math.max(0, Math.min(100, l)); }
        volumeChanged();
        return level;
    }
    public int getLevel() { return level; }
}
