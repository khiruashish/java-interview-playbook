import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.Function;

/**
 * Threading programs that interviewers ask you to write, each with a check.
 * Needs Java 21 or later (virtual threads). Run: java ConcurrencyExamples.java
 */
public class ConcurrencyExamples {

    // ---------- 1. Producer-consumer ----------

    /** Bounded buffer with wait/notifyAll. The classic whiteboard answer. */
    static class WaitNotifyBuffer<T> {
        private final Queue<T> items = new ArrayDeque<>();
        private final int capacity;

        WaitNotifyBuffer(int capacity) { this.capacity = capacity; }

        synchronized void put(T item) throws InterruptedException {
            while (items.size() == capacity) wait();   // while, not if
            items.add(item);
            notifyAll();
        }

        synchronized T take() throws InterruptedException {
            while (items.isEmpty()) wait();
            T item = items.remove();
            notifyAll();
            return item;
        }
    }

    /** Same buffer with a Lock and two Conditions, so we wake only the side that can proceed. */
    static class ConditionBuffer<T> {
        private final Queue<T> items = new ArrayDeque<>();
        private final int capacity;
        private final Lock lock = new ReentrantLock();
        private final Condition notFull = lock.newCondition();
        private final Condition notEmpty = lock.newCondition();

        ConditionBuffer(int capacity) { this.capacity = capacity; }

        void put(T item) throws InterruptedException {
            lock.lock();
            try {
                while (items.size() == capacity) notFull.await();
                items.add(item);
                notEmpty.signal();
            } finally {
                lock.unlock();
            }
        }

        T take() throws InterruptedException {
            lock.lock();
            try {
                while (items.isEmpty()) notEmpty.await();
                T item = items.remove();
                notFull.signal();
                return item;
            } finally {
                lock.unlock();
            }
        }
    }

    interface Put { void put(int i) throws InterruptedException; }
    interface Take { int take() throws InterruptedException; }

