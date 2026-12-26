### What are the four OOP principles?
```java
interface Payment { String pay(int cents); }                 // abstraction
static abstract class Base implements Payment {              // inheritance
    private int count;                                       // encapsulation
    protected String done(String how) { return how + " #" + ++count; }
}
static class Card extends Base { public String pay(int c) { return done("card " + c); } }
static class Cash extends Base { public String pay(int c) { return done("cash " + c); } }
void main() {
    for (Payment p : List.of(new Card(), new Cash())) System.out.println(p.pay(500)); // polymorphism
    // prints card 500 #1
    // prints cash 500 #1
}
```
The loop knows only `Payment`, and each object does its own thing. In an interview, tie each word to your work: "Our checkout knew one `Payment` interface, so adding a wallet did not touch the checkout code."

### Overloading vs overriding?
```java
static class Printer {
    String print(Object o) { return "object"; }
    String print(String s) { return "string"; }              // overload
}
static class Loud extends Printer {
    @Override String print(Object o) { return "OBJECT"; }    // override
}
void main() {
    Printer p = new Loud();
    Object text = "hi";
    System.out.println(p.print(text)); // prints OBJECT
    System.out.println(p.print("hi")); // prints string
}
```
Two decisions happen in `p.print(text)`. The compiler sees an `Object` variable and picks the `Object` version. Then, at run time, the real object is `Loud`, so its override runs. Explaining these two steps answers most trick questions on the subject.

### Abstract class vs interface, now that interfaces have default methods?
```java
interface Exportable { String data(); default String csv() { return data() + ";"; } }
static abstract class Document {
    private final String title;                    // state: only a class can do this
    protected Document(String title) { this.title = title; }
    public String title() { return title; }
}
static class Invoice extends Document implements Exportable, Comparable<Invoice> {
    Invoice(String t) { super(t); }
    public String data() { return title(); }
    public int compareTo(Invoice o) { return title().compareTo(o.title()); }
}
void main() { System.out.println(new Invoice("INV-7").csv()); } // prints INV-7;
```
`Document` says what an invoice **is** and holds its title. `Exportable` says what it **can do**, and a class from another family can do it too. If you are unsure, start with an interface: a class can add another interface later, but it has only one place for a parent class.

### Two interfaces have the same default method. What happens?
```java
interface Email { default String send() { return "email"; } }
interface Sms   { default String send() { return "sms"; } }
static class Notifier implements Email, Sms {
    public String send() { return Email.super.send() + " and " + Sms.super.send(); }
}
static class Base { public String send() { return "base class"; } }
static class Other extends Base implements Email {}
void main() {
    System.out.println(new Notifier().send()); // prints email and sms
    System.out.println(new Other().send());    // prints base class
}
```
The rules in order: a method from a class beats any default, then the more specific interface wins, and otherwise you must decide yourself. "Class wins" protects old code: adding a default method to an interface can never change a class that already had that method.

### Composition vs aggregation vs inheritance?
```java
static class CountingSet<E> extends HashSet<E> {            // inheritance: broken
    int added;
    @Override public boolean add(E e) { added++; return super.add(e); }
    @Override public boolean addAll(Collection<? extends E> c) { added += c.size(); return super.addAll(c); }
}
static class SafeCountingSet<E> {                           // composition: works
    private final Set<E> set = new HashSet<>(); int added;
    void addAll(Collection<E> c) { added += c.size(); set.addAll(c); }
}
void main() {
    var a = new CountingSet<String>(); a.addAll(List.of("x", "y"));
    var b = new SafeCountingSet<String>(); b.addAll(List.of("x", "y"));
    System.out.println(a.added + " " + b.added); // prints 4 2
}
```
Two items were added, but the subclass counted four, because `HashSet.addAll` calls `add` inside. The subclass depends on a detail that nobody promised. The version that **has** a set does not care. Use inheritance only for a true "is a", in classes designed for it.

### SOLID in one line each?
```java
interface Discount { double apply(double price); }                       // I: small, D: abstraction
static class Checkout {                                                  // S: only adds up
    private final List<Discount> discounts;
    Checkout(List<Discount> d) { discounts = d; }                        // D: handed in
    double total(double price) { for (var d : discounts) price = d.apply(price); return price; }
}
void main() {
    Discount member = p -> p * 0.9, coupon = p -> p - 5;                 // O: new rule, no edit
    System.out.println(new Checkout(List.of(member, coupon)).total(100)); // prints 85.0
}
```
A new discount is a new object; `Checkout` never changes. L means that every `Discount` must keep the promise, for example never return a negative price. Each letter has its own example in [Design patterns](design-patterns.md).

