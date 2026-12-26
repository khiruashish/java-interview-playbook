# Multithreading in depth

The basics (thread creation, `wait` vs `sleep`, `volatile`, pool sizing, ThreadLocal) are in [Collections and concurrency](collections-concurrency.md#threads). This page covers follow-up questions. The programs are in [ConcurrencyExamples.java](../practice/concurrency.md), with 18 checks that pass.

## Thread basics

### What states can a thread be in?

`NEW`, `RUNNABLE`, `BLOCKED` (waiting for a monitor), `WAITING`, `TIMED_WAITING`, `TERMINATED`.

!!! warning "Trap"

    Older notes list "Running" and "Dead". Java's `Thread.State` has neither: a thread using the CPU is still `RUNNABLE`.

### `start()` vs `run()`? Can you start a thread twice?

`start()` creates a new thread that calls `run()`. Calling `run()` yourself is a normal method call on the current thread. A second `start()` throws `IllegalThreadStateException`, even after the thread has finished.

### User thread vs daemon thread?

The JVM exits when only daemon threads remain, and it does not run their `finally` blocks. Call `setDaemon(true)` before `start()`. A new thread inherits the setting from its creator. Virtual threads are always daemon.

### How do you run T1, then T2, then T3?

`t1.start(); t1.join(); t2.start(); ...`. Better: one single-thread executor, or `CompletableFuture` with `thenRun`.

### `sleep()` vs `yield()`?

`sleep` pauses for a time. `yield` is only a hint to the scheduler and is rarely useful.

!!! warning "Trap"

    Older notes say `yield` gives up the monitor. It does not; neither does `sleep`. Only `wait` releases it.

### Do thread priorities work?

They are hints, and the operating system may ignore them. Never rely on them for correctness.

### What happens when a thread throws an exception?

That thread ends and its `UncaughtExceptionHandler` runs. Other threads carry on, but may wait forever for work it never finished.

!!! warning "Trap"

    With `executor.submit()`, the exception is stored in the Future. If nobody calls `get()`, you never see it. `execute()` does report it.

## Locks and waiting

### Object lock vs class lock?

A `synchronized` instance method locks `this`; a `static synchronized` method locks the `Class` object. They are different locks, so one thread can be in each at the same time.

### Does a synchronized block avoid locking the object?

No, although older notes say so. `synchronized (this)` takes the same lock as a synchronized method. A block is better because it covers fewer lines and can use a private lock object that outside code cannot touch.

### `notify()` vs `notifyAll()`?

`notify` wakes **one** waiting thread, chosen by the JVM; `notifyAll` wakes all of them. Some notes say `notify` wakes all: wrong. Use `notifyAll` unless every waiter is identical.

!!! warning "Trap"

    Neither releases the lock. The woken thread waits until the notifier leaves its synchronized block.

### Why call `wait()` in a `while` loop?

Another thread may have changed the condition first, and spurious wake-ups are allowed. Check again after waking.

### Why must `wait` and `notify` be inside `synchronized`?

Checking the condition and starting to wait must be one step, or a notification can be missed in between. Without the lock you get `IllegalMonitorStateException`.

### Why are they in `Object`, not `Thread`?

Any object can be a lock, and you wait on the lock, not on a thread.

### `ReentrantLock` vs `synchronized`?

`ReentrantLock` adds `tryLock` with a timeout, interruptible waiting, optional fairness and several `Condition`s. You must `unlock()` in `finally`. Use `synchronized` when you need none of these.

### What is a `ReadWriteLock`?

Many readers, or one writer. It helps when reads are frequent and slow enough to matter. Older notes describe this as a feature of `Lock`; it is a separate interface.

!!! warning "Trap"

    You cannot upgrade a read lock to a write lock; the thread would wait for itself. Release, lock for writing, then check again.

### Can a constructor be synchronized?

No, it is a compile error. Do not let `this` escape from a constructor either.

## Visibility and atomicity

### Race condition vs data race?

A race condition means the result depends on timing. A data race means two threads touch the same field without synchronisation and at least one writes. `if (!map.containsKey(k)) map.put(k, v)` on a ConcurrentHashMap is a race condition without a data race.

### Is `volatile` enough for a counter?

No. `count++` is read, add, write. With 8 threads adding 100,000 each, one test run reached about 102,000 instead of 800,000. Use `AtomicInteger`, `LongAdder` (better with many writers) or a lock.

!!! warning "Trap"

    Older notes say volatile needs a lock for exclusive access. It takes no lock: it gives visibility and ordering only.

### What is happens-before?

The rule for when one thread must see another's writes. Common cases: unlock before a later lock of the same monitor, a volatile write before a later read of it, `start()` before the thread's code, and the thread's code before `join()` returns.

### Which reads and writes are atomic?

All except non-volatile `long` and `double`, which the specification allows to be split in two.

### How does an atomic class work?

Compare-and-set: "write the new value only if the current one is still what I read", and retry otherwise. No lock.

!!! warning "Trap"

    The ABA problem: a value changes from A to B and back, and CAS does not notice. `AtomicStampedReference` adds a version.

### Double-checked locking?

Check, lock, check again, then create. The field must be `volatile`, or another thread may see a half-built object. An enum or a holder class is simpler.

## When threads get stuck

### Deadlock vs livelock vs starvation?

Deadlock: threads block forever, each waiting for the other's lock. Livelock: threads keep running and reacting to each other but make no progress. Starvation: a thread never gets the CPU or lock it needs.

### Four conditions for deadlock?

Mutual exclusion, hold and wait, no pre-emption, circular wait. Break any one. The usual fix is to take locks in a fixed order, for example by account id.

### How do you find one in production?

Take a thread dump with `jcmd <pid> Thread.print` or `jstack <pid>`. The JVM prints "Found one Java-level deadlock" with both threads. Take several dumps a few seconds apart to see which threads never move.

### How do you stop a thread?

Ask it: call `interrupt()`, and let the task check `isInterrupted()` or handle `InterruptedException`.

!!! warning "Trap"

    Catching `InterruptedException` clears the flag. Rethrow it, or call `Thread.currentThread().interrupt()`. `Thread.stop()` now throws `UnsupportedOperationException`.

## Executors

### What do the ThreadPoolExecutor settings mean?

New tasks fill `corePoolSize` threads, then the queue, and only when the queue is full does the pool grow to `maximumPoolSize`. After that the rejection policy applies.

!!! warning "Trap"

    With an unbounded queue the maximum is never used. In a test with core 1 and max 3, 20 tasks still ran on one thread.

### What are the rejection policies?

`AbortPolicy` (default, throws), `CallerRunsPolicy` (the caller does the work, which slows it down), `DiscardPolicy`, `DiscardOldestPolicy`.

### `shutdown()` vs `shutdownNow()`?

`shutdown` finishes queued tasks; `shutdownNow` interrupts running ones and returns the queue. Usual order: `shutdown`, `awaitTermination`, then `shutdownNow`. Since Java 19 an executor works in try-with-resources, which waits for its tasks.

### Does a Callable return a Future?

No. `call()` returns the value; `submit()` returns the Future.

### What is fork/join?

Split a task, solve the parts, join the results. Idle workers steal tasks from busy ones. Parallel streams use the shared common pool, so do not block in it.

### How do you combine CompletableFutures?

`thenApply` changes the result, `thenCompose` chains another async call, `thenCombine` joins two, `allOf` waits for all. Handle failure with `exceptionally` or `handle`, and slowness with `orTimeout` or `completeOnTimeout`. Pass your own executor for I/O.

## Synchronizers

| Class | Use it for | Reusable |
|---|---|---|
| `CountDownLatch` | Wait until N things have happened | No |
| `CyclicBarrier` | N threads meet, then continue together | Yes |
| `Semaphore` | At most N at once, e.g. calls to a partner API | Yes |
| `Phaser` | A barrier whose number of parties changes | Yes |

!!! warning "Trap"

    Older notes say a CyclicBarrier can be reused after it is broken. A *tripped* barrier resets itself. A *broken* one (a waiter was interrupted or timed out) throws `BrokenBarrierException` until you call `reset()`.

### Semaphore vs lock?

A lock has an owner, and only that thread can release it. A semaphore has no owner: any thread may release a permit.

## Modern Java

### When do virtual threads help?

(Java 21)
When many tasks wait on I/O. Ten thousand tasks sleeping 200 ms finished in about 240 ms in a test. They do not speed up CPU work. Do not pool them; limit access to a scarce resource with a `Semaphore`.

!!! warning "Trap"

    In Java 21 to 23, blocking inside `synchronized` pinned the carrier thread. Java 24 fixed this.

### ScopedValue vs ThreadLocal?

(final in Java 25)
A scoped value is immutable and disappears when its block ends, so it cannot leak between requests.

### What is obsolete in older notes?

`finalize()` (deprecated for removal; use try-with-resources or `Cleaner`), `ThreadGroup`, `Timer` (one failing task kills it; use `ScheduledExecutorService`), and `stop`/`suspend`/`resume`.

## Programs to practise

Producer-consumer in three versions, odd-even printing, deadlock and its fix, read-write cache, semaphore limit, barrier rounds. Write each from memory, then compare with the [Java file](../practice/concurrency.md).
