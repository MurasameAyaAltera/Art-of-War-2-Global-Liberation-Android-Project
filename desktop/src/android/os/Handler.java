package android.os;

import java.util.HashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public class Handler {
    private static final ScheduledExecutorService EX = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ui-handler"); t.setDaemon(true); return t; });
    private final HashMap<Runnable, ScheduledFuture<?>> pending = new HashMap<Runnable, ScheduledFuture<?>>();
    public Handler(Looper l) { }
    public synchronized boolean postDelayed(Runnable r, long ms) { pending.put(r, EX.schedule(r, ms, TimeUnit.MILLISECONDS)); return true; }
    public synchronized void removeCallbacks(Runnable r) { ScheduledFuture<?> f = pending.remove(r); if (f != null) f.cancel(false); }
    public boolean post(Runnable r) { EX.execute(r); return true; }
}