### How do you make a class immutable?
```java
static final class Team {
    private final String name;
    private final List<String> members;
    Team(String name, List<String> members) { this.name = name; this.members = List.copyOf(members); }
    List<String> members() { return members; }               // safe: cannot be changed
    Team with(String member) {                               // "change" = new object
        var copy = new ArrayList<>(members); copy.add(member); return new Team(name, copy);
    }
}
void main() {
    var source = new ArrayList<>(List.of("Asha"));
    var team = new Team("A", source);
    source.add("intruder");
    System.out.println(team.members() + " " + team.with("Li").members()); // prints [Asha] [Asha, Li]
}
```
The copy in the constructor is the step most people forget. Why bother? The object can be shared between threads without a lock, used as a map key, and cached, and nobody can change it behind your back.

### How do you write a singleton?
```java
enum Registry { INSTANCE; int next = 1; int id() { return next++; } }
static class Lazy {
    private Lazy() {}
    private static class Holder { static final Lazy INSTANCE = new Lazy(); }
    static Lazy get() { return Holder.INSTANCE; }
}
static class Checked {
    private static volatile Checked instance;
    static Checked get() {
        if (instance == null) synchronized (Checked.class) { if (instance == null) instance = new Checked(); }
        return instance;
    }
}
void main() {
    System.out.println(Lazy.get() == Lazy.get());                 // prints true
    System.out.println(Checked.get() == Checked.get());           // prints true
    System.out.println(Registry.INSTANCE.id() + Registry.INSTANCE.id()); // prints 3
}
```
The holder class is loaded only when `get()` is first called, and the JVM guarantees that this happens once, so no lock is needed. In the third version, without `volatile`, another thread could see an object whose fields are not filled in yet. Mention the drawback too: a singleton is global state and makes testing hard.

### Ways to create an object?
```java
record Point(int x, int y) implements Cloneable {
    static Point origin() { return new Point(0, 0); }                         // factory
    Point copy() throws CloneNotSupportedException { return (Point) clone(); } // clone
}
void main() throws Exception {
    System.out.println(new Point(1, 2));                                       // prints Point[x=1, y=2]
    System.out.println(Point.class.getDeclaredConstructor(int.class, int.class).newInstance(3, 4)); // prints Point[x=3, y=4]
    System.out.println(Point.origin().copy());                                 // prints Point[x=0, y=0]
}
```
Only `new` and reflection run the constructor. `clone` and deserialization of a normal class build the object without it, so checks in the constructor do not run. That is a good point to raise when someone asks about safety.

### Shallow vs deep copy?
```java
static class Order { List<String> items = new ArrayList<>(List.of("pen")); }
void main() {
    var a = new Order();
    var shallow = new Order(); shallow.items = a.items;                  // same list
    var deep = new Order();    deep.items = new ArrayList<>(a.items);    // own list
    a.items.add("book");
    System.out.println(shallow.items + " " + deep.items); // prints [pen, book] [pen]
}
```
The shallow copy changed without being touched. How deep must a copy go? Down to everything that can change: Strings and records may be shared safely. `clone()` makes a shallow copy, and that is one reason to avoid it.

### In what order do static blocks, instance blocks and constructors run?
```java
static class Parent { static { System.out.println("P static"); } Parent() { System.out.println("P ctor"); } }
static class Child extends Parent {
    static { System.out.println("C static"); }
    { System.out.println("C instance"); }
    Child() { System.out.println("C ctor"); }
}
void main() { new Child(); }
// prints P static
// prints C static
// prints P ctor
// prints C instance
// prints C ctor
```
A second `new Child()` would print only the last three lines. The instance block runs after the parent's constructor and before the body of the child's own. That order explains why a parent constructor sees unset child fields.

### Why is String immutable?
```java
String a = "java", b = "java";
System.out.println(a == b);            // prints true
String upper = a.toUpperCase();
System.out.println(a + " " + upper);   // prints java JAVA
String s = "x"; s.concat("y");
System.out.println(s);                 // prints x
```
`a` and `b` share one object in the pool. If Strings could change, editing `a` would change `b` as well, anywhere in the program. The last lines show a frequent mistake: a String method returns a new text, and ignoring the result does nothing.

