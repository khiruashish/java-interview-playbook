### What states can a thread be in?
```java
void main() throws InterruptedException {
    Object lock = new Object();
    var t = new Thread(() -> { synchronized (lock) { } });
    System.out.println(t.getState());                       // prints NEW
    synchronized (lock) {
        t.start();
        while (t.getState() != Thread.State.BLOCKED) Thread.sleep(1);
        System.out.println(t.getState());                   // prints BLOCKED
    }
    t.join();
    System.out.println(t.getState());                       // prints TERMINATED
}
```
In a thread dump, the state tells you where to look. Many `BLOCKED` threads: they fight for one lock. Many `WAITING` in `getConnection`: the pool is empty. `RUNNABLE` can also mean waiting for the network, because Java does not see what the operating system does.

### `start()` vs `run()`? Can you start a thread twice?
```java
var t = new Thread(() -> System.out.println(Thread.currentThread().getName()), "worker");
t.run();              // prints main
t.start(); t.join();  // prints worker
try { t.start(); }
catch (IllegalThreadStateException e) { System.out.println("only once"); } // prints only once
```
`run()` printed `main`: no new thread was made, and the caller had to wait. Code with this mistake gives the right result, only slowly, so it often goes unnoticed. To run a task again, create a new thread or, better, submit it to an executor again.

### User thread vs daemon thread?
```java
var t = new Thread(() -> { try { Thread.sleep(60_000); } catch (InterruptedException e) { } });
t.setDaemon(true);
t.start();
System.out.println(t.isDaemon());                                  // prints true
System.out.println(Thread.ofVirtual().unstarted(() -> {}).isDaemon()); // prints true
```
This example ends at once, although the thread would sleep for a minute. Without `setDaemon(true)` the program would hang. That is also the answer to "my `main` finished, but the program does not stop": some pool with user threads was never shut down. Never write files in a daemon thread, because it can be cut off in the middle.

### How do you run T1, then T2, then T3?
```java
Runnable a = () -> System.out.println("T1"), b = () -> System.out.println("T2"), c = () -> System.out.println("T3");
CompletableFuture.runAsync(a).thenRun(b).thenRun(c).join();
// prints T1
// prints T2
// prints T3
try (var one = Executors.newSingleThreadExecutor()) { one.submit(() -> System.out.println("first")); one.submit(() -> System.out.println("second")); }
// prints first
// prints second
```
With plain threads, start and join each one before the next. After giving the answer, add the obvious question: if they must run in order, why use three threads? Good reasons exist, such as not blocking the caller.

### `sleep()` vs `yield()`?
```java
Object lock = new Object();
var t = new Thread(() -> { synchronized (lock) { System.out.println("worker"); } });
synchronized (lock) {
    t.start();
    Thread.sleep(50);                       // still holds the lock
    System.out.println("main");
}
t.join();
// prints main
// prints worker
```
The worker had 50 milliseconds, but could not enter. So never sleep inside a synchronized block: you make everybody wait. `yield` would not have changed the order either. Use `sleep` for a pause between retries, not to "wait until the other one is surely ready".

### Do thread priorities work?
```java
var t = new Thread(() -> {});
System.out.println(t.getPriority());                        // prints 5
t.setPriority(Thread.MAX_PRIORITY);
System.out.println(t.getPriority());                        // prints 10
var v = Thread.ofVirtual().unstarted(() -> {});
v.setPriority(10);
System.out.println(v.getPriority());                        // prints 5
```
The number is stored, but the operating system decides what to do with it, and virtual threads ignore it. If one kind of work is more important, give it its own pool, or use a `PriorityBlockingQueue`.

### What happens when a thread throws an exception?
```java
var t = new Thread(() -> { throw new IllegalStateException("boom"); });
t.setUncaughtExceptionHandler((thread, e) -> System.out.println("handler: " + e.getMessage()));
t.start(); t.join();                                             // prints handler: boom
try (var pool = Executors.newSingleThreadExecutor()) {
    Future<?> f = pool.submit(() -> { throw new IllegalStateException("hidden"); });
    Thread.sleep(20);
    System.out.println(f.state());                               // prints FAILED
    System.out.println(f.exceptionNow().getMessage());           // prints hidden
}
```
You cannot catch it with `try` around `start()`, because it happens in another thread. The second part shows the silent case: nothing was logged until we asked. In production, wrap tasks so that they log their own errors. `state()` and `exceptionNow()` need Java 19.

### Object lock vs class lock?
```java
static class Job {
    synchronized void instance() throws InterruptedException { inside.countDown(); inside.await(); }
    static synchronized void shared() throws InterruptedException { inside.countDown(); inside.await(); }
    static final CountDownLatch inside = new CountDownLatch(2);
}
void main() throws Exception {
    var job = new Job();
    try (var pool = Executors.newFixedThreadPool(2)) {
        pool.submit(() -> { job.instance(); return 0; });
        pool.submit(() -> { Job.shared(); return 0; });
    }
    System.out.println("both were inside at once"); // prints both were inside at once
}
```
Each method waits until the other has entered too. The program ends, so both were inside at the same moment. The consequence: a static counter changed in an instance method with `synchronized` is **not** protected, because two objects mean two locks.

