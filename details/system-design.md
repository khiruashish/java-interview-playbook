### Vertical vs horizontal scaling?
```java
int peakPerSecond = 3_000, perServer = 400;
int needed = Math.ceilDiv(peakPerSecond, perServer);
System.out.println(needed + " servers, " + (needed + needed / 2) + " to survive the loss of one of three zones"); // prints 8 servers, 12 to survive the loss of one of three zones
```
Do this small sum aloud in the interview. The second number is the one people forget: if a third of 12 falls away, 8 are left, just enough. Going sideways needs servers without memory of their own, so sessions and files must live elsewhere. For a database, first take the bigger machine: it costs money, but no new complexity, and it carries most companies for years.

### Cold, warm and hot standby?
| | Running before the failure | Back after | Data lost | Cost |
|---|---|---|---|---|
| Cold | Only backups | Hours | Since the last backup | Low |
| Warm | A replica, kept up to date | Minutes | Seconds | Medium |
| Hot | Everything, serving users | At once | None or very little | High |

Ask the business first: what does an hour of downtime cost? An internal holiday planner can be cold, a payment system cannot. Whatever you choose, **practise** the switch. A backup that nobody has ever restored is only a hope. Also think about the way back to the first site, which is often the harder part.

### What does the CAP theorem really say?
```java
record Reply(String value, boolean ok) { }
static Reply read(boolean partitioned, boolean preferConsistency, String localCopy) {
    if (partitioned && preferConsistency) return new Reply(null, false);      // CP: better no answer than a wrong one
    return new Reply(localCopy, true);                                         // AP: maybe old, but an answer
}
void main() {
    System.out.println(read(true, true, "5 left"));    // prints Reply[value=null, ok=false]
    System.out.println(read(true, false, "5 left"));   // prints Reply[value=5 left, ok=true]
}
```
The choice exists only **during** the network failure, and you can make it for each function: the balance refuses, the product text answers. "Consistency" here means that everyone sees the latest write; it is not the C of ACID. A good addition is PACELC: even without a failure, you choose between speed and consistency, since waiting for a distant copy takes time.

### How do you choose a shard key?
```java
static int moved(boolean consistent) {
    int moved = 0;
    for (int k = 0; k < 10_000; k++) if (node("key" + k, 4, consistent) != node("key" + k, 5, consistent)) moved++;
    return moved;
}
static int hash(String s) { int h = s.hashCode(); h ^= h >>> 16; h *= 0x85ebca6b; h ^= h >>> 13; h *= 0xc2b2ae35; h ^= h >>> 16; return h & 0x7fffffff; }
static int node(String key, int nodes, boolean consistent) {
    if (!consistent) return hash(key) % nodes;
    var ring = new TreeMap<Integer, Integer>();
    for (int n = 0; n < nodes; n++) for (int v = 0; v < 50; v++) ring.put(hash("node" + n + "#" + v), n);
    var e = ring.ceilingEntry(hash(key)); return (e != null ? e : ring.firstEntry()).getValue();
}
void main() {
    System.out.println("modulo moves most keys: " + (moved(false) > 7_000));       // prints modulo moves most keys: true
    System.out.println("consistent moves few:   " + (moved(true) < 3_500));        // prints consistent moves few:   true
}
```
From four to five servers: with `hash % n`, about 80% of the keys must move, and for a cache that means it is suddenly empty. On the ring, only about a fifth moves. As the key for orders, the customer id is good, because "my orders" asks one shard. "All orders of today" then asks all of them; for this, build a separate reporting store. A very big customer may need a shard alone.

### Normalise or denormalise?
```java
record Post(int id, String text, int likeCount) { }                    // the number is stored with the post
void main() {
    var likes = new HashSet<String>(); int count = 0;
    for (String user : List.of("asha", "li", "asha")) if (likes.add(user)) count++;      // both change together
    System.out.println(new Post(1, "hi", count));    // prints Post[id=1, text=hi, likeCount=2]
}
```
Counting a million likes each time somebody opens a post would be silly, so the number is stored a second time. It must change in the same transaction, or be corrected by a nightly job. Asha's second click did not count, because the set of likes remains the truth. The rule for an interview: always say which copy is the truth and how the others follow.

### Cache eviction?
```java
static <K, V> Map<K, V> lru(int max) {
    return new LinkedHashMap<>(16, 0.75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<K, V> e) { return size() > max; } };
}
void main() {
    Map<String, Integer> cache = lru(2);
    cache.put("a", 1); cache.put("b", 2); cache.get("a"); cache.put("c", 3);
    System.out.println(cache.keySet()); // prints [a, c]
}
```
"b" had to go, since "a" was read in between. The `true` in the constructor orders by last use and not by insertion. Interviewers often want it without `LinkedHashMap`: a hash map to find the entry, a doubly linked list to move it to the front, both in constant time. In projects, use Caffeine, which is safe for threads and also counts how often something was used. Expiry by time is another question: it is about old data, not about space.