### `==` vs `equals()`?
```java
String a = "abc", b = new String("abc");
System.out.println(a == b);           // prints false
System.out.println(a.equals(b));      // prints true
System.out.println(a == b.intern());  // prints true
System.out.println(new StringBuilder("x").equals(new StringBuilder("x"))); // prints false
System.out.println(Objects.equals(null, "x")); // prints false
```
`==` asks "is it the same object?", `equals` asks "is it the same content?", if the class defines it. `intern()` gives you the pooled copy. `Objects.equals` is the safe choice when either side may be null.

### String vs StringBuilder vs StringBuffer?
```java
var sb = new StringBuilder("level");
System.out.println(sb.reverse().toString().equals("level"));   // prints true
sb.setLength(0);
for (String w : List.of("a", "b", "c")) sb.append(w).append('-');
sb.setLength(sb.length() - 1);                                 // drop the last dash
System.out.println(sb.insert(0, ">"));                         // prints >a-b-c
```
All calls work on the same buffer. `StringBuffer` locks each call, but this rarely helps: two threads appending would still mix their texts. If threads must build one text, let each build its own part and join the parts at the end.

### The equals/hashCode contract?
```java
static class Bad {
    final int id; Bad(int id) { this.id = id; }
    @Override public boolean equals(Object o) { return o instanceof Bad b && b.id == id; }
}                                                     // no hashCode!
static class Good extends Bad {
    Good(int id) { super(id); }
    @Override public int hashCode() { return Integer.hashCode(id); }
}
void main() {
    System.out.println(new Bad(1).equals(new Bad(1)));                  // prints true
    System.out.println(new HashSet<Object>(List.of(new Bad(1))).contains(new Bad(1)));   // prints false
    System.out.println(new HashSet<Object>(List.of(new Good(1))).contains(new Good(1))); // prints true
}
```
The set uses the hash to choose a bucket, and `equals` only inside that bucket. Without a matching hash it looks in the wrong place. Returning the same number for every object is legal but slow, because everything lands in one bucket.

### Checked vs unchecked?
```java
static String load(Path p) throws IOException { return Files.readString(p); }  // checked
static String loadOrFail(Path p) {
    try { return load(p); }
    catch (IOException e) { throw new UncheckedIOException("settings missing", e); }
}
void main() {
    try { loadOrFail(Path.of("/none")); }
    catch (UncheckedIOException e) { System.out.println(e.getMessage()); } // prints settings missing
}
```
Ask: can the caller do something sensible about it? If yes, a checked exception reminds them. If not, forcing every method in between to declare `throws` only adds noise, so wrap it. Spring took that view, and turns `SQLException` into the unchecked `DataAccessException`.

### ClassNotFoundException vs NoClassDefFoundError?
```java
static class Broken { static final int X = Integer.parseInt("oops"); }
void main() {
    try { Class.forName("com.example.Missing"); }
    catch (ClassNotFoundException e) { System.out.println("not found: " + e.getMessage()); } // prints not found: com.example.Missing
    for (int i = 0; i < 2; i++)
        try { new Broken(); System.out.println(Broken.X); }
        catch (Throwable t) { System.out.println(t.getClass().getSimpleName()); }
    // prints ExceptionInInitializerError
    // prints NoClassDefFoundError
}
```
The class `Broken` exists, yet the second attempt says it cannot be found. So when you see `NoClassDefFoundError`, first look higher in the log for an `ExceptionInInitializerError`. If there is none, a jar is missing at run time, or two versions clash; `mvn dependency:tree` shows which.

### What does try-with-resources add?
```java
record Res(String name) implements AutoCloseable {
    public void close() { System.out.println("close " + name); }
}
void main() {
    try (var c = new Res("connection"); var s = new Res("statement")) {
        System.out.println("work");
        throw new IllegalStateException("boom");
    } catch (IllegalStateException e) { System.out.println("catch " + e.getMessage()); }
}
// prints work
// prints close statement
// prints close connection
// prints catch boom
```
Resources close in reverse order, before the catch block runs. The statement must go first because it depends on the connection. The compiler writes the null checks and nested `finally` blocks that people used to get wrong by hand.

### JDK, JRE, JVM?
```java
System.out.println(Runtime.version().feature() >= 21);            // prints true
System.out.println(System.getProperty("java.home").isBlank());    // prints false
System.out.println(ModuleLayer.boot().findModule("jdk.compiler").isPresent()); // prints true
```
The last line asks whether the compiler is included, which is what separates a JDK from a plain runtime. For Docker, use a runtime image to run and a JDK image to build. `jlink --add-modules java.base,java.sql --output runtime` makes a small runtime with only the modules you need.