### Does a synchronized block avoid locking the object?
```java
static class Counter {
    private final Object lock = new Object(); private int n;
    void add() { String prepared = "slow work".repeat(2); synchronized (lock) { n++; } }   // lock only what is shared
    int get() { synchronized (lock) { return n; } }                                        // reading needs it too
}
void main() throws InterruptedException {
    var c = new Counter();
    var t = new ArrayList<Thread>();
    for (int i = 0; i < 4; i++) t.add(Thread.startVirtualThread(() -> { for (int j = 0; j < 1000; j++) c.add(); }));
    for (var x : t) x.join();
    System.out.println(c.get()); // prints 4000
}
```
Slow work stays outside, so others wait for a moment only. A frequent mistake is to lock only the writes: without the lock in `get()`, a thread may see an old value. Never lock on a String literal or an `Integer`, since other code may share that object.

### `notify()` vs `notifyAll()`?
```java
static final Object lock = new Object(); static boolean open; static int waiting;
void main() throws InterruptedException {
    var threads = new ArrayList<Thread>();
    for (int i = 0; i < 3; i++) threads.add(Thread.startVirtualThread(() -> {
        synchronized (lock) { waiting++; while (!open) { try { lock.wait(); } catch (InterruptedException e) { return; } } waiting--; }
    }));
    while (true) { synchronized (lock) { if (waiting == 3) { open = true; lock.notifyAll(); break; } } Thread.sleep(1); }
    for (var t : threads) t.join();
    System.out.println(waiting); // prints 0
}
```
With `notify()` here, one thread would leave and two would sleep for ever. The same danger exists when producers and consumers wait on the same object: `notify` may wake the wrong kind. With `ReentrantLock` you can use two conditions, `notFull` and `notEmpty`, and wake exactly the right group.

### Why call `wait()` in a `while` loop?
```java
static class Box {
    private final Queue<String> items = new ArrayDeque<>();
    synchronized void put(String s) { items.add(s); notifyAll(); }
    synchronized String take() throws InterruptedException {
        while (items.isEmpty()) wait();            // "if" would be a bug
        return items.remove();
    }
}
void main() throws Exception {
    var box = new Box(); var got = new ConcurrentSkipListSet<String>();
    var a = Thread.startVirtualThread(() -> { try { got.add(box.take()); } catch (InterruptedException e) { } });
    var b = Thread.startVirtualThread(() -> { try { got.add(box.take()); } catch (InterruptedException e) { } });
    box.put("x"); Thread.sleep(20); box.put("y");
    a.join(); b.join();
    System.out.println(got); // prints [x, y]
}
```
One item arrives and `notifyAll` wakes both consumers. The first takes the item. With `if`, the second would go on and call `remove()` on an empty queue, which throws. With `while` it checks again and goes back to waiting.

### Why must `wait` and `notify` be inside `synchronized`?
```java
Object lock = new Object();
try { lock.wait(); }
catch (IllegalMonitorStateException e) { System.out.println("lock first"); } // prints lock first
```
Imagine it were allowed. The consumer sees "empty" and is about to wait. At that moment the producer adds an item and calls `notify`, and nobody is waiting yet. Then the consumer goes to sleep and never wakes, although there is an item. This is the "lost wake-up", and the shared lock prevents it.

### Why are they in `Object`, not `Thread`?
```java
var queueA = new Object(); var queueB = new Object();    // two separate waiting rooms
synchronized (queueA) { queueA.notifyAll(); }            // wakes only those waiting on A
System.out.println("B sleeps on");                       // prints B sleeps on
```
The one who notifies does not know which threads are waiting; it knows only what changed. So the waiting list belongs to the lock. If `notify` were on `Thread`, a producer would need a list of all its consumers.

### `ReentrantLock` vs `synchronized`?
```java
var lock = new ReentrantLock();
var held = new CountDownLatch(1); var release = new CountDownLatch(1);
var t = Thread.startVirtualThread(() -> {
    lock.lock();
    try { held.countDown(); release.await(); } catch (InterruptedException e) { } finally { lock.unlock(); }
});
held.await();
if (lock.tryLock(20, TimeUnit.MILLISECONDS)) System.out.println("got it");
else System.out.println("busy, try later");              // prints busy, try later
release.countDown(); t.join();
System.out.println(lock.tryLock());                      // prints true
```
With `synchronized` the thread would wait without limit. `tryLock` lets you give up and tell the user, which also prevents deadlocks. `lock()` goes **before** the `try`: inside it, a failed `lock()` would lead to `unlock()` without owning the lock.

### What is a `ReadWriteLock`?
```java
static class Prices {
    private final Map<String, Integer> map = new HashMap<>();
    private final ReadWriteLock rw = new ReentrantReadWriteLock();
    int get(String k) { rw.readLock().lock(); try { return map.getOrDefault(k, 0); } finally { rw.readLock().unlock(); } }
    void set(String k, int v) { rw.writeLock().lock(); try { map.put(k, v); } finally { rw.writeLock().unlock(); } }
}
void main() {
    var p = new Prices(); p.set("pen", 5);
    System.out.println(p.get("pen"));           // prints 5
    var rw = new ReentrantReadWriteLock(); rw.readLock().lock();
    System.out.println(rw.writeLock().tryLock()); // prints false
}
```
The last line shows that a reader cannot become a writer. The other direction works: a writer may take the read lock and then give up the write lock. For a simple map, `ConcurrentHashMap` beats this; the lock is useful when several fields must change together.