### What do the nines mean?
```java
double year = 365 * 24 * 60;
for (double a : new double[] {0.99, 0.999, 0.9999}) System.out.printf(Locale.ROOT, "%.2f%% = %.0f min a year%n", a * 100, year * (1 - a));
System.out.printf(Locale.ROOT, "in a row: %.2f%%, side by side: %.4f%%%n", 0.999 * 0.999 * 100, (1 - 0.001 * 0.001) * 100);
// prints 99.00% = 5256 min a year
// prints 99.90% = 526 min a year
// prints 99.99% = 53 min a year
// prints in a row: 99.80%, side by side: 99.9999%
```
The last line holds two rules: things that all must work make it worse, and things that can replace each other make it better. The 99.9999% is only true if the two do not fail for the same reason, and a bad release hits both. With 53 minutes a year, no person can be woken up and repair it; everything must switch by itself. Each further nine costs about ten times more, so ask who really needs it.

### Why p99 instead of the average?
```java
var ms = new ArrayList<Integer>(Collections.nCopies(980, 20)); ms.addAll(Collections.nCopies(20, 3_000)); Collections.sort(ms);
IntUnaryOperator p = percent -> ms.get(ms.size() * percent / 100 - 1);
System.out.println("average " + ms.stream().mapToInt(i -> i).average().orElse(0));                   // prints average 79.6
System.out.println("p50 " + p.applyAsInt(50) + ", p95 " + p.applyAsInt(95) + ", p99 " + p.applyAsInt(99)); // prints p50 20, p95 20, p99 3000
System.out.printf(Locale.ROOT, "a page with 20 calls hits a slow one: %.0f%%%n", (1 - Math.pow(0.98, 20)) * 100); // prints a page with 20 calls hits a slow one: 33%
```
The average of 80 ms describes nobody: most wait 20 ms, and some three seconds. The last line shows why this matters: a page with twenty calls is slow for every third user. Often the slow ones are also the best customers, because they have the most data. Percentiles must not be averaged over servers; add up the histograms instead.

### URL shortener
```java
static final String ABC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
static String encode(long n) { var s = new StringBuilder(); do { s.append(ABC.charAt((int) (n % 62))); n /= 62; } while (n > 0); return s.reverse().toString(); }
static long decode(String s) { long n = 0; for (char c : s.toCharArray()) n = n * 62 + ABC.indexOf(c); return n; }
void main() {
    String code = encode(125_000_000_000L);
    System.out.println(code.length() + " characters, back: " + decode(code));   // prints 7 characters, back: 125000000000
    System.out.println(100_000_000L / 86_400 + " writes a second, " + 100_000_000L * 10 / 86_400 + " reads"); // prints 1157 writes a second, 11574 reads
}
```
A walk through: 100 million new links a day and ten times as many reads. Unique numbers without a bottleneck: each server fetches a block of 1,000 from a sequence. If the numbers simply count up, anyone can guess the neighbour's link, so mix them or use random codes. A read goes to the cache, then to the store. Count clicks through a queue, never in the redirect itself, which must be fast. 

### E-commerce checkout
```java
static final AtomicInteger stock = new AtomicInteger(5);
static boolean buy() { return stock.getAndUpdate(n -> n > 0 ? n - 1 : 0) > 0; }          // check and change in ONE step
void main() throws Exception {
    var sold = new AtomicInteger();
    try (var pool = Executors.newFixedThreadPool(20)) { for (int i = 0; i < 100; i++) pool.submit(() -> { if (buy()) sold.incrementAndGet(); }); }
    System.out.println("sold " + sold + ", left " + stock);   // prints sold 5, left 0
}
```
A hundred people wanted five items, and exactly five got one. This is the same idea as `UPDATE stock SET qty = qty - 1 WHERE id = ? AND qty >= 1`. The mistake to avoid is reading first and writing later, as two buyers then both see "1 left". For a big sale, put a waiting room in front, so that the shop gets only as many people as it can serve. The price is taken from the server at the time of ordering, never from the browser.

### Restaurant or ticket booking
```java
try (var pool = Executors.newFixedThreadPool(2)) {
    var bookings = new ConcurrentHashMap<String, String>();                    // the key plays the unique constraint (table, slot)
    Callable<Boolean> asha = () -> bookings.putIfAbsent("table 4, 19:00", "Asha") == null, ravi = () -> bookings.putIfAbsent("table 4, 19:00", "Ravi") == null;
    long winners = pool.invokeAll(List.of(asha, ravi)).stream().filter(f -> { try { return f.get(); } catch (Exception e) { return false; } }).count();
    System.out.println(winners + " booking, " + bookings.size() + " row");     // prints 1 booking, 1 row
}
```
Both pressed the button at once, and one of them won. In SQL: `UNIQUE (table_id, slot)`, and the second INSERT fails; turn that into 409 with other times. For the cinema there is one more step: seats are *held* for ten minutes during payment (`status = HELD, held_until = …`), and an expired hold counts as free. If bookings have any length, a unique key is not enough; PostgreSQL has exclusion constraints for overlapping times.

