package javax.microedition.media;

import android.media.MediaPlayer;

import com.aowmod.gl.android.Host;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.microedition.media.control.VolumeControl;

/**
 * JSR-135 Player di atas android.media.MediaPlayer. SEMUA panggilan MediaPlayer (prepare/start/pause/setVolume/seek/release) dijalankan
 * di SATU thread audio ("AoW-Audio"), berurutan, sehingga thread game tidak pernah menunggu binder mediaserver (rekaman v36: 40-65% waktu thread
 * game habis di MediaPlayer._start/_setVolume saat pertempuran ramai). State (state/loops/level/listener) dikelola langsung di thread pemanggil.
 */
final class AndroidPlayer implements Player, VolumeControl {
    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final LinkedBlockingQueue<Runnable> QUEUE = new LinkedBlockingQueue<Runnable>();
    private static final ThreadPoolExecutor AUDIO = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, QUEUE, new ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r, "AoW-Audio"); t.setDaemon(true); return t; }
    });
    /** Bila antrean audio lebih panjang dari ini, efek suara baru dilewati (lebih baik hilang satu efek daripada menumpuk tertunda). */
    private static final int MAX_BACKLOG = 24;

    private final byte[] data;
    private final File tmp;
    private final String type;
    private volatile MediaPlayer mp;              // hanya disentuh thread audio (getter membaca saja)
    private volatile int state = UNREALIZED;
    private int loops = 1, played;
    private int level = 100;
    private boolean muted;
    private PlayerListener listener;
    private boolean prepSubmitted;
    private float applied = -1f;                  // volume terakhir yang dipasang ke mp (thread audio)

    AndroidPlayer(InputStream is, String type) throws IOException {
        this.type = type;
        Host.log("snd create " + type);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        data = bo.toByteArray();                  // file cache ditulis nanti di thread audio
        tmp = new File(Host.cacheDir(), "snd" + COUNTER.incrementAndGet() + ".bin");
    }

    private static void post(final Runnable r) {
        try {
            AUDIO.execute(new Runnable() {
                public void run() { try { r.run(); } catch (Throwable t) { Host.log("snd task FAIL " + t); } }
            });
        } catch (RejectedExecutionException ignored) { }
    }

    // ---- hanya di thread audio ----
    private void applyVolume() {
        MediaPlayer m = mp;
        if (m == null) return;
        float v;
        synchronized (this) { v = muted ? 0f : level / 100f; }
        if (v == applied) return;
        applied = v;
        try { m.setVolume(v, v); } catch (Exception ignored) { }
    }

    private void prepareNow() {
        if (state == CLOSED) return;
        try {
            long t0 = System.currentTimeMillis();
            FileOutputStream os = new FileOutputStream(tmp);
            try { os.write(data); } finally { os.close(); }
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(tmp.getPath());
            m.prepare();
            boolean lp;
            synchronized (this) { lp = loops == -1; }
            m.setLooping(lp);
            m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer p) { completed(); }
            });
            mp = m;
            applied = -1f;
            applyVolume();
            long dt = System.currentTimeMillis() - t0;
            if (dt > 300) Host.log("snd prepare slow " + dt + "ms");
        } catch (Exception e) {
            Host.log("snd prepare FAIL " + e);
            // BGM folder yang rusak: jatuh ke BGM bawaan, jangan diam selamanya.
            com.aowmod.gl.android.BgmFolder.onPrepareFailed();
        }
    }

    private void pauseNow() {
        MediaPlayer m = mp;
        if (m != null) { try { m.pause(); } catch (Exception ignored) { } }
    }

    // ---- thread pemanggil (tidak menunggu MediaPlayer) ----
    private synchronized void ensurePrepared() {
        if (state == CLOSED) throw new IllegalStateException("closed");
        if (prepSubmitted) return;
        prepSubmitted = true;
        if (state == UNREALIZED) state = PREFETCHED;
        post(new Runnable() { public void run() { prepareNow(); } });
    }

    private void completed() {
        PlayerListener l = null;
        boolean again;
        synchronized (this) {
            if (state != STARTED) return;
            played++;
            again = loops > 1 && played < loops;
            if (!again) { state = PREFETCHED; l = listener; }
        }
        if (again) {
            post(new Runnable() {
                public void run() { MediaPlayer m = mp; if (m != null) { m.seekTo(0); m.start(); } }
            });
            return;
        }
        if (l != null) l.playerUpdate(this, PlayerListener.END_OF_MEDIA, Long.valueOf(0));
    }

    public synchronized void realize() throws MediaException { ensurePrepared(); }
    public synchronized void prefetch() throws MediaException { ensurePrepared(); }

    public void start() throws MediaException {
        PlayerListener l;
        synchronized (this) {
            ensurePrepared();
            if (state == STARTED) return;
            if (QUEUE.size() > MAX_BACKLOG) return;     // thread audio kewalahan: lewati efek ini
            played = 0;
            state = STARTED;
            l = listener;
        }
        post(new Runnable() {
            public void run() {
                applyVolume();
                MediaPlayer m = mp;
                boolean ok = false;
                if (m != null) { try { m.start(); ok = true; } catch (Exception e) { Host.log("snd start FAIL " + e); } }
                if (!ok) synchronized (AndroidPlayer.this) { if (state == STARTED) state = PREFETCHED; }   // jangan tersangkut STARTED
            }
        });
        if (l != null) l.playerUpdate(this, PlayerListener.STARTED, Long.valueOf(0));
    }

    public void stop() throws MediaException {
        PlayerListener l;
        synchronized (this) {
            if (state != STARTED) return;
            state = PREFETCHED;
            l = listener;
        }
        post(new Runnable() { public void run() { pauseNow(); } });
        if (l != null) l.playerUpdate(this, PlayerListener.STOPPED, Long.valueOf(0));
    }

    public void deallocate() {
        boolean was;
        synchronized (this) {
            was = state == STARTED;
            if (state != CLOSED && state != UNREALIZED) state = PREFETCHED;
        }
        if (was) post(new Runnable() { public void run() { pauseNow(); } });
    }

    public void close() {
        PlayerListener l;
        synchronized (this) {
            if (state == CLOSED) return;
            state = CLOSED;
            l = listener;
        }
        post(new Runnable() {
            public void run() {
                MediaPlayer m = mp;
                mp = null;
                if (m != null) {
                    try { m.stop(); } catch (Exception ignored) { }
                    m.release();
                }
                tmp.delete();
            }
        });
        if (l != null) l.playerUpdate(this, PlayerListener.CLOSED, null);
    }

    public int getState() { return state; }

    public void setLoopCount(int count) {
        if (count == 0) throw new IllegalArgumentException();
        synchronized (this) { loops = count; }
        final boolean lp = count == -1;
        post(new Runnable() {
            public void run() { MediaPlayer m = mp; if (m != null) m.setLooping(lp); }
        });
    }

    public long getDuration() {
        MediaPlayer m = mp;
        if (m == null) return TIME_UNKNOWN;
        try { return m.getDuration() * 1000L; } catch (Exception e) { return TIME_UNKNOWN; }
    }

    public long getMediaTime() {
        MediaPlayer m = mp;
        if (m == null) return 0;
        try { return m.getCurrentPosition() * 1000L; } catch (Exception e) { return 0; }
    }

    public long setMediaTime(long now) throws MediaException {
        ensurePrepared();
        final int ms = (int) (now / 1000L);
        post(new Runnable() {
            public void run() { MediaPlayer m = mp; if (m != null) m.seekTo(ms); }
        });
        return now;
    }

    public String getContentType() { return type; }
    public synchronized void addPlayerListener(PlayerListener l) { listener = l; }
    public synchronized void removePlayerListener(PlayerListener l) { if (listener == l) listener = null; }

    public Control[] getControls() { return new Control[] { this }; }
    public Control getControl(String name) {
        if (name != null && name.endsWith("VolumeControl")) return this;
        return null;
    }

    // VolumeControl: saat belum STARTED, volume dipasang oleh tugas start; saat berjalan, kirim perubahan ke thread audio
    private void volumeChanged() {
        if (state == STARTED && QUEUE.size() <= MAX_BACKLOG) post(new Runnable() { public void run() { applyVolume(); } });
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
