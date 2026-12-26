### How does HashMap work internally?
```java
record Key(String name) { @Override public int hashCode() { return 1; } }   // every key collides
void main() {
    var map = new HashMap<Key, Integer>();
    for (int i = 0; i < 20; i++) map.put(new Key("k" + i), i);
    System.out.println(map.get(new Key("k13")));               // prints 13
    int h = "price".hashCode();
    System.out.println((h ^ (h >>> 16)) & (16 - 1));           // prints 6
    System.out.println(map.put(new Key("k13"), 99));           // prints 13
}
```
Even with every key in one bucket the map is right, only slower: the hash finds the bucket, then `equals` finds the key. The table size is a power of two, so `& (size - 1)` is a fast way to take the remainder. Mixing in the high bits (`h >>> 16`) helps keys that differ only there. When the table doubles, each entry stays where it is or moves by exactly the old size.

### HashMap vs Hashtable vs ConcurrentHashMap?
```java
var safe = new ConcurrentHashMap<String, Integer>();
try (var pool = Executors.newFixedThreadPool(8)) {
    for (int i = 0; i < 8; i++) pool.submit(() -> { for (int j = 0; j < 10_000; j++) safe.merge("hits", 1, Integer::sum); });
}
System.out.println(safe.get("hits"));   // prints 80000
var plain = new HashMap<String, Integer>();
plain.put(null, 1);
System.out.println(plain.get(null));    // prints 1
```
With a `HashMap` in place of the first map, the count would come out too low, or the map could be damaged. Hashtable would be right, but all threads would wait for a single lock, even just to read.

### How does ConcurrentHashMap lock?
```java
var map = new ConcurrentHashMap<String, List<Integer>>();
map.computeIfAbsent("a", k -> new CopyOnWriteArrayList<>()).add(1);     // atomic creation
map.computeIfAbsent("a", k -> { System.out.println("not called"); return null; }).add(2);
System.out.println(map);                                                 // prints {a=[1, 2]}
System.out.println(map.reduceValues(1000, List::size, Integer::sum));    // prints 2
```
CAS means "write only if nobody changed it since I looked", which a CPU does in one step. While `computeIfAbsent` runs, other writers to the same bucket wait, so keep that function short and never touch the same map inside it. `size()` is an estimate while others are writing.

### Why no nulls in ConcurrentHashMap?
```java
var plain = new HashMap<String, String>();
plain.put("fax", null);
System.out.println(plain.get("fax") + " " + plain.get("phone"));                 // prints null null
System.out.println(plain.containsKey("fax") + " " + plain.containsKey("phone")); // prints true false
try { new ConcurrentHashMap<String, String>().put("fax", null); }
catch (NullPointerException e) { System.out.println("refused"); }                // prints refused
```
In a HashMap you can ask twice, first `get`, then `containsKey`. With several threads, the answer may change between the two questions. Banning null removes the doubt: null always means "not there". To store "known to be empty", use an `Optional` or a marker value.

### ConcurrentHashMap vs `Collections.synchronizedMap`?
```java
var locked = Collections.synchronizedMap(new HashMap<>(Map.of("a", 1, "b", 2)));
synchronized (locked) {                              // you must do this yourself
    for (var e : locked.entrySet()) e.getValue();
}
var free = new ConcurrentHashMap<>(Map.of("a", 1, "b", 2));
for (String k : free.keySet()) free.remove(k);       // no lock, no exception
System.out.println(free.isEmpty());                  // prints true
```
`synchronizedMap` still has a use: it can wrap a `LinkedHashMap` or a `TreeMap`, or a map with null values. For a sorted map shared by threads, there is also `ConcurrentSkipListMap`.