### Can a constructor be synchronized?
```java
static final List<Object> registry = new ArrayList<>();
static class Sensor {
    final int limit;
    private Sensor() { limit = 10; }
    static Sensor create() { var s = new Sensor(); registry.add(s); return s; }   // published when complete
}
void main() { Sensor.create(); System.out.println(registry.size()); } // prints 1
```
No other thread can know the object while it is being built, so a lock would protect nothing. The exception is when the constructor itself gives `this` away, by registering a listener or starting a thread: then others may see `limit` as 0. A factory method publishes the object only when it is finished.

### Race condition vs data race?
```java
var stock = new ConcurrentHashMap<>(Map.of("pen", 1));
// race condition, although every single call is thread-safe:
// if (stock.get("pen") > 0) stock.merge("pen", -1, Integer::sum);
Callable<Boolean> buy = () -> {
    boolean[] sold = {false};
    stock.computeIfPresent("pen", (k, n) -> { if (n == 0) return n; sold[0] = true; return n - 1; });
    return sold[0];
};
System.out.println(buy.call() + " " + buy.call() + " " + stock.get("pen")); // prints true false 0
```
With the commented version, two buyers could both see 1, and the stock becomes -1. Check and change must be one step. The same problem in a database is solved with `UPDATE … SET n = n - 1 WHERE n > 0` and a look at the number of rows changed.

### Is `volatile` enough for a counter?
```java
var counter = new java.util.concurrent.atomic.AtomicInteger();
try (var pool = Executors.newFixedThreadPool(8)) {
    for (int i = 0; i < 8; i++) pool.submit(() -> { for (int j = 0; j < 10_000; j++) counter.incrementAndGet(); });
}
System.out.println(counter.get()); // prints 80000
```
What goes wrong with `volatile int count; count++`: thread A reads 5, thread B reads 5, both write 6, and one count is lost. `volatile` made sure that both read the newest value, and that was not the problem. It is enough when only **one** thread writes, such as a stop flag or a progress display.

### What is happens-before?
```java
int[] box = new int[1];
var t = new Thread(() -> box[0] = 7);   // everything before start() is visible to t
t.start();
t.join();                               // everything t did is visible after join()
System.out.println(box[0]);             // prints 7
```
No `volatile` and no lock, and still correct, because `start` and `join` create the order. Without such a link, the compiler and the CPU may reorder or cache reads, and another thread may see the old value for ever. Putting something into a `BlockingQueue` or `ConcurrentHashMap` also makes a link to the thread that takes it out.

### Which reads and writes are atomic?
```java
var total = new java.util.concurrent.atomic.AtomicLong(1L << 40);
System.out.println(total.addAndGet(1));     // prints 1099511627777
int x = 5;                                  // one step: atomic
x++;                                        // three steps: not atomic
System.out.println(x);                      // prints 6
```
On a 32-bit JVM, a `long` may be written in two halves, and a reader could see a mixture of old and new. On 64-bit machines this does not happen in practice, but the language does not promise it. `volatile long` or `AtomicLong` does. Atomic does not mean visible: a plain `int` is written whole, yet others may not notice.

### How does an atomic class work?
```java
import java.util.concurrent.atomic.*;
static int addCapped(AtomicInteger n, int add, int max) {
    while (true) {
        int old = n.get(), next = Math.min(max, old + add);
        if (n.compareAndSet(old, next)) return next;      // someone was faster? try again
    }
}
void main() {
    var n = new AtomicInteger(8);
    System.out.println(addCapped(n, 5, 10));                       // prints 10
    System.out.println(n.compareAndSet(8, 1));                     // prints false
    System.out.println(n.updateAndGet(x -> x / 2));                // prints 5
}
```
The loop is the general recipe, and `updateAndGet` does it for you, so its function may run more than once and must have no side effects. Under very heavy competition, the many repeats cost time, and `LongAdder` is faster.

### Double-checked locking?
```java
static class Config {
    private static volatile Config instance;
    static int built;
    private Config() { built++; }
    static Config get() {
        Config c = instance;                       // read the volatile field once
        if (c == null) synchronized (Config.class) {
            c = instance;
            if (c == null) instance = c = new Config();
        }
        return c;
    }
}
void main() {
    try (var pool = Executors.newFixedThreadPool(8)) { for (int i = 0; i < 100; i++) pool.submit(Config::get); }
    System.out.println(Config.built); // prints 1
}
```
The first check avoids the lock once the object exists. The second is needed because another thread may have built it while we waited. `new Config()` means: get memory, run the constructor, store the reference. Without `volatile`, the last two may be swapped for other threads.