### Heap vs stack?
```java
static int depth(int n) { return n == 0 ? 0 : 1 + depth(n - 1); }
void main() {
    int count = 5;                         // stack: in the frame of main
    int[] data = new int[1000];            // reference on the stack, array on the heap
    System.out.println(depth(1000) + count + data.length);  // prints 2005
    try { depth(100_000_000); }
    catch (StackOverflowError e) { System.out.println("stack full, heap fine"); } // prints stack full, heap fine
}
```
Each call adds a frame with its variables, and returning removes it at once, with no garbage collection. Threads cannot see each other's stacks, so local variables are always thread-safe. The settings are `-Xmx` for the heap and `-Xss` for each thread's stack.

### What changed in memory with Java 8?
```java
import java.lang.management.*;
void main() {
    boolean metaspace = ManagementFactory.getMemoryPoolMXBeans().stream().anyMatch(p -> p.getName().equals("Metaspace"));
    boolean permGen = ManagementFactory.getMemoryPoolMXBeans().stream().anyMatch(p -> p.getName().contains("Perm"));
    System.out.println(metaspace + " " + permGen); // prints true false
}
```
PermGen had a small fixed limit, so redeploying an application a few times in Tomcat often ended in `OutOfMemoryError: PermGen space`. Metaspace grows as needed, so the same leak now slowly eats the machine's memory. In a container, set a cap, and remember that the total is more than `-Xmx`.

### How does garbage collection work?
```java
static class Node { Node other; }
void main() throws InterruptedException {
    Node a = new Node(), b = new Node();
    a.other = b; b.other = a;                    // they point to each other
    var watch = new WeakReference<>(a);
    a = null; b = null;                          // nobody else does
    for (int i = 0; i < 50 && watch.get() != null; i++) { System.gc(); Thread.sleep(10); }
    System.out.println(watch.get());             // prints null
}
```
The pair is collected although each still has a reference, because Java does not count references: it asks what can be reached from the roots (running threads, static fields). New objects start in Eden, survivors are copied to the survivor space, and those that live long move to the old generation. Collecting mostly young objects is cheap, since few are alive and only those are copied.

### How do you find a memory leak?
```java
static final List<Runnable> LISTENERS = new ArrayList<>();
static class Window {
    byte[] pixels = new byte[1000];
    Window() { LISTENERS.add(() -> System.out.println(pixels.length)); }  // never removed
}
void main() {
    for (int i = 0; i < 100; i++) new Window();
    System.out.println(LISTENERS.size()); // prints 100
}
```
Nobody keeps the windows, but the static list keeps the lambdas, and each lambda keeps its window. In a heap dump you would see it as `LISTENERS → ArrayList → lambda → Window → byte[]`. Take two dumps some time apart and compare which class grew. The fix is a `close()` that removes the listener.

### What are the class loaders?
```java
class Mine {}
System.out.println(String.class.getClassLoader());                                  // prints null
System.out.println(ClassLoader.getPlatformClassLoader().getName());                 // prints platform
System.out.println(ClassLoader.getSystemClassLoader().getParent().getName());       // prints platform
System.out.println(Mine.class.getClassLoader() == String.class.getClassLoader());   // prints false
```
`null` stands for the bootstrap loader, which is part of the JVM. Asking the parent first means your own `java.lang.String` would never be loaded. A class is identified by its name **and** its loader, so the same class loaded twice gives the odd message "X cannot be cast to X", seen in application servers.

### `transient` vs `volatile`?
```java
static class Worker implements Serializable {
    transient Thread thread;              // not saved: makes no sense on another machine
    volatile boolean stop;                // seen at once by the other thread
}
void main() throws InterruptedException {
    var w = new Worker();
    w.thread = new Thread(() -> { while (!w.stop) Thread.onSpinWait(); System.out.println("stopped"); });
    w.thread.start(); Thread.sleep(20);
    w.stop = true; w.thread.join();       // prints stopped
}
```
One is about saving, the other about threads. Without `volatile`, the JIT compiler may read `stop` once and loop for ever. This class needs both, on different fields.

### Why keep a password in `char[]`, not String?
```java
char[] password = {'s', '3', 'c'};
try { System.out.println(password.length); }          // use it   // prints 3
finally { Arrays.fill(password, '\0'); }              // wipe it
System.out.println(password[0] == '\0');              // prints true
System.out.println(String.valueOf("secret".toCharArray()).equals("secret")); // prints true
```
You cannot wipe a String, so it stays until the collector comes, and it may appear in a heap dump. A char array also does not show its content if it is logged by accident. Be honest in the interview: web frameworks give you the password as a String anyway. Storing only a hash made with bcrypt or Argon2 matters far more.