### Fail-fast vs "fail-safe" iterators?
```java
var list = new ArrayList<>(List.of(1, 2, 3));
try { for (Integer x : list) list.add(9); }
catch (ConcurrentModificationException e) { System.out.println("fail-fast"); }  // prints fail-fast
var cow = new CopyOnWriteArrayList<>(List.of(1, 2, 3));
int seen = 0;
for (Integer x : cow) { cow.add(9); seen++; }
System.out.println(seen + " " + cow.size());                                    // prints 3 6
```
ArrayList keeps a change counter, `modCount`, and its iterator compares the number at each step. The second loop saw only the three items present when it started. "Fail-safe" is not an official term; say "snapshot" or "weakly consistent", and explain which one you mean.

### ArrayList vs LinkedList?
```java
var deque = new ArrayDeque<Integer>();
deque.offerFirst(1); deque.offerLast(2);
System.out.println(deque.pollFirst() + " " + deque.pollLast());   // prints 1 2
var list = new ArrayList<>(List.of("a", "b", "c"));
list.add(1, "x");                                                 // moves b and c
System.out.println(list);                                         // prints [a, x, b, c]
// for (int i = 0; i < linked.size(); i++) linked.get(i);         O(n²) on a LinkedList
```
On paper, inserting in the middle favours LinkedList. In practice you must first walk there, step by step through memory that is not in the cache, while ArrayList moves one block very quickly. A linked node also needs about 24 bytes around each reference.

### How does HashSet work?
```java
record Item(String code) {}
static class Plain { final String code; Plain(String c) { code = c; } }
void main() {
    var set = new HashSet<Item>();
    System.out.println(set.add(new Item("A")) + " " + set.add(new Item("A")));  // prints true false
    var bad = new HashSet<Plain>();
    bad.add(new Plain("A")); bad.add(new Plain("A"));
    System.out.println(set.size() + " " + bad.size());                          // prints 1 2
}
```
Inside, `add(e)` is `map.put(e, PRESENT) == null`, so the return value tells you whether the item was new. That gives the well-known one-line duplicate finder: `list.stream().filter(x -> !seen.add(x))`. `Plain` has no `equals`, so both objects stay.

### Comparable vs Comparator?
```java
record Emp(String name, int pay) implements Comparable<Emp> {
    public int compareTo(Emp o) { return name.compareTo(o.name); }     // natural order
}
void main() {
    var list = new ArrayList<>(List.of(new Emp("Ravi", 50), new Emp("Asha", 70), new Emp("Li", 50)));
    Collections.sort(list);
    System.out.println(list.get(0).name());                            // prints Asha
    list.sort(Comparator.comparingInt(Emp::pay).thenComparing(Emp::name));
    System.out.println(list.get(0).name());                            // prints Li
    System.out.println(Integer.MIN_VALUE - 1 > 0);                     // prints true
}
```
The last line shows why subtraction is a broken comparison: the smallest number minus one becomes a large positive one. Put the natural order in the class only if everyone agrees on it, such as dates. Everything else belongs in a comparator.

### How do you make a list read-only?
```java
var source = new ArrayList<>(List.of("a"));
var view = Collections.unmodifiableList(source);
var copy = List.copyOf(source);
source.add("b");
System.out.println(view + " " + copy);     // prints [a, b] [a]
```
Return a copy when the caller must see a fixed state. Return a view when the list is large and the caller should follow later changes. `List.copyOf` does not copy again if the list is already immutable, so calling it is cheap. It rejects null elements.

### Where would you use CopyOnWriteArrayList or BlockingQueue?
```java
var queue = new ArrayBlockingQueue<Integer>(2);            // room for two
var producer = Thread.ofVirtual().start(() -> {
    try { for (int i = 1; i <= 5; i++) queue.put(i); queue.put(-1); }  // waits when full
    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
});
int sum = 0;
for (int x; (x = queue.take()) != -1; ) sum += x;          // waits when empty
System.out.println(sum);                                   // prints 15
```
The limit of 2 keeps a fast producer from filling the memory: it has to wait for the consumer. The `-1` is a "poison pill" that tells the consumer to stop. With several consumers, send one pill for each.