### Deadlock vs livelock vs starvation?
```java
var a = new ReentrantLock(); var b = new ReentrantLock(); var both = new CyclicBarrier(2);
Callable<String> one = () -> { a.lock(); try { both.await(); return b.tryLock(30, TimeUnit.MILLISECONDS) ? "got both" : "gave up"; } finally { a.unlock(); } };
Callable<String> two = () -> { b.lock(); try { both.await(); Thread.sleep(60); return "done"; } finally { b.unlock(); } };
try (var pool = Executors.newFixedThreadPool(2)) {
    var x = pool.submit(one); var y = pool.submit(two);
    System.out.println(x.get() + ", " + y.get()); // prints gave up, done
}
```
With `lock()` in both threads this could be a deadlock. `tryLock` gives up instead. If both gave up and retried at the same rhythm for ever, that would be a livelock: like two people in a corridor who both step to the same side. A random pause before retrying fixes it. Starvation is one-sided: the others always get served first.

### Four conditions for deadlock?
```java
Object a = new Object(), b = new Object();
Runnable ordered = () -> { for (int i = 0; i < 1000; i++) synchronized (a) { synchronized (b) { } } };
var t1 = new Thread(ordered); var t2 = new Thread(ordered);
t1.start(); t2.start(); t1.join(); t2.join();
System.out.println("finished"); // prints finished
```
Here the circle (condition four) is broken, because both take `a` first. Breaking the others: use immutable data, so no exclusive lock is needed (one); take all locks at once (two); give up after a time with `tryLock` (three). A fixed order is usually the easiest and cheapest.

### How do you find one in production?
```java
import java.lang.management.*;
void main() throws Exception {
    Object a = new Object(), b = new Object(); var both = new CountDownLatch(2);
    BiFunction<Object, Object, Thread> make = (x, y) -> new Thread(() -> {
        synchronized (x) { both.countDown(); try { both.await(); } catch (InterruptedException e) { } synchronized (y) { } } });
    for (var t : List.of(make.apply(a, b), make.apply(b, a))) { t.setDaemon(true); t.start(); }
    long[] ids = null;
    while (ids == null) { Thread.sleep(5); ids = ManagementFactory.getThreadMXBean().findDeadlockedThreads(); }
    System.out.println(ids.length + " threads in a deadlock"); // prints 2 threads in a deadlock
}
```
The same check can run in a health endpoint. In a thread dump, look for `waiting to lock <0x…>` and `locked <0x…>`: the addresses cross over between the two threads. A deadlock never resolves itself, so you must restart, but take the dump **first**.

### How do you stop a thread?
```java
var t = new Thread(() -> {
    int rounds = 0;
    while (!Thread.currentThread().isInterrupted()) {
        try { rounds++; Thread.sleep(10); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }   // set the flag again
    }
    System.out.println("cleaned up after work: " + (rounds > 0));
});
t.start(); Thread.sleep(30);
t.interrupt(); t.join();     // prints cleaned up after work: true
```
Remove the line in the catch block, and the loop never ends, because `sleep` cleared the flag. Interruption is a polite request: a task that never checks keeps running. For a pool, use `future.cancel(true)` or `shutdownNow()`, which send the same signal.

### What do the ThreadPoolExecutor settings mean?
```java
var pool = new ThreadPoolExecutor(1, 3, 1, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2));
var gate = new CountDownLatch(1);
for (int i = 1; i <= 5; i++) {
    pool.execute(() -> { try { gate.await(); } catch (InterruptedException e) { } });
    System.out.println(i + " tasks: " + pool.getPoolSize() + " threads, " + pool.getQueue().size() + " queued");
}
gate.countDown(); pool.shutdown();
// prints 1 tasks: 1 threads, 0 queued
// prints 2 tasks: 1 threads, 1 queued
// prints 3 tasks: 1 threads, 2 queued
// prints 4 tasks: 2 threads, 2 queued
// prints 5 tasks: 3 threads, 2 queued
```
Follow the numbers: the second thread starts only when the queue is full. A sixth task would be rejected. In Spring, `ThreadPoolTaskExecutor` has the same settings, and its queue is unlimited unless you set `queueCapacity`.

### What are the rejection policies?
```java
var pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.CallerRunsPolicy());
var gate = new CountDownLatch(1);
pool.execute(() -> { try { gate.await(); } catch (InterruptedException e) { } });
pool.execute(() -> {});
pool.execute(() -> System.out.println("ran in " + Thread.currentThread().getName())); // prints ran in main
gate.countDown(); pool.shutdown();
```
While `main` runs the third task, it cannot submit more, so the flood slows down by itself. The two discard policies lose work silently: fine for refreshing a display, not for orders. You can also write your own handler that counts and logs.

### `shutdown()` vs `shutdownNow()`?
```java
var pool = Executors.newSingleThreadExecutor();
var started = new CountDownLatch(1);
pool.submit(() -> { started.countDown(); try { Thread.sleep(10_000); } catch (InterruptedException e) { } });
pool.submit(() -> System.out.println("never runs"));
started.await();
pool.shutdown();
if (!pool.awaitTermination(30, TimeUnit.MILLISECONDS))
    System.out.println(pool.shutdownNow().size() + " task not started");
// prints 1 task not started
System.out.println(pool.awaitTermination(1, TimeUnit.SECONDS));  // prints true
```
First ask politely, wait a little, then insist. `shutdown` itself does not wait: it returns at once. A pool that is never shut down keeps the JVM alive. In Kubernetes, all of this must fit into the 30 seconds between SIGTERM and the hard kill.

