# Collections and concurrency

## Collections

### How does HashMap work internally?

An array of buckets. The key's hash is spread (`h ^ h >>> 16`) and masked to an index. Collisions go into a linked list, which becomes a red-black tree at 8 entries if the table has at least 64 buckets (otherwise the table resizes). Default capacity is 16 and load factor 0.75, so it doubles once it holds more than 12 entries. Average O(1); O(log n) in a tree bin.

### HashMap vs Hashtable vs ConcurrentHashMap?

| | HashMap | Hashtable | ConcurrentHashMap |
|---|---|---|---|
| Thread-safe | No | Yes, one lock for everything | Yes, fine-grained |
| Null key / value | One null key, many null values | None | None |
| Iterator | Fail-fast | Fail-fast | Weakly consistent |
| Use it | Single thread | Never in new code | Shared between threads |

### How does ConcurrentHashMap lock?

*(old notes describe Java 7)*
Since Java 8 there are **no segments**. An empty bucket is filled with CAS, with no lock; otherwise only that bucket's first node is locked. Reads do not lock. The "16 segments, 16 writers" answer applies to Java 7 and earlier.

!!! warning "Trap"

    Two calls are not atomic together. Replace `if (!map.containsKey(k)) map.put(k, v)` with `putIfAbsent`, `computeIfAbsent` or `merge`.

### Why no nulls in ConcurrentHashMap?

`get` returning null would be ambiguous: missing key, or null value? Another thread could change the answer before you checked with `containsKey`.

### ConcurrentHashMap vs `Collections.synchronizedMap`?

`synchronizedMap` uses one lock for every call, and you must hold that lock yourself while iterating. ConcurrentHashMap lets many threads work at once, and its iterator **never** throws `ConcurrentModificationException` (your old comparison table says it does).

### Fail-fast vs "fail-safe" iterators?

Fail-fast (ArrayList, HashMap) throws `ConcurrentModificationException` on a best-effort basis when the collection changes during iteration. The others are of two kinds: `CopyOnWriteArrayList` iterates over a **snapshot**; `ConcurrentHashMap` is **weakly consistent**: it reads live data and may or may not show later changes. It does not clone the map.

!!! warning "Trap"

    Remove safely with `Iterator.remove()` or `removeIf`.

### ArrayList vs LinkedList?

ArrayList has O(1) access by index and is cache-friendly: the default. LinkedList is O(n) to reach the middle, so inserting there is not really O(1). For a queue or stack use `ArrayDeque`.

### How does HashSet work?

It is a HashMap whose keys are your elements, all with one shared dummy value. Uniqueness therefore depends on `equals` and `hashCode`.

### Comparable vs Comparator?

`Comparable.compareTo` is the one natural order, inside the class. A `Comparator` is any other order, outside it: `Comparator.comparing(Employee::name).thenComparing(Employee::id)`.

!!! warning "Trap"

    Do not write `a.salary - b.salary`; it can overflow. Use `Integer.compare`.

### How do you make a list read-only?

`List.copyOf(list)` makes an independent immutable copy. `Collections.unmodifiableList(list)` is only a *view*: changes to the original still show through.

### Where would you use CopyOnWriteArrayList or BlockingQueue?

CopyOnWriteArrayList: many reads, very few writes, such as listeners; every write copies the array. BlockingQueue: producer/consumer, where a bounded queue gives you back-pressure.

## Threads

Follow-up questions are in [Multithreading in depth](multithreading.md).

### Ways to create a thread?

Extend `Thread`, implement `Runnable`, submit a `Callable` to an `ExecutorService`, or start a virtual thread. In practice, submit tasks to an executor.

### Runnable vs Callable vs Future vs CompletableFuture?

`Runnable` returns nothing and cannot throw checked exceptions. `Callable` returns a value and can throw. `Future` is the handle to a result, and `get()` blocks. `CompletableFuture` lets you chain and combine without blocking: `thenApply`, `thenCombine`, `exceptionally`.

### `wait()` vs `sleep()`?

`wait` belongs to Object, needs the monitor and **releases** it. `sleep` belongs to Thread and **keeps** any locks. Always call `wait` in a loop that rechecks the condition.

### What does `volatile` guarantee?

Visibility and ordering, not atomicity. `count++` on a volatile field still loses updates; use `AtomicInteger`, or `LongAdder` under heavy contention.

### synchronized method vs block?

A method locks `this` (or the `Class` object if static) for its whole body. A block locks an object you choose, for only the lines that need it. `ReentrantLock` adds `tryLock`, timeouts and fairness.

### What is deadlock, and how do you prevent it?

Two threads each hold a lock the other needs. Prevent it by always taking locks in the same order, holding them briefly, or using `tryLock` with a timeout. Find it with `jcmd <pid> Thread.print`, which reports detected deadlocks.

### Why can `Executors.newFixedThreadPool` be risky?

Its queue has no limit, so a slow consumer can exhaust memory; `newCachedThreadPool` has no limit on threads. In production, configure `ThreadPoolExecutor` with a bounded queue and a rejection policy such as `CallerRunsPolicy`.

### How big should a pool be?

CPU-bound: about the number of cores. Blocking I/O: roughly cores x (1 + wait time / compute time), or virtual threads. Then measure.

### What is ThreadLocal, and what is the risk?

A separate value per thread, for example a request id. Pool threads are reused, so without `remove()` in `finally` you leak memory, or even one user's data into another's request.

### Ten threads, one object: how do you let them all in without a bottleneck?

First ask whether they must share mutable state. Best to worst: make it immutable; give each thread its own copy; use a concurrent class (`LongAdder`, `ConcurrentHashMap`); use a read-write lock; narrow the synchronised block.