    /** 2 producers and 2 consumers move 1..1000. Returns the sum of what was consumed. */
    static long runBuffer(Put put, Take take) throws Exception {
        AtomicLong sum = new AtomicLong();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            for (int p = 0; p < 2; p++) {
                int from = p * 500 + 1;
                pool.submit(() -> { for (int i = from; i < from + 500; i++) put.put(i); return null; });
                pool.submit(() -> { for (int i = 0; i < 500; i++) sum.addAndGet(take.take()); return null; });
            }
        }
        return sum.get();
    }

    // ---------- 2. Print odd and even in turn with two threads ----------

    static List<Integer> oddEven(int max) throws InterruptedException {
        List<Integer> out = new ArrayList<>();
        Object lock = new Object();
        int[] next = {1};
        Function<Integer, Runnable> worker = remainder -> () -> {
            synchronized (lock) {
                while (next[0] <= max) {
                    if (next[0] % 2 == remainder) {
                        out.add(next[0]++);
                        lock.notifyAll();
                    } else {
                        try { lock.wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                    }
                }
            }
        };
        Thread odd = new Thread(worker.apply(1), "odd");
        Thread even = new Thread(worker.apply(0), "even");
        even.start(); odd.start();
        odd.join(); even.join();
        return out;
    }

    // ---------- 3. Race condition, and three fixes ----------

    static int count(int threads, int perThread, Runnable increment, Callable<Integer> read) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++)
                pool.submit(() -> { for (int i = 0; i < perThread; i++) increment.run(); });
        }
        return read.call();
    }

    static volatile int volatileCounter;       // visible, but ++ is still three steps
    static int lockedCounter;
    static synchronized void lockedIncrement() { lockedCounter++; }

    // ---------- 4. Deadlock: cause it, detect it, avoid it ----------

    static class Account {
        final int id; long balance; final Lock lock = new ReentrantLock();
        Account(int id, long balance) { this.id = id; this.balance = balance; }
    }

    /** Always lock the lower id first. No circular wait, so no deadlock. */
    static void transfer(Account from, Account to, long amount) {
        Account first = from.id < to.id ? from : to;
        Account second = first == from ? to : from;
        first.lock.lock();
        try {
            second.lock.lock();
            try { from.balance -= amount; to.balance += amount; } finally { second.lock.unlock(); }
        } finally { first.lock.unlock(); }
    }

    /** Two daemon threads take two monitors in opposite order. The JVM can report it. */
    static int makeAndDetectDeadlock() throws InterruptedException {
        Object a = new Object(), b = new Object();
        CountDownLatch bothHoldOne = new CountDownLatch(2);
        for (Object[] order : new Object[][]{{a, b}, {b, a}}) {
            Thread t = new Thread(() -> {
                synchronized (order[0]) {
                    bothHoldOne.countDown();
                    try { bothHoldOne.await(); } catch (InterruptedException e) { return; }
                    synchronized (order[1]) { throw new AssertionError("unreachable"); }
                }
            });
            t.setDaemon(true);      // so the program can still exit
            t.start();
        }
        for (int i = 0; i < 100; i++) {
            long[] ids = ManagementFactory.getThreadMXBean().findDeadlockedThreads();
            if (ids != null) return ids.length;
            Thread.sleep(20);
        }
        return 0;
    }

    // ---------- 5. Synchronizers ----------

    /** Semaphore: at most `permits` tasks inside at once. Returns the highest number seen. */
    static int maxConcurrent(int permits, int tasks) throws Exception {
        Semaphore gate = new Semaphore(permits);
        AtomicInteger inside = new AtomicInteger(), max = new AtomicInteger();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < tasks; i++) pool.submit(() -> {
                gate.acquire();
                try {
                    max.accumulateAndGet(inside.incrementAndGet(), Math::max);
                    Thread.sleep(5);
                } finally {
                    inside.decrementAndGet();
                    gate.release();
                }
                return null;
            });
        }
        return max.get();
    }

    /** CyclicBarrier is reusable: 3 workers meet at the end of each of 4 rounds. */
    static int barrierRounds() {
        AtomicInteger rounds = new AtomicInteger();
        CyclicBarrier barrier = new CyclicBarrier(3, rounds::incrementAndGet);
        try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
            for (int w = 0; w < 3; w++) pool.submit(() -> { for (int r = 0; r < 4; r++) barrier.await(); return null; });
        }
        return rounds.get();
    }

    // ---------- 6. Read-mostly cache ----------

    static class ReadWriteCache<K, V> {
        private final Map<K, V> map = new HashMap<>();
        private final ReadWriteLock lock = new ReentrantReadWriteLock();
        final AtomicInteger loads = new AtomicInteger();

        V get(K key, Function<K, V> loader) {
            lock.readLock().lock();
            try { V v = map.get(key); if (v != null) return v; } finally { lock.readLock().unlock(); }
            // A read lock cannot be upgraded. Release it, take the write lock, and check again.
            lock.writeLock().lock();
            try {
                return map.computeIfAbsent(key, k -> { loads.incrementAndGet(); return loader.apply(k); });
            } finally { lock.writeLock().unlock(); }
        }
    }

    // ---------- 7. CompletableFuture ----------

    static String dashboard(Executor pool) {
        CompletableFuture<String> user = CompletableFuture.supplyAsync(() -> "Asha", pool);
        CompletableFuture<Integer> orders = CompletableFuture.supplyAsync(() -> 3, pool);
        CompletableFuture<String> ads = CompletableFuture.<String>supplyAsync(() -> { throw new IllegalStateException("ads down"); }, pool)
                .exceptionally(e -> "no ads");
        return user.thenCombine(orders, (u, o) -> u + ":" + o).thenCombine(ads, (x, y) -> x + ":" + y).join();
    }

    static String slowCallWithFallback() {
        return CompletableFuture.supplyAsync(() -> { sleep(2000); return "real"; })
                .completeOnTimeout("fallback", 50, TimeUnit.MILLISECONDS).join();
    }

    // ---------- 8. Stopping work ----------

    /** Interrupt is a request. The task must notice it and stop. */
    static boolean stopsOnInterrupt() throws InterruptedException {
        AtomicBoolean cleaned = new AtomicBoolean();
        Thread t = new Thread(() -> {
            try { while (!Thread.currentThread().isInterrupted()) Thread.sleep(1000); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }   // sleep cleared the flag
            finally { cleaned.set(true); }
        });
        t.start(); t.interrupt(); t.join(2000);
        return cleaned.get() && !t.isAlive();
    }

    static List<Thread.State> states() throws InterruptedException {
        List<Thread.State> seen = new ArrayList<>();
        Thread t = new Thread(() -> sleep(200));
        seen.add(t.getState());
        t.start();
        while (t.getState() == Thread.State.RUNNABLE) Thread.onSpinWait();
        seen.add(t.getState());
        t.join();
        seen.add(t.getState());
        return seen;
    }

    // ---------- 9. Virtual threads ----------

    static long tenThousandSleeps() {
        long start = System.nanoTime();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 10_000; i++) pool.submit(() -> sleep(200));
        }
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    // ---------- helpers ----------

    static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    static int checks;
    static void check(String name, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(name + ": expected " + expected + " but got " + actual);
        checks++;
        System.out.println("ok  " + name);
    }

    public static void main(String[] args) throws Exception {
        WaitNotifyBuffer<Integer> b1 = new WaitNotifyBuffer<>(5);
        check("buffer with wait/notifyAll", 500_500L, runBuffer(b1::put, b1::take));
        ConditionBuffer<Integer> b2 = new ConditionBuffer<>(5);
        check("buffer with Conditions", 500_500L, runBuffer(b2::put, b2::take));
        BlockingQueue<Integer> b3 = new ArrayBlockingQueue<>(5);
        check("buffer with BlockingQueue", 500_500L, runBuffer(b3::put, b3::take));

        check("odd-even", List.of(1, 2, 3, 4, 5, 6, 7), oddEven(7));

        AtomicInteger atomic = new AtomicInteger();
        LongAdder adder = new LongAdder();
        check("AtomicInteger", 800_000, count(8, 100_000, atomic::incrementAndGet, atomic::get));
        check("LongAdder", 800_000, count(8, 100_000, adder::increment, adder::intValue));
        check("synchronized", 800_000, count(8, 100_000, ConcurrencyExamples::lockedIncrement, () -> lockedCounter));
        int racy = count(8, 100_000, () -> volatileCounter++, () -> volatileCounter);
        System.out.println("    volatile++ reached " + racy + " of 800000 (usually fewer: updates are lost)");

        Account x = new Account(1, 1000), y = new Account(2, 1000);
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 2000; i++) { boolean even = i % 2 == 0; pool.submit(() -> transfer(even ? x : y, even ? y : x, 1)); }
        }
        check("ordered locks: no deadlock, money kept", 2000L, x.balance + y.balance);
        check("JVM detects a deadlock", 2, makeAndDetectDeadlock());

        check("semaphore limit", 3, maxConcurrent(3, 50));
        check("barrier reused", 4, barrierRounds());

        ReadWriteCache<String, Integer> cache = new ReadWriteCache<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 100; i++) pool.submit(() -> cache.get("key", String::length));
        }
        check("cache loads once", 1, cache.loads.get());

        try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
            check("combine futures, one failing", "Asha:3:no ads", dashboard(pool));
        }
        check("timeout with fallback", "fallback", slowCallWithFallback());
        check("interrupt stops the task", true, stopsOnInterrupt());
        check("thread states", List.of(Thread.State.NEW, Thread.State.TIMED_WAITING, Thread.State.TERMINATED), states());

        Thread done = new Thread(() -> {});
        done.start(); done.join();
        boolean threw = false;
        try { done.start(); } catch (IllegalThreadStateException e) { threw = true; }
        check("cannot start a thread twice", true, threw);

        long ms = tenThousandSleeps();
        System.out.println("    10,000 virtual threads, each sleeping 200 ms, took " + ms + " ms");
        check("virtual threads run together", true, ms < 20_000);

        System.out.println("\nAll " + checks + " checks passed.");
    }
}