### Does a Callable return a Future?
```java
Callable<Integer> task = () -> 6 * 7;
System.out.println(task.call());                      // prints 42
try (var pool = Executors.newSingleThreadExecutor()) {
    Future<Integer> future = pool.submit(task);
    System.out.println(future.get());                 // prints 42
}
```
Calling `task.call()` directly runs it in the current thread, with no Future in sight. The executor is what wraps the task and gives you a receipt. `invokeAll(tasks)` submits a list, waits for all of them and returns their Futures in the same order.

### What is fork/join?
```java
static class Sum extends RecursiveTask<Long> {
    final int[] a; final int from, to; Sum(int[] a, int from, int to) { this.a = a; this.from = from; this.to = to; }
    protected Long compute() {
        if (to - from <= 1000) { long s = 0; for (int i = from; i < to; i++) s += a[i]; return s; }  // small: just do it
        int mid = (from + to) / 2;
        var left = new Sum(a, from, mid); left.fork();                    // someone else may take it
        return new Sum(a, mid, to).compute() + left.join();               // I do the other half
    }
}
void main() { System.out.println(ForkJoinPool.commonPool().invoke(new Sum(IntStream.range(0, 100_000).toArray(), 0, 100_000))); } // prints 4999950000
```
Compute one half yourself and fork only the other; forking both would leave this thread idle. If the limit is too small, the overhead eats the gain. Idle workers take tasks from the far end of another's list, which is called work stealing.

### How do you combine CompletableFutures?
```java
static CompletableFuture<String> user(int id) { return CompletableFuture.supplyAsync(() -> "asha"); }
static CompletableFuture<Integer> orders(String user) { return CompletableFuture.supplyAsync(() -> 3); }
void main() {
    System.out.println(user(1).thenCompose(u -> orders(u)).thenApply(n -> n + " orders").join());   // prints 3 orders
    var slow = new CompletableFuture<String>().completeOnTimeout("default", 20, TimeUnit.MILLISECONDS);
    System.out.println(slow.join());                                                                // prints default
    var all = List.of(user(1), user(2));
    CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).join();
    System.out.println(all.stream().map(CompletableFuture::join).toList());                         // prints [asha, asha]
}
```
`thenCompose` is the `flatMap` of futures: with `thenApply` you would get a future inside a future. `allOf` returns no values, so collect them yourself afterwards. Pass your own executor as a second argument for blocking calls, so they do not fill the common pool.

### Semaphore vs lock?
```java
var permits = new Semaphore(2); var now = new java.util.concurrent.atomic.AtomicInteger(); var most = new java.util.concurrent.atomic.AtomicInteger();
try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 20; i++) pool.submit(() -> {
        permits.acquire();
        try { most.accumulateAndGet(now.incrementAndGet(), Math::max); Thread.sleep(2); now.decrementAndGet(); return 0; }
        finally { permits.release(); }
    });
}
System.out.println(most.get() <= 2);           // prints true
permits.release();
System.out.println(permits.availablePermits()); // prints 3
```
Twenty tasks, but never more than two at once: a good way to protect a weak partner system. The last lines show the danger. Nobody checks who releases, so one release too many raises the limit without warning. `tryAcquire` with a timeout is usually the better call.

### When do virtual threads help?
```java
var db = new Semaphore(10);                                           // only ten connections
try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
    var results = new ArrayList<Future<Integer>>();
    for (int i = 0; i < 500; i++) { int n = i; results.add(pool.submit(() -> {
        db.acquire(); try { Thread.sleep(1); return n; } finally { db.release(); } })); }
    int sum = 0; for (var r : results) sum += r.get();
    System.out.println(sum);                                          // prints 124750
}
```
The number of threads is no longer the limit, so you must limit the real resource yourself. That is the semaphore's job here; with platform threads, the pool size did it by accident. You keep the simple style, one request, one thread, readable stack traces, with the capacity of reactive code.

### ScopedValue vs ThreadLocal?
```java
static final ScopedValue<String> USER = ScopedValue.newInstance();
static void greet() { System.out.println("hello " + USER.get()); }
void main() {
    ScopedValue.where(USER, "asha").run(() -> {
        greet();                                                   // prints hello asha
        ScopedValue.where(USER, "admin").run(() -> greet());       // prints hello admin
        greet();                                                   // prints hello asha
    });
    System.out.println(USER.isBound());                            // prints false
}
```
There is no `set` and no `remove` to forget. The value holds exactly as long as the block. The inner block covers the outer value for a moment and then gives it back. With millions of virtual threads, a `ThreadLocal` copy for each would also need a lot of memory.