### Ways to create a thread?
```java
Thread a = new Thread(() -> System.out.println("runnable"));
a.start(); a.join();                                              // prints runnable
try (var pool = Executors.newFixedThreadPool(2)) {
    System.out.println(pool.submit(() -> "callable").get());      // prints callable
}
Thread v = Thread.startVirtualThread(() -> System.out.println("virtual " + Thread.currentThread().isVirtual()));
v.join();                                                         // prints virtual true
```
Implementing `Runnable` is better than extending `Thread`, because the task stays separate from how it is run, and your class can still extend something else. Calling `run()` instead of `start()` creates no thread at all, a favourite trick question.

### Runnable vs Callable vs Future vs CompletableFuture?
```java
var price = CompletableFuture.supplyAsync(() -> 100);
var rate = CompletableFuture.supplyAsync(() -> 2);
System.out.println(price.thenCombine(rate, (p, r) -> p * r).join());     // prints 200
System.out.println(CompletableFuture.supplyAsync(() -> { if (true) throw new IllegalStateException(); return 1; })
        .exceptionally(e -> -1).join());                                 // prints -1
try (var pool = Executors.newSingleThreadExecutor()) {
    Future<Integer> f = pool.submit(() -> 1 / 0);
    try { f.get(); } catch (ExecutionException e) { System.out.println(e.getCause().getMessage()); } // prints / by zero
}
```
Two calls run at the same time and are combined when both are done. With a plain `Future`, an error stays hidden until someone calls `get()`: tasks that fail silently in `submit` are a common production puzzle. `supplyAsync` uses the common pool unless you pass your own.

### `wait()` vs `sleep()`?
```java
static final Object lock = new Object();
static boolean ready;
void main() throws InterruptedException {
    var t = Thread.ofPlatform().start(() -> {
        synchronized (lock) {
            while (!ready) { try { lock.wait(); } catch (InterruptedException e) { return; } }
            System.out.println("go");
        }
    });
    Thread.sleep(50);
    synchronized (lock) { ready = true; lock.notifyAll(); }   // possible only because wait() let go
    t.join();                                                 // prints go
}
```
If the waiting thread had slept while holding the lock, `main` could never have set `ready`. The loop is needed because a thread can wake up without a reason, or another thread may have used the result first. In new code, a `CountDownLatch` or a `BlockingQueue` is simpler.

### What does `volatile` guarantee?
```java
static volatile boolean done; static int result;
static final java.util.concurrent.atomic.AtomicInteger safe = new java.util.concurrent.atomic.AtomicInteger();
void main() throws InterruptedException {
    Thread.startVirtualThread(() -> { result = 42; done = true; });
    while (!done) Thread.onSpinWait();
    System.out.println(result);                       // prints 42
    var threads = new ArrayList<Thread>();
    for (int i = 0; i < 4; i++) threads.add(Thread.startVirtualThread(() -> { for (int j = 0; j < 5000; j++) safe.incrementAndGet(); }));
    for (var t : threads) t.join();
    System.out.println(safe.get());                   // prints 20000
}
```
`result` is not volatile, yet the reader is sure to see 42: everything written **before** a volatile write is visible after reading it. That rule is called happens-before. For counting it is not enough, since `count++` is three steps: read, add, write.

### synchronized method vs block?
```java
static class Account {
    private final Object lock = new Object();
    private int balance = 100;
    boolean withdraw(int amount) {
        if (amount <= 0) return false;                  // no lock needed here
        synchronized (lock) {
            if (balance < amount) return false;         // check and change together
            balance -= amount; return true;
        }
    }
}
void main() {
    var a = new Account();
    System.out.println(a.withdraw(80) + " " + a.withdraw(80)); // prints true false
}
```
The check and the change must be inside one block, or two threads could both pass the check. A private lock object is safer than `this`, because outside code could lock on your object too. The lock can be taken again by the same thread, so one synchronized method may call another.

