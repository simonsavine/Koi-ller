import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Each "enemy" decides a move every 16 ms. Compare: one platform thread per enemy, a fixed scheduled pool, one virtual thread per enemy. */
public class EnemyBench {
    static final AtomicLong decisions = new AtomicLong();
    static volatile boolean running = true;
    static void think(double[] dir, Random r) { dir[0] = r.nextDouble() - 0.5; dir[1] = r.nextDouble() - 0.5; decisions.incrementAndGet(); }

    public static void main(String[] a) throws Exception {
        String mode = a[0]; int n = Integer.parseInt(a[1]);
        long t0 = System.nanoTime();
        List<Thread> threads = new ArrayList<>();
        ScheduledExecutorService pool = null; ExecutorService vexec = null;
        try {
            switch (mode) {
                case "thread" -> { for (int i = 0; i < n; i++) { Thread t = new Thread(EnemyBench::loop); t.start(); threads.add(t); } }
                case "pool" -> { pool = Executors.newScheduledThreadPool(a.length > 2 ? Integer.parseInt(a[2]) : Runtime.getRuntime().availableProcessors());
                                 for (int i = 0; i < n; i++) { double[] d = new double[2]; Random r = new Random(i);
                                     pool.scheduleAtFixedRate(() -> think(d, r), 0, 16, TimeUnit.MILLISECONDS); } }
                case "virtual" -> { for (int i = 0; i < n; i++) threads.add(Thread.ofVirtual().start(EnemyBench::loop)); }
            }
        } catch (Throwable e) { System.out.printf("%s n=%d FAILED after %d enemies: %s%n", mode, n, threads.size(), e); System.exit(0); }
        long startMs = (System.nanoTime() - t0) / 1_000_000;
        Thread.sleep(1000); decisions.set(0); Thread.sleep(2000);
        long perSec = decisions.get() / 2;
        int os = ManagementFactory.getThreadMXBean().getThreadCount();
        long pid = ProcessHandle.current().pid();
        Process p = new ProcessBuilder("ps", "-o", "rss=", "-p", Long.toString(pid)).start();
        long rssMb = Long.parseLong(new String(p.getInputStream().readAllBytes()).trim()) / 1024;
        System.out.printf("%-7s enemies=%5d  JVM platform threads=%5d  memory(RSS)=%4d MB  start=%4d ms  decisions/s=%7d (ideal %d)%n",
                mode, n, os, rssMb, startMs, perSec, n * 1000 / 16);
        running = false; if (pool != null) pool.shutdownNow(); System.exit(0);
    }
    static void loop() { double[] d = new double[2]; Random r = new Random();
        while (running) { think(d, r); try { Thread.sleep(16); } catch (InterruptedException e) { return; } } }
}