### What is obsolete in older notes?
```java
try (var timer = Executors.newSingleThreadScheduledExecutor()) {        // instead of Timer
    System.out.println(timer.schedule(() -> "done", 10, TimeUnit.MILLISECONDS).get());  // prints done
}
try { new Thread(() -> {}).stop(); }
catch (UnsupportedOperationException e) { System.out.println("stop is gone"); }         // prints stop is gone
```
Why `stop` was removed: it released all locks in the middle of the work, leaving half-changed data for everyone else. `suspend` did the opposite and kept the locks, which caused deadlocks. Giving the reason impresses more than just knowing that they are old.

### Process vs thread?
```java
System.out.println(ProcessHandle.current().pid() > 0);                     // prints true
int[] shared = {0};
var t = new Thread(() -> shared[0] = 5); t.start(); t.join();
System.out.println(shared[0]);                                             // prints 5
Process p = new ProcessBuilder("echo", "from another process").start();
System.out.println(new String(p.getInputStream().readAllBytes()).trim());  // prints from another process
```
The thread simply wrote into our array. The process has its own memory, so we had to read its output through a pipe. If a thread uses up the memory, the whole program suffers. If a process crashes, the others keep running, which is why browsers use one process for each tab.

### Why use several threads, and when not to?
```java
static int call(int x) { try { Thread.sleep(50); } catch (InterruptedException e) { } return x; }
void main() {
    long t = System.nanoTime();
    var a = CompletableFuture.supplyAsync(() -> call(1)); var b = CompletableFuture.supplyAsync(() -> call(2));
    System.out.println(a.join() + b.join());                       // prints 3
    System.out.println((System.nanoTime() - t) / 1_000_000 >= 45); // prints true
}
```
Two waits of 50 ms take about 50 ms together, not 100. That is the clearest gain: independent calls to other systems. No gain: many short calculations, steps that depend on each other, or work where all threads need the same lock. Threads also make errors harder to find, so there should be a measured reason.

### What is a context switch?
```java
int threads = 1000; double stackMb = 1;
System.out.println(threads * stackMb + " MB reserved for stacks at most"); // prints 1000.0 MB reserved for stacks at most
```
Each switch takes a few microseconds, plus the time to fill the CPU cache again, and the second part is often the larger one. You see the problem as high "system" CPU time in `top`, or in the `cs` column of `vmstat 1`. Virtual threads switch inside the JVM, without asking the operating system, so it costs much less.

### What are latency and throughput?
```java
double secondsPerRequest = 0.2; int atTheSameTime = 50;
System.out.println(atTheSameTime / secondsPerRequest + " requests per second"); // prints 250.0 requests per second
```
This is Little's law: requests in progress = requests per second × time per request. Turn it round to size a pool: 250 requests per second at 0.2 seconds need 50 threads or connections. The two goals can conflict: sending in batches raises throughput, but each message waits longer. For latency, quote the 95th or 99th percentile, not the average.

### What is Amdahl's law?
```java
static double speedup(double parallel, int cores) { return 1 / ((1 - parallel) + parallel / cores); }
void main() {
    System.out.printf(Locale.ROOT, "%.1f %.1f %.1f%n", speedup(0.9, 8), speedup(0.9, 1000), speedup(0.5, 1000)); // prints 4.7 9.9 2.0
}
```
Eight cores give less than five times the speed, and a thousand cores less than ten. So look for the serial part first: a shared lock, one log file, one database row that everybody updates. Shrinking it helps more than another machine.

### Time slicing vs pre-emptive scheduling?
```java
var done = new java.util.concurrent.ConcurrentLinkedQueue<String>();
var a = new Thread(() -> { for (int i = 0; i < 3; i++) done.add("a"); });
var b = new Thread(() -> { for (int i = 0; i < 3; i++) done.add("b"); });
a.start(); b.start(); a.join(); b.join();
System.out.println(done.size()); // prints 6
```
The only thing you can rely on is the number 6. The order may be `aaabbb`, `ababab` or anything else, and can change with the machine or the load. A test that passes a hundred times proves nothing here. If the order matters, make it explicit with a latch, a queue or a future.

### Can one thread run a static synchronized method while another runs an instance one?
```java
static class Counter {
    static int total;
    synchronized void wrong() { total++; }                                   // locks this object only
    void right() { synchronized (Counter.class) { total++; } }               // one lock for all objects
}
void main() throws InterruptedException {
    var threads = new ArrayList<Thread>();
    for (int i = 0; i < 4; i++) { var own = new Counter(); threads.add(Thread.startVirtualThread(() -> { for (int j = 0; j < 5000; j++) own.right(); })); }
    for (var t : threads) t.join();
    System.out.println(Counter.total); // prints 20000
}
```
With `wrong()`, each thread locks its own object, and nobody waits for anybody, so counts get lost. The rule: static data needs a static lock. Better still, use an `AtomicInteger`.

### What does reentrant mean?
```java
var lock = new ReentrantLock();
lock.lock(); lock.lock();
System.out.println(lock.getHoldCount());   // prints 2
lock.unlock();
System.out.println(lock.isLocked());       // prints true
lock.unlock();
System.out.println(lock.isLocked());       // prints false
```
If locks were not reentrant, a synchronized method that calls another one on the same object, or calls `super.save()`, would block itself for ever. A `Semaphore(1)` is not reentrant, so taking it twice in the same thread does hang.