### What is deadlock, and how do you prevent it?
```java
record Account(int id, int[] cents) {}
static void transfer(Account from, Account to, int amount) {
    Account first = from.id() < to.id() ? from : to, second = first == from ? to : from;
    synchronized (first) { synchronized (second) { from.cents()[0] -= amount; to.cents()[0] += amount; } }
}
void main() throws InterruptedException {
    var a = new Account(1, new int[]{1000}); var b = new Account(2, new int[]{1000});
    var t1 = Thread.startVirtualThread(() -> { for (int i = 0; i < 1000; i++) transfer(a, b, 1); });
    var t2 = Thread.startVirtualThread(() -> { for (int i = 0; i < 1000; i++) transfer(b, a, 1); });
    t1.join(); t2.join();
    System.out.println(a.cents()[0] + " " + b.cents()[0]); // prints 1000 1000
}
```
If each transfer locked `from` first, one thread could hold A and want B, while the other holds B and wants A. Locking by lowest id makes that circle impossible. The same happens between database rows; there the database stops one transaction, and you should retry it.

### Why can `Executors.newFixedThreadPool` be risky?
```java
var pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.AbortPolicy());
var gate = new CountDownLatch(1);
pool.submit(() -> { gate.await(); return 1; });    // running
pool.submit(() -> 2);                              // waiting in the queue
try { pool.submit(() -> 3); }
catch (RejectedExecutionException e) { System.out.println("queue full"); }  // prints queue full
gate.countDown(); pool.shutdown();
```
With no limit on the queue, the third task and a million more would be accepted, until memory runs out. Refusing early is healthier. `CallerRunsPolicy` makes the submitting thread do the work, which slows it down naturally. A detail often asked: extra threads up to the maximum start only once the queue is full.

### How big should a pool be?
```java
int cores = 8; double waitMs = 90, computeMs = 10;
System.out.println((int) (cores * (1 + waitMs / computeMs)));   // prints 80
System.out.println(Runtime.getRuntime().availableProcessors() > 0); // prints true
```
Each task waits 90 ms for a database and computes for 10 ms, so one core can serve about 10 tasks in turn. But a database that allows 20 connections makes 80 threads pointless: the smallest limit decides. In a container, `availableProcessors()` follows the CPU limit, which may be 1.

### What is ThreadLocal, and what is the risk?
```java
static final ThreadLocal<String> USER = new ThreadLocal<>();
void main() throws Exception {
    try (var pool = Executors.newFixedThreadPool(1)) {
        pool.submit(() -> USER.set("asha")).get();                       // forgot remove()
        System.out.println(pool.submit(() -> USER.get()).get());         // prints asha
        pool.submit(() -> { try { USER.set("li"); } finally { USER.remove(); } }).get();
        System.out.println(pool.submit(() -> USER.get()).get());         // prints null
    }
}
```
The second task belongs to someone else, yet sees `asha`: a real security bug. Spring's security context and transactions also live in thread-locals, so they are missing inside `@Async` methods and parallel streams. Java 25 has `ScopedValue`, which ends by itself.

### Ten threads, one object: how do you let them all in without a bottleneck?
```java
var hits = new java.util.concurrent.atomic.LongAdder();
try (var pool = Executors.newFixedThreadPool(10)) {
    for (int i = 0; i < 10; i++) pool.submit(() -> { for (int j = 0; j < 1000; j++) hits.increment(); });
}
System.out.println(hits.sum());                                   // prints 10000

record Settings(String url, int timeout) {}
var current = new java.util.concurrent.atomic.AtomicReference<>(new Settings("a", 5));
current.updateAndGet(s -> new Settings(s.url(), 10));             // readers never wait
System.out.println(current.get());                                // prints Settings[url=a, timeout=10]
```
`LongAdder` keeps several small counters and adds them up at the end, so threads rarely meet. The second pattern, an immutable object swapped as a whole, suits settings that are read all the time and changed seldom. Readers see the old or the new version, never a mixture.