### Top sellers
```java
record Sale(String item, int daysAgo) { }
void main() {
    var sales = List.of(new Sale("mug", 20), new Sale("mug", 20), new Sale("mug", 20), new Sale("pen", 0), new Sale("pen", 1), new Sale("cap", 2));
    Map<String, Double> score = sales.stream().collect(Collectors.groupingBy(Sale::item, Collectors.summingDouble(s -> Math.pow(0.9, s.daysAgo()))));
    System.out.println(score.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(2).map(Map.Entry::getKey).toList()); // prints [pen, cap]
}
```
The mug sold most often, but three weeks ago; each day takes away a tenth of a sale's weight. The website never calculates this: a job writes the finished list each hour, and the page reads one key. Say why you do not do it live: nobody notices if a bestseller list is an hour old, and streaming would cost far more. If the job fails, the old list simply stays. Take care that one buyer with 500 orders cannot push an item to the top.

### Video sharing
```java
long uploadsPerDay = 100_000, mbEach = 300; int copies = 4;
System.out.println(uploadsPerDay * mbEach * copies / 1_000_000 + " TB a day to store");                    // prints 120 TB a day to store
long watching = 200_000, mbitEach = 5;
System.out.println(watching * mbitEach / 1_000 + " Gbit/s at the same time, so a CDN is a must");       // prints 1000 Gbit/s at the same time, so a CDN is a must
```
These two numbers decide the whole design: no web server of yours could send that much, so videos never pass through it. A film is cut into pieces of a few seconds, each in several qualities (HLS or DASH), and the player takes the next piece in the size that fits the connection. Converting is slow and may fail, so it runs through a queue, piece by piece at the same time. The page shows "processing" until it is done.

### Web crawler
```java
Map<String, List<String>> web = Map.of("a.com", List.of("b.com", "c.com/"), "b.com", List.of("a.com", "c.com"), "c.com", List.of("d.com"), "d.com", List.of());
var queue = new ArrayDeque<>(List.of("a.com")); var seen = new LinkedHashSet<>(queue);
while (!queue.isEmpty())
    for (String link : web.get(queue.poll())) { String url = link.replaceAll("/$", "").toLowerCase(); if (seen.add(url)) queue.add(url); }
System.out.println(seen); // prints [a.com, b.com, c.com, d.com]
```
`c.com/` and `c.com` are the same page, and without the clean-up it would be fetched twice; without `seen`, a and b would send the crawler round in circles for ever. In the large version, the queue is divided by **site**, so one worker is responsible for one site and can keep its pauses. For billions of addresses, a Bloom filter answers "seen before?" in little memory; it is sometimes wrong with "yes", and here that does no harm.

### Search
```java
Map<Integer, String> docs = Map.of(1, "red pen", 2, "blue pen", 3, "red car");
var index = new TreeMap<String, Set<Integer>>();
docs.forEach((id, text) -> { for (String word : text.split(" ")) index.computeIfAbsent(word, w -> new TreeSet<>()).add(id); });
System.out.println(index);                                                   // prints {blue=[2], car=[3], pen=[1, 2], red=[1, 3]}
var hits = new TreeSet<>(index.get("red")); hits.retainAll(index.get("pen"));
System.out.println(hits);                                                    // prints [1]
```
It is the index at the back of a book. `LIKE '%pen%'` must read every row; here, two short lists are compared. Before indexing, words are put in a common form: small letters, "pens" to "pen". Rare words count more: in "the red pen", "the" says nothing. The search engine is a copy and not the truth; keep it up to date through events and be able to build it anew from the database. For suggestions while typing, indexes over word beginnings are used.

### Rate limiter
```java
static class Bucket {
    final int size; final double perSecond; double tokens; double last;
    Bucket(int size, double perSecond) { this.size = size; this.perSecond = perSecond; tokens = size; }
    synchronized boolean allow(double now) {
        tokens = Math.min(size, tokens + (now - last) * perSecond); last = now;
        if (tokens < 1) return false;
        tokens--; return true;
    }
}
void main() {
    var b = new Bucket(3, 1);
    System.out.println(Stream.generate(() -> b.allow(0)).limit(5).toList());   // prints [true, true, true, false, false]
    System.out.println(b.allow(2) + " " + b.allow(2) + " " + b.allow(2));      // prints true true false
}
```
Three calls at once were fine, and then one per second is refilled. That is the charm of the token bucket: short bursts are allowed, and the average is kept. A simple counter per minute lets through double the amount around the full minute. With several servers, the bucket lives in Redis, and reading and writing must be one step (a Lua script), or two servers hand out the same token. Limit by user or key; behind one office address there may be a thousand people.