### What does a fair lock do?
```java
var fair = new ReentrantLock(true);
System.out.println(fair.isFair() + " " + new ReentrantLock().isFair()); // prints true false
```
With an unfair lock, a thread that is running right now may take the lock just before the one that has waited for a long time. That avoids putting one thread to sleep and waking another, so more work gets done. Use the fair version only if you have really seen threads starve. Two details: `tryLock()` without a time ignores fairness, and `synchronized` is never fair.

### How do you check whether the current thread holds a lock?
```java
static final Object lock = new Object();
static void change() {
    if (!Thread.holdsLock(lock)) throw new IllegalStateException("take the lock first");
    System.out.println("changed");
}
void main() {
    synchronized (lock) { change(); }                                             // prints changed
    try { change(); } catch (IllegalStateException e) { System.out.println(e.getMessage()); } // prints take the lock first
}
```
This is useful in private helper methods that expect the caller to hold the lock: the mistake shows up in the first test, not in production. Often it is written as `assert Thread.holdsLock(lock);`. Do not use it to decide what to do; that usually means the design is unclear.

### What is a BlockingQueue?
```java
var q = new ArrayBlockingQueue<String>(1);
System.out.println(q.offer("a") + " " + q.offer("b"));             // prints true false
System.out.println(q.offer("b", 10, TimeUnit.MILLISECONDS));       // prints false
System.out.println(q.poll() + " " + q.poll());                     // prints a null
try { q.remove(); } catch (NoSuchElementException e) { System.out.println("empty"); } // prints empty
```
There are four styles for the same action: throw (`add`, `remove`), answer at once (`offer`, `poll`), wait for ever (`put`, `take`), or wait for a time. In a server, the version with a time is nearly always right. Kinds: `ArrayBlockingQueue` has a fixed limit, `PriorityBlockingQueue` sorts, `DelayQueue` releases items later, `SynchronousQueue` holds nothing and passes directly.

### What is a FutureTask?
```java
var calls = new java.util.concurrent.atomic.AtomicInteger();
var task = new FutureTask<>(() -> { calls.incrementAndGet(); return "loaded"; });
new Thread(task).start(); new Thread(task).start();
System.out.println(task.get() + " " + calls.get()); // prints loaded 1
```
It runs only once, even with two threads, and both can wait for the result. That makes it a building block for a cache which loads each key once: store the FutureTask, not the value. Today, `ConcurrentHashMap.computeIfAbsent` or Caffeine does this more simply.

### What does `Future.get()` do, and what is the risk?
```java
try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
    Future<String> f = pool.submit(() -> { Thread.sleep(5000); return "late"; });
    try { f.get(20, TimeUnit.MILLISECONDS); }
    catch (TimeoutException e) { System.out.println("stopped: " + f.cancel(true)); }  // prints stopped: true
    try { pool.submit(() -> Integer.parseInt("x")).get(); }
    catch (ExecutionException e) { System.out.println(e.getCause().getClass().getSimpleName()); } // prints NumberFormatException
}
```
A timeout ends only **your** waiting. The task keeps running and holds its thread, so cancel it. Another trap is calling `get()` directly after each `submit`: then everything runs one after another. Submit all tasks first, then collect.

### Which concurrent collections should you know?
```java
var scores = new ConcurrentSkipListMap<Integer, String>(Map.of(50, "li", 90, "asha", 70, "ravi"));
System.out.println(scores.lastEntry().getValue());              // prints asha
System.out.println(scores.headMap(80).size());                  // prints 2
var seen = ConcurrentHashMap.<String>newKeySet();               // a concurrent set
System.out.println(seen.add("x") + " " + seen.add("x"));        // prints true false
var log = new ConcurrentLinkedQueue<>(List.of(1, 2));
System.out.println(log.poll() + log.poll());                    // prints 3
```
There is no `ConcurrentHashSet` class; `newKeySet()` is the answer to that trick question. `ConcurrentLinkedQueue` never waits, so it suits tasks where an empty queue is normal. Its `size()` walks through all elements, so use `isEmpty()`.

### Is `if (!map.containsKey(k)) map.put(k, v)` safe on a ConcurrentHashMap?
```java
var map = new ConcurrentHashMap<String, String>();
System.out.println(map.putIfAbsent("job", "server-1"));       // prints null
System.out.println(map.putIfAbsent("job", "server-2"));       // prints server-1
System.out.println(map.replace("job", "server-1", "server-3")); // prints true
System.out.println(map.remove("job", "server-1"));            // prints false
```
`null` means "you were first", and anything else is the value someone stored before you. `replace(key, old, new)` changes only if the old value is still there: compare-and-set for a map. "Thread-safe class" means that each call is safe, not that a series of calls is.

### What is busy waiting?
```java
var ready = new CountDownLatch(1);
Thread.startVirtualThread(() -> { System.out.println("data loaded"); ready.countDown(); });
// while (!flag) { }                      burns one full CPU core
if (ready.await(2, TimeUnit.SECONDS)) System.out.println("continue");
// prints data loaded
// prints continue
```
In a container with one CPU, a busy loop even slows the very thread it is waiting for. `while (!done) Thread.sleep(100)` is gentler, but reacts late. Real wake-ups, by latch, queue or future, are both quick and free. In tests, use Awaitility instead of a fixed `sleep`.