### How is the collections framework organised?
```java
Collection<Integer> c = new ArrayDeque<>(List.of(1, 2, 3));
System.out.println(c instanceof Queue);                     // prints true
var set = new LinkedHashSet<>(List.of("a", "b", "c"));
System.out.println(set.getFirst() + set.getLast());         // prints ac
System.out.println(set.reversed());                         // prints [c, b, a]
Object map = new HashMap<>();
System.out.println(map instanceof Collection);              // prints false
```
Declare variables with the interface (`List`, `Set`, `Map`), so you can change the class later. A map is separate because it stores pairs; `entrySet()`, `keySet()` and `values()` show it as collections. `getFirst` and `reversed` on sets need Java 21.

### `Collection` vs `Collections`?
```java
var list = new ArrayList<>(List.of(3, 1, 2));
Collections.sort(list);
System.out.println(list + " " + Collections.max(list));       // prints [1, 2, 3] 3
System.out.println(Collections.frequency(List.of("a", "b", "a"), "a")); // prints 2
Collections.swap(list, 0, 2);
System.out.println(list);                                     // prints [3, 2, 1]
System.out.println(Collections.nCopies(3, "ab"));             // prints [ab, ab, ab]
```
The same naming idea appears elsewhere: `Array` and `Arrays`, `Object` and `Objects`, `Path` and `Files`. Some of these helpers are now methods on the types themselves, such as `list.sort(null)`.

### Array vs collection?
```java
int[] fixed = new int[3];
fixed[1] = 5;
System.out.println(Arrays.toString(fixed) + " " + fixed.length);   // prints [0, 5, 0] 3
var list = new ArrayList<Integer>();
list.add(5); list.remove(Integer.valueOf(5));
System.out.println(list.size());                                   // prints 0
int[] longer = Arrays.copyOf(fixed, 5);
System.out.println(longer.length);                                 // prints 5
```
An array suits numbers in large amounts, grids and performance-critical code. A list suits everything else. An ArrayList is an array underneath: when it is full, it copies itself into one that is about 50% larger.

### Which collection should you choose?
```java
var words = List.of("to", "be", "or", "not", "to", "be");
System.out.println(new LinkedHashSet<>(words));                        // prints [to, be, or, not]
System.out.println(new TreeSet<>(words));                              // prints [be, not, or, to]
try { Set.of("to", "be", "to"); }
catch (IllegalArgumentException e) { System.out.println(e.getMessage()); } // prints duplicate element: to
```
Same words, different needs: first seen order, or sorted. In an interview, ask three questions aloud: do I look up by key? Do duplicates or order matter? Do several threads use it? The answers lead to one row of the table above. Note that `Set.of` refuses duplicates instead of dropping them.

### HashMap vs LinkedHashMap vs TreeMap?
```java
var prices = new TreeMap<Integer, String>(Map.of(0, "small", 100, "medium", 500, "large"));
System.out.println(prices.floorEntry(250).getValue());    // prints medium
System.out.println(prices.headMap(500).size());           // prints 2
var lru = new LinkedHashMap<String, Integer>(16, 0.75f, true) {
    protected boolean removeEldestEntry(Map.Entry<String, Integer> e) { return size() > 2; }
};
lru.put("a", 1); lru.put("b", 2); lru.get("a"); lru.put("c", 3);
System.out.println(lru.keySet());                         // prints [a, c]
```
`floorEntry` answers "which price band is 250 in?", something a HashMap cannot do. The `true` in the LinkedHashMap means access order: reading `a` made it recent, so `b` was removed. That is an LRU cache in three lines, and a very common coding question.