### What are virtual threads for?
```java
long start = System.nanoTime();
var done = new java.util.concurrent.atomic.AtomicInteger();
try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 2000; i++) pool.submit(() -> { Thread.sleep(100); return done.incrementAndGet(); });
}                                                             // waits for all
long ms = (System.nanoTime() - start) / 1_000_000;
System.out.println(done.get() + " " + (ms < 5000));           // prints 2000 true
```
One after another, this would take 200 seconds. While a virtual thread sleeps or waits for the network, it leaves its real thread free for others. In Spring Boot, `spring.threads.virtual.enabled=true` switches this on. The next bottleneck is then usually the connection pool: 2,000 requests still share 10 connections.

### What does `char c = 'a'; c += 1;` do, compared with `c = c + 1`?
```java
char c = 'a';
c += 1;                      // same as c = (char) (c + 1)
System.out.println(c);       // prints b
int total = 10;
total += 3.7;                // same as total = (int) (total + 3.7)
System.out.println(total);   // prints 13
```
The hidden cast is handy for the char but dangerous in the second case, where 0.7 disappears without a warning. If money is involved, that is a real bug.

### `Integer a = 127, b = 127; a == b`? And with 128?
```java
Integer a = 127, b = 127, c = 128, d = 128;
System.out.println((a == b) + " " + (c == d));   // prints true false
System.out.println(c == 128);                    // prints true
System.out.println(c.intValue() == d);           // prints true
Long x = 5L;
System.out.println(x.equals(5));                 // prints false
```
With an `int` on one side, Java unboxes and compares numbers. With two objects, it compares references. The last line is a sneaky one: 5 becomes an `Integer`, and a `Long` never equals an `Integer`. In real projects this bug appears when ids are compared with `==` and the test data uses only small ids.

### Why is `0.1 + 0.2` not 0.3?
```java
System.out.println(0.1 + 0.2);                                               // prints 0.30000000000000004
System.out.println(new BigDecimal("0.1").add(new BigDecimal("0.2")));        // prints 0.3
System.out.println(new BigDecimal(0.1).toString().length() > 20);            // prints true
var a = new BigDecimal("2.0"); var b = new BigDecimal("2.00");
System.out.println(a.equals(b) + " " + (a.compareTo(b) == 0));               // prints false true
System.out.println(new BigDecimal("10").divide(new BigDecimal("3"), 2, RoundingMode.HALF_UP)); // prints 3.33
```
0.1 has no exact binary form, just as 1/3 has no exact decimal form. `new BigDecimal(0.1)` copies the inexact value, so use a String or `BigDecimal.valueOf`. When dividing, always give the scale and rounding, or 10/3 throws an `ArithmeticException`.

### What is `Integer.MAX_VALUE + 1`?
```java
int seconds = 60 * 60 * 24 * 365;
System.out.println(seconds * 100);           // prints -1141367296
System.out.println(seconds * 100L);          // prints 3153600000
try { Math.multiplyExact(seconds, 100); }
catch (ArithmeticException e) { System.out.println(e.getMessage()); } // prints integer overflow
int low = 2_000_000_000, high = 2_100_000_000;
System.out.println((low + high) / 2 < 0);    // prints true
System.out.println(low + (high - low) / 2);  // prints 2050000000
```
`long x = a * b` does not help if both are `int`: the overflow happens before the result is stored. The last two lines show the famous bug in binary search, which sat in the JDK for years.

### `try { return 1; } finally { return 2; }`?
```java
@SuppressWarnings("finally")
static int f() { try { return 1; } finally { return 2; } }
@SuppressWarnings("finally")
static int g() { try { throw new IllegalStateException("lost"); } finally { return 3; } }
void main() { System.out.println(f() + " " + g()); } // prints 2 3
```
In `g` the exception vanished completely: no log, no error, only a wrong value. That is why code checkers flag it. Use `finally` only for cleaning up.

### `>>` vs `>>>`?
```java
System.out.println(-16 >> 2);                       // prints -4
System.out.println(-16 >>> 28);                     // prints 15
System.out.println(1 << 10);                        // prints 1024
System.out.println(1 << 32);                        // prints 1
int hash = "example".hashCode();
System.out.println(((hash ^ (hash >>> 16)) & 15) >= 0); // prints true
```
`>> 2` divides by 4, `<< 10` multiplies by 1024. `1 << 32` is 1 and not 0, because an `int` shift uses only the lowest 5 bits of the distance. The last line is how `HashMap` picks a bucket out of 16.