### What is a shutdown hook?
```java
Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("closing files")));
System.out.println("working");
// prints working
// prints closing files
```
Keep it short and do not rely on other services, because several hooks run at the same time in any order. In a container, a common reason why it never runs is starting Java through a shell script: the signal reaches the shell, not Java. Use `exec java …` or the array form of `ENTRYPOINT`.

### How do you make sure `main` finishes last?
```java
var names = new ConcurrentSkipListSet<String>();
try (var pool = Executors.newFixedThreadPool(3)) {
    for (String s : List.of("a", "b", "c")) pool.submit(() -> names.add(s));
}                                     // waits here for all tasks
System.out.println(names + " main is last"); // prints [a, b, c] main is last
```
The closing bracket does the waiting (Java 19 and later). In older versions: `shutdown()` and then `awaitTermination(…)`. With plain threads, start all of them first and join them in a second loop; `start` and `join` in the same loop would run them one by one.

### Why are `sleep` and `yield` static?
```java
var t = new Thread(() -> System.out.println("worker runs"));
t.start();
t.join();                         // prints worker runs
long s = System.nanoTime();
Thread.sleep(20);                 // always the current thread
System.out.println(System.nanoTime() - s >= 19_000_000); // prints true
```
`t.sleep(20)` would compile, but pause `main`, not `t`. Code checkers warn about it for this reason. No method can put another thread to sleep, because it might be holding a lock at that moment, the same reason `suspend` was removed.

### How do you make a class thread-safe?
```java
static final class Range {
    private record Limits(int low, int high) {}                 // both values change together
    private final java.util.concurrent.atomic.AtomicReference<Limits> now = new java.util.concurrent.atomic.AtomicReference<>(new Limits(0, 10));
    void set(int low, int high) { if (low > high) throw new IllegalArgumentException(); now.set(new Limits(low, high)); }
    boolean contains(int x) { Limits l = now.get(); return x >= l.low() && x <= l.high(); }
}
void main() { var r = new Range(); r.set(20, 30); System.out.println(r.contains(25) + " " + r.contains(5)); } // prints true false
```
Two separate atomic fields would not be enough: a reader could catch the new `low` with the old `high`. Fields that belong together must change in one step. In Spring, remember that a singleton bean is shared by all requests, so it should have no changing fields at all.

### How do you handle an exception in a pool thread?
```java
ThreadFactory logging = r -> { var t = new Thread(r); t.setUncaughtExceptionHandler((x, e) -> System.out.println("logged " + e.getMessage())); return t; };
try (var pool = Executors.newSingleThreadExecutor(logging)) { pool.execute(() -> { throw new IllegalStateException("A"); }); } // prints logged A
var runs = new java.util.concurrent.atomic.AtomicInteger();
try (var timer = Executors.newSingleThreadScheduledExecutor()) {
    timer.scheduleAtFixedRate(() -> { runs.incrementAndGet(); throw new IllegalStateException("B"); }, 0, 5, TimeUnit.MILLISECONDS);
    Thread.sleep(50);
}
System.out.println(runs.get()); // prints 1
```
The scheduled task should have run about ten times, but ran once, and nobody was told. "The nightly job stopped weeks ago" often has this cause. Put `try { … } catch (Exception e) { log.error(…) }` around the whole body. Spring's `@Scheduled` logs the error and carries on.

### `scheduleAtFixedRate` vs `scheduleWithFixedDelay`?
```java
static int runs(boolean rate) throws InterruptedException {
    var n = new java.util.concurrent.atomic.AtomicInteger();
    Runnable work = () -> { n.incrementAndGet(); try { Thread.sleep(40); } catch (InterruptedException e) { } };
    var timer = Executors.newSingleThreadScheduledExecutor();
    if (rate) timer.scheduleAtFixedRate(work, 0, 50, TimeUnit.MILLISECONDS); else timer.scheduleWithFixedDelay(work, 0, 50, TimeUnit.MILLISECONDS);
    Thread.sleep(600); timer.shutdownNow(); return n.get();
}
void main() throws InterruptedException { System.out.println(runs(true) > runs(false)); } // prints true
```
The work takes 40 ms. Fixed rate starts every 50 ms; fixed delay every 90 ms (40 working and 50 resting). If a run takes longer than the period, the late runs of a fixed rate follow each other without a break. Choose the rate for a clock or for measurements, and the delay when the other system needs a rest.

### What is false sharing?
```java
int cacheLine = 64, sizeOfLong = 8;
System.out.println(cacheLine / sizeOfLong + " longs share one cache line"); // prints 8 longs share one cache line
```
A CPU loads memory in blocks of 64 bytes. If thread 1 writes `a[0]` and thread 2 writes `a[1]`, each write throws the block out of the other core's cache, although the threads share no data. The result is correct but can be several times slower. `LongAdder` prevents it by keeping its counters apart. Do not raise this for normal business code; it is a point for performance roles.