### What is the load factor?
```java
int capacity = 16; float load = 0.75f;
System.out.println((int) (capacity * load));         // prints 12
int expected = 1000;
int needed = (int) Math.ceil(expected / 0.75);
System.out.println(needed);                          // prints 1334
Map<String, Integer> map = HashMap.newHashMap(expected);
System.out.println(map.size());                      // prints 0
```
`new HashMap<>(1000)` is a common mistake: the table becomes 1024, and resizes after 768 entries. `newHashMap(1000)` does the calculation for you. A higher load factor saves memory but causes more collisions. Leave it at 0.75.

### Which nulls are allowed?
```java
static void put(String name, Map<String, String> map) {
    try { map.put(null, "x"); System.out.println(name + " ok"); }
    catch (NullPointerException e) { System.out.println(name + " refuses"); }
}
void main() {
    put("HashMap", new HashMap<>());                                    // prints HashMap ok
    put("TreeMap", new TreeMap<>());                                    // prints TreeMap refuses
    put("TreeMap nullsFirst", new TreeMap<>(Comparator.nullsFirst(Comparator.naturalOrder()))); // prints TreeMap nullsFirst ok
    put("Hashtable", new Hashtable<>());                                // prints Hashtable refuses
}
```
TreeMap has to compare the key, and null has no `compareTo`. With a comparator that knows null, it works. One surprise worth knowing: even `List.of("a").contains(null)` throws a `NullPointerException`.

### What happens if you change a key after putting it in a HashMap?
```java
var key = new ArrayList<>(List.of("a"));
var map = new HashMap<List<String>, String>();
map.put(key, "value");
key.add("b");
System.out.println(map.get(key) + " " + map.get(List.of("a")) + " " + map.size()); // prints null null 1
```
The entry is lost but still there. The changed key leads to another bucket. The old key `[a]` leads to the right bucket, but `equals` fails, because the stored key is now `[a, b]`. The entry can be neither found nor removed, so it is also a memory leak.

### What do `putIfAbsent`, `computeIfAbsent` and `merge` do?
```java
var words = new TreeMap<String, Integer>();
for (String w : "to be or not to be".split(" ")) words.merge(w, 1, Integer::sum);
System.out.println(words);                                    // prints {be=2, not=1, or=1, to=2}
var byLength = new TreeMap<Integer, List<String>>();
for (String w : words.keySet()) byLength.computeIfAbsent(w.length(), k -> new ArrayList<>()).add(w);
System.out.println(byLength);                                 // prints {2=[be, or, to], 3=[not]}
words.computeIfPresent("be", (k, v) -> v == 1 ? null : v - 1);
System.out.println(words.get("be"));                          // prints 1
```
`putIfAbsent(k, new ArrayList<>())` creates the list every time, needed or not, and returns null the first time, so chaining `.add` fails. `computeIfAbsent` returns the value that is now in the map. Returning null from `compute` or `merge` removes the entry.

### How do you iterate a map?
```java
var stock = new TreeMap<>(Map.of("pen", 5, "ink", 0));
for (var e : stock.entrySet()) if (e.getValue() == 0) e.setValue(10);   // changes the map
System.out.println(stock);                                              // prints {ink=10, pen=5}
stock.entrySet().removeIf(e -> e.getValue() < 8);
System.out.println(stock);                                              // prints {ink=10}
stock.replaceAll((k, v) -> v * 2);
System.out.println(stock);                                              // prints {ink=20}
```
An entry is a live link into the map, so `setValue` is allowed during the loop, while `put` of a new key is not. For a HashMap, never rely on the order: it can change after a resize.

### How do you remove items while iterating?
```java
var a = new ArrayList<>(List.of(1, 2, 3, 4));
a.removeIf(x -> x % 2 == 0);
System.out.println(a);                                        // prints [1, 3]
var b = new ArrayList<>(List.of("x", "y", "z"));
for (var it = b.iterator(); it.hasNext(); ) if (it.next().equals("y")) it.remove();
System.out.println(b);                                        // prints [x, z]
var c = new ArrayList<>(List.of(1, 2, 2, 3));
for (int i = 0; i < c.size(); i++) if (c.get(i) == 2) c.remove(i);
System.out.println(c);                                        // prints [1, 2, 3]
```
The third version is wrong without any exception: after a removal the next item slides into the gap and is skipped, so one 2 survives. If you must use an index, count down from the end.

### `list.remove(1)` on a `List<Integer>`: what is removed?
```java
var list = new ArrayList<>(List.of(10, 1, 20));
list.remove(1);                          // index
System.out.println(list);                // prints [10, 20]
list.remove(Integer.valueOf(10));        // value
System.out.println(list);                // prints [20]
```
Both `remove(int)` and `remove(Object)` exist. Java prefers the one that needs no boxing. A `Set<Integer>` has only the second kind, so the same call behaves differently after someone changes a List to a Set.

### Iterator vs ListIterator vs Enumeration?
```java
var list = new ArrayList<>(List.of("a", "b"));
ListIterator<String> it = list.listIterator();
while (it.hasNext()) { String s = it.next(); it.set(s.toUpperCase()); if (s.equals("a")) it.add("new"); }
System.out.println(list);                                 // prints [A, new, B]
while (it.hasPrevious()) System.out.println(it.previous());
// prints B
// prints new
// prints A
```
A plain `Iterator` could only have removed items. To make your own class work in a for-each loop, implement `Iterable`, with one method that returns an `Iterator`.

### What is a Spliterator?
```java
var right = List.of(1, 2, 3, 4, 5, 6).spliterator();
var left = right.trySplit();
left.forEachRemaining(x -> System.out.println("left " + x));
System.out.println(right.estimateSize());
// prints left 1
// prints left 2
// prints left 3
// prints 3
```
A parallel stream keeps splitting like this until the parts are small, then gives them to threads. The name joins "split" and "iterator". It also tells the stream facts such as "sorted" or "size known", which let it skip work.

### `Arrays.asList` vs `List.of` vs `new ArrayList<>(…)`?
```java
String[] array = {"a", "b"};
List<String> bridge = Arrays.asList(array);
bridge.set(0, "z");
System.out.println(array[0]);                                       // prints z
try { bridge.add("c"); } catch (UnsupportedOperationException e) { System.out.println("fixed size"); } // prints fixed size
System.out.println(Arrays.asList(new int[]{1, 2, 3}).size());       // prints 1
var free = new ArrayList<>(List.of("a"));
free.add("b");
System.out.println(free);                                           // prints [a, b]
```
`Arrays.asList` is only a window onto the array, so it cannot grow. The `int[]` counts as one object, because generics cannot hold `int`; use `Arrays.stream(ints).boxed().toList()`.

### How do you convert between list and array?
```java
List<String> list = List.of("a", "b");
String[] array = list.toArray(String[]::new);
System.out.println(array.length);                                          // prints 2
int[] ints = List.of(3, 4).stream().mapToInt(Integer::intValue).toArray();
System.out.println(ints[0] + ints[1]);                                     // prints 7
List<Integer> back = Arrays.stream(ints).boxed().toList();
System.out.println(back);                                                  // prints [3, 4]
```
Without an argument, `toArray()` gives `Object[]`, and casting that to `String[]` fails at run time. The reason is type erasure: the list does not know its element type.

### How do you sort by several fields?
```java
record Person(String name, String dept, int salary) {}
var people = new ArrayList<>(List.of(new Person("Ravi", "IT", 50), new Person(null, "HR", 40),
        new Person("Asha", "IT", 70), new Person("Li", "HR", 40)));
people.sort(Comparator.comparing(Person::dept)
        .thenComparing(Person::salary, Comparator.reverseOrder())
        .thenComparing(Person::name, Comparator.nullsLast(Comparator.naturalOrder())));
System.out.println(people.stream().map(Person::name).toList()); // prints [Li, null, Asha, Ravi]
```
Each `thenComparing` matters only when everything before it is equal. A trap: `.comparing(a).thenComparing(b).reversed()` turns the **whole** order round, so pass `reverseOrder()` to the one field, as here. Without `nullsLast`, the missing name would throw.

### What if `compareTo` and `equals` disagree?
```java
var a = new BigDecimal("1.0"); var b = new BigDecimal("1.00");
System.out.println(new HashSet<>(List.of(a, b)).size() + " " + new TreeSet<>(List.of(a, b)).size()); // prints 2 1
var names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
names.add("Asha"); names.add("ASHA");
System.out.println(names);                                         // prints [Asha]
var byLength = new TreeSet<>(Comparator.comparingInt(String::length));
byLength.addAll(List.of("cat", "dog"));
System.out.println(byLength);                                      // prints [cat]
```
The last case is a real bug seen in projects: someone wants a set sorted by length and loses `dog`, since both have length 3. Add a tie-breaker: `.thenComparing(Comparator.naturalOrder())`.

### Does PriorityQueue keep its items sorted?
```java
var q = new PriorityQueue<>(List.of(5, 1, 4, 2));
System.out.println(q.peek());                          // prints 1
var out = new ArrayList<Integer>();
while (!q.isEmpty()) out.add(q.poll());
System.out.println(out);                               // prints [1, 2, 4, 5]
var top2 = new PriorityQueue<Integer>();
for (int x : new int[]{5, 9, 1, 7}) { top2.add(x); if (top2.size() > 2) top2.poll(); }
System.out.println(new TreeSet<>(top2));               // prints [7, 9]
```
A heap promises only that each parent is not larger than its children, and that is enough to find the smallest at once. The last part is the answer to "find the K largest of a huge list": keep a small heap and throw out the smallest, O(n log k). For the largest first, use `Comparator.reverseOrder()`.

### What is a backed collection?
```java
var list = new ArrayList<>(List.of(1, 2, 3, 4, 5));
list.subList(1, 4).clear();                       // deletes a range
System.out.println(list);                         // prints [1, 5]
var part = list.subList(0, 1);
list.add(6);
try { part.size(); }
catch (ConcurrentModificationException e) { System.out.println("view is broken"); } // prints view is broken
```
Views save copying and allow elegant tricks, such as clearing a range. But a tiny sub-list also keeps the whole big list in memory. If you pass it on or keep it, copy it first with `new ArrayList<>(…)`.

### Vector and Stack: why avoid them?
```java
var stack = new ArrayDeque<String>();
stack.push("a"); stack.push("b");
System.out.println(stack.pop() + " " + stack);         // prints b [a]
var old = new Stack<String>();
old.push("a"); old.push("b");
old.add(0, "sneaked in");                              // a stack should not allow this
System.out.println(old);                               // prints [sneaked in, a, b]
```
`Stack` extends `Vector`, so it inherits methods that break the idea of a stack, a textbook case of wrong inheritance. Another difference: a loop over `Stack` goes from bottom to top, while one over `ArrayDeque` goes from top to bottom. `ArrayDeque` does not accept null.

### How do you find what two lists have in common?
```java
var a = List.of(1, 2, 2, 3); var b = List.of(2, 3, 4);
var inB = new HashSet<>(b);
System.out.println(a.stream().filter(inB::contains).distinct().toList());   // prints [2, 3]
System.out.println(a.stream().filter(x -> !inB.contains(x)).toList());      // prints [1]
System.out.println(Collections.disjoint(a, List.of(9)));                    // prints true
var union = new TreeSet<>(a); union.addAll(b);
System.out.println(union);                                                  // prints [1, 2, 3, 4]
```
For two lists of 100,000 items, `list.contains` in the filter means up to 10 billion comparisons; with the set it is about 200,000 steps. Building the set costs memory, so build it from the smaller list when you can.
