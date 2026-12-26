### What are the three groups?
```java
var sb = new StringBuilder("a").append("b");                            // creational idea: build step by step
Reader r = new BufferedReader(new StringReader("line one\nline two"));  // structural: wrap an object
System.out.println(((BufferedReader) r).readLine());                    // prints line one
var names = new ArrayList<>(List.of("bb", "a"));
names.sort(Comparator.comparing(String::length));                       // behavioural: pass in the rule
System.out.println(names + " " + sb);                                   // prints [a, bb] ab
```
You use all three groups every day through the JDK. In an interview, name one from each group with a place where **you** met it. That is more convincing than reciting all 23.

### Factory method vs abstract factory?
```java
interface Button { String draw(); }
interface Menu { String draw(); }
interface Theme { Button button(); Menu menu(); }                 // abstract factory: a family
static class Dark implements Theme {
    public Button button() { return () -> "dark button"; }        // each one is a factory method
    public Menu menu() { return () -> "dark menu"; }
}
void main() {
    Theme theme = new Dark();                                     // chosen in one place
    System.out.println(theme.button().draw() + ", " + theme.menu().draw()); // prints dark button, dark menu
}
```
The point of the family is that parts always match: nobody can mix a dark button with a light menu. If there is only one product, an abstract factory is too much; a method is enough.

### When do you use a Builder?
```java
record Mail(String to, String subject, List<String> cc) {
    static Builder to(String to) { return new Builder(to); }
    static class Builder {
        private final String to; private String subject = "(none)"; private final List<String> cc = new ArrayList<>();
        Builder(String to) { this.to = Objects.requireNonNull(to); }
        Builder subject(String s) { subject = s; return this; }
        Builder cc(String c) { cc.add(c); return this; }
        Mail build() { return new Mail(to, subject, List.copyOf(cc)); }
    }
}
void main() { System.out.println(Mail.to("a@x.com").cc("b@x.com").build()); }
// prints Mail[to=a@x.com, subject=(none), cc=[b@x.com]]
```
Required values go into the start method, optional ones have defaults, and the result cannot change. Compare `new Mail("a", null, null, true, false)`: nobody can tell what `true` means. In projects, Lombok's `@Builder` writes this for you.

### What problem does Strategy solve?
```java
interface Shipping { int cost(int grams); }
static final Map<String, Shipping> OPTIONS = Map.of(
        "standard", g -> 500,
        "express", g -> 900 + g / 10,
        "pickup", g -> 0);
void main() {
    System.out.println(OPTIONS.get("express").cost(2000));  // prints 1100
}
```
Before: a method with `if (type.equals("express")) … else if …`, edited for each new option and tested as a whole. After: each rule stands alone and has its own test. In Spring, declare each strategy as a `@Component`, and inject `Map<String, Shipping>`: the keys are the bean names.

### Strategy vs State?
```java
enum Light {
    RED { Light next() { return GREEN; } }, GREEN { Light next() { return AMBER; } }, AMBER { Light next() { return RED; } };
    abstract Light next();
}
void main() {
    Light l = Light.RED;
    for (int i = 0; i < 4; i++) l = l.next();
    System.out.println(l);                      // prints GREEN
}
```
Here the state itself knows what comes next; the caller only says "go on". With Strategy the caller chooses, and one strategy knows nothing about the others. For an order with many states, a small table of allowed moves is often enough.

### Observer?
```java
static class Orders {
    private final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();
    void onPaid(Consumer<String> l) { listeners.add(l); }
    void pay(String id) { listeners.forEach(l -> l.accept(id)); }
}
void main() {
    var orders = new Orders();
    orders.onPaid(id -> System.out.println("mail for " + id));
    orders.onPaid(id -> System.out.println("stock for " + id));
    orders.pay("A1");
    // prints mail for A1
    // prints stock for A1
}
```
`Orders` does not know who listens, so adding a third reaction does not change it. Watch for two problems: a listener that throws stops the ones after it, and one that is never removed is a memory leak. In Spring, `@TransactionalEventListener` runs the reaction only after the database commit.

### Decorator vs Proxy vs Adapter?
```java
interface Prices { int of(String item); }
static Prices logged(Prices p) { return i -> { System.out.println("ask " + i); return p.of(i); }; }        // decorator
static Prices guarded(Prices p, boolean admin) { return i -> { if (!admin) throw new SecurityException("no"); return p.of(i); }; } // proxy
static class OldSystem { double lookUp(String code) { return 9.99; } }
static Prices adapt(OldSystem old) { return i -> (int) Math.round(old.lookUp(i) * 100); }                   // adapter
void main() {
    System.out.println(logged(adapt(new OldSystem())).of("pen"));
    // prints ask pen
    // prints 999
    try { guarded(i -> 1, false).of("pen"); } catch (SecurityException e) { System.out.println("blocked"); } // prints blocked
}
```
The code of a decorator and a proxy looks the same; the purpose differs. A decorator **adds**, and you may stack several. A proxy **controls**: rights, a transaction, a remote call. An adapter **translates**, so its two sides have different interfaces.

### Facade?
```java
static class Stock { boolean reserve(String i) { return true; } }
static class Pay   { String charge(int c) { return "P1"; } }
static class Mail  { void send(String t) { System.out.println("mail: " + t); } }
static class Checkout {                                       // the facade
    private final Stock stock = new Stock(); private final Pay pay = new Pay(); private final Mail mail = new Mail();
    void buy(String item, int cents) {
        if (!stock.reserve(item)) throw new IllegalStateException("sold out");
        mail.send(item + " paid with " + pay.charge(cents));
    }
}
void main() { new Checkout().buy("pen", 200); } // prints mail: pen paid with P1
```
The controller calls one method and does not know the order of the steps. A facade makes a system easier to use, while an adapter makes one class fit. Keep it thin, or it grows into a class that does everything.

### Template method?
```java
static abstract class Export {
    final String run(List<String> rows) { return header() + String.join(";", rows) + footer(); }   // fixed steps
    abstract String header();
    String footer() { return "."; }                                                               // optional step
}
static String export(List<String> rows, Supplier<String> header) { return header.get() + String.join(";", rows) + "."; }
void main() {
    System.out.println(new Export() { String header() { return "CSV:"; } }.run(List.of("a", "b"))); // prints CSV:a;b.
    System.out.println(export(List.of("a", "b"), () -> "CSV:"));                                    // prints CSV:a;b.
}
```
`final` protects the order of the steps. The second version gives the same result with a lambda and no subclass, which is the usual choice today. `HttpServlet` is a well-known template: `service()` is fixed, and you fill in `doGet`.

### Chain of responsibility?
```java
interface Handler { String handle(String request, Handler next); }
static String run(List<Handler> chain, String request) {
    if (chain.isEmpty()) return "page";
    return chain.getFirst().handle(request, (r, n) -> run(chain.subList(1, chain.size()), r));
}
void main() {
    Handler login = (r, next) -> r.contains("token") ? next.handle(r, null) : "401";
    Handler gzip  = (r, next) -> "gzip(" + next.handle(r, null) + ")";
    System.out.println(run(List.of(login, gzip), "token=1")); // prints gzip(page)
    System.out.println(run(List.of(login, gzip), ""));        // prints 401
}
```
Each handler can answer itself, or pass the request on and change the answer on the way back. A servlet filter does exactly this with `chain.doFilter(request, response)`. Forgetting that call gives an empty page, a frequent beginner's mistake. The order matters: logging first, then login.

### Which patterns does Spring use?
```java
interface Service { String save(); }
static Service transactional(Service target) {
    return (Service) java.lang.reflect.Proxy.newProxyInstance(Service.class.getClassLoader(), new Class<?>[]{Service.class},
            (proxy, method, args) -> {
                System.out.println("begin");
                Object result = method.invoke(target, args);
                System.out.println("commit");
                return result;
            });
}
void main() { System.out.println(transactional(() -> "saved").save()); }
// prints begin
// prints commit
// prints saved
```
This is `@Transactional` in miniature: Spring hands you the proxy, not your object. It also explains the famous trap: a method that calls `this.save()` goes past the proxy, so no transaction starts.

### What is a DAO, and how does it differ from a repository?
```java
record Order(String id, List<String> lines) {}
interface OrderDao { void insertOrder(String id); void insertLine(String id, String item); }   // speaks in tables
interface Orders   { void save(Order o); Optional<Order> byId(String id); }                    // speaks in business terms
static class InMemoryOrders implements Orders {
    private final Map<String, Order> map = new HashMap<>();
    public void save(Order o) { map.put(o.id(), o); }
    public Optional<Order> byId(String id) { return Optional.ofNullable(map.get(id)); }
}
void main() {
    Orders orders = new InMemoryOrders();
    orders.save(new Order("A1", List.of("pen")));
    System.out.println(orders.byId("A1").get().lines()); // prints [pen]
}
```
With the repository, the caller saves an order as a whole and does not know that there are two tables. The in-memory version shows a second benefit: tests of the business logic need no database.

### What are common anti-patterns?
```java
// before: what do 3 and 0.8 mean?
static double before(int type, double price) { return type == 3 ? price * 0.8 : price; }
// after
enum Customer { NORMAL(0), STAFF(20); final int discount; Customer(int d) { discount = d; } }
static double after(Customer c, double price) { return price * (100 - c.discount) / 100; }
void main() { System.out.println(before(3, 50) == after(Customer.STAFF, 50)); } // prints true
```
How to recognise a god class: its name ends in `Manager` or `Utils`, every change touches it, and its constructor takes ten services. Split it by reason for change. Do it in small steps with tests, and say so in the interview, because "I would rewrite it" worries people.

### DRY, KISS, YAGNI?
```java
// Both rules look the same today, but change for different reasons: keep them apart.
static boolean validCoupon(String s) { return s.length() == 8; }
static boolean validZip(String s)    { return s.length() == 8; }
void main() { System.out.println(validCoupon("SAVE2026") && validZip("12345678")); } // prints true
```
If you merge them into `isLength8`, the next change to coupons breaks postcodes. DRY is about one piece of **knowledge**, not about similar-looking lines. A useful habit is the rule of three: extract when the third copy appears.

### How do you talk about a pattern in an interview?
A sample answer in about 40 seconds:

> "We sent notifications by email, and the code sat inside the order service. Then SMS and push were added, and every new channel changed a class with a lot of tests. I introduced a `Channel` interface with one class per channel, and Spring injects them all as a list. Adding WhatsApp later took one new class. The cost was one more level to follow when debugging, so I kept the interface to a single method."

It has five parts: the situation, the pain, the change, the result, the price. Naming the price shows judgement. Be ready for the next question: "When would you **not** use it?" Here: with only one channel.

### Simple factory vs factory method?
```java
interface Parser { String parse(String s); }
static Parser forFile(String name) {                                  // simple factory
    return switch (name.substring(name.lastIndexOf('.') + 1)) {
        case "json" -> s -> "json:" + s;
        case "csv"  -> s -> "csv:" + s;
        default     -> throw new IllegalArgumentException(name);
    };
}
static abstract class Import {                                        // factory method
    abstract Parser parser();
    String run(String s) { return parser().parse(s); }
}
static class XmlImport extends Import { Parser parser() { return s -> "xml:" + s; } }
void main() { System.out.println(forFile("a.csv").parse("1") + " " + new XmlImport().run("2")); } // prints csv:1 xml:2
```
The simple factory has to be edited for each new type, but everything is visible in one place. For a handful of types it is the better choice. Use a factory method when others must add types without touching your code, as in a framework.

### Prototype?
```java
record Report(String title, List<String> columns) {
    Report(Report other) { this(other.title, new ArrayList<>(other.columns)); }   // copy constructor
}
void main() {
    var template = new Report("Sales", new ArrayList<>(List.of("date", "amount")));
    var mine = new Report(template);
    mine.columns().add("region");
    System.out.println(template.columns().size() + " " + mine.columns().size()); // prints 2 3
}
```
You prepare one object with care and copy it for each use. `clone()` would share the list, needs a cast and skips the constructor. In Spring, "prototype scope" means something related but different: a new bean for each request, not a copy.

### Object pool vs prototype vs flyweight?
```java
static class Pool {
    private final BlockingQueue<StringBuilder> free = new ArrayBlockingQueue<>(1);
    Pool() { free.add(new StringBuilder()); }
    StringBuilder take() throws InterruptedException { return free.poll(100, TimeUnit.MILLISECONDS); }
    void giveBack(StringBuilder b) { b.setLength(0); free.add(b); }           // clean before reuse
}
void main() throws InterruptedException {
    var pool = new Pool();
    var a = pool.take();
    System.out.println(pool.take());                               // prints null
    pool.giveBack(a);
    System.out.println(pool.take() == a);                          // prints true
    System.out.println(Integer.valueOf(5) == Integer.valueOf(5));  // prints true
}
```
A pooled object belongs to one user at a time and must be cleaned. A flyweight is used by everyone at once, so it must not change. Pool only what is expensive to create, such as connections and threads; for ordinary objects the garbage collector is faster.

### Bridge?
```java
interface Channel { String send(String text); }
record Alert(Channel channel)  { String fire(String t) { return channel.send("ALERT " + t); } }
record Digest(Channel channel) { String day(List<String> t) { return channel.send(t.size() + " news"); } }
void main() {
    Channel sms = t -> "sms:" + t, mail = t -> "mail:" + t;
    System.out.println(new Alert(sms).fire("fire"));                // prints sms:ALERT fire
    System.out.println(new Digest(mail).day(List.of("a", "b")));    // prints mail:2 news
}
```
With inheritance you would need `SmsAlert`, `MailAlert`, `SmsDigest`, `MailDigest`, and four message types with five channels would make 20 classes. With a bridge it is 4 + 5. An adapter repairs a mismatch afterwards; a bridge is planned from the start.

### Composite?
```java
sealed interface Node permits FileNode, Folder { int size(); }
record FileNode(int size) implements Node {}
record Folder(List<Node> children) implements Node {
    public int size() { return children.stream().mapToInt(Node::size).sum(); }
}
void main() {
    Node root = new Folder(List.of(new FileNode(10), new Folder(List.of(new FileNode(5), new FileNode(7))), new Folder(List.of())));
    System.out.println(root.size()); // prints 22
}
```
The caller asks for `size()` and does not care whether it holds a file or a tree. Other examples: menus, organisation charts, and rules joined with "and" and "or". In a real tree, protect yourself against loops, or the recursion never ends.

### Command, Iterator, Mediator, Memento, Visitor?
```java
interface Command { void run(); void undo(); }
static class Editor {
    final StringBuilder text = new StringBuilder(); final Deque<Command> done = new ArrayDeque<>();
    void type(String s) {
        Command c = new Command() {
            public void run()  { text.append(s); }
            public void undo() { text.setLength(text.length() - s.length()); }
        };
        c.run(); done.push(c);
    }
    void undo() { if (!done.isEmpty()) done.pop().undo(); }
}
void main() {
    var e = new Editor(); e.type("Hello"); e.type(" World"); e.undo();
    System.out.println(e.text); // prints Hello
}
```
Because an action is an object, it can be stored, sent, repeated or undone. A memento would save the whole text before each step instead: simpler, but it needs more memory. A message in a queue such as Kafka or SQS is often a command too.

### Single responsibility?
```java
record Invoice(List<Integer> cents) { int total() { return cents.stream().mapToInt(x -> x).sum(); } }  // knows the money
static class InvoicePrinter { String print(Invoice i) { return "Total " + i.total() / 100.0; } }       // knows the layout
static class InvoiceStore { final List<Invoice> saved = new ArrayList<>(); void save(Invoice i) { saved.add(i); } }
void main() { System.out.println(new InvoicePrinter().print(new Invoice(List.of(1000, 250)))); } // prints Total 12.5
```
Ask who would request a change. The tax office changes the calculation, marketing changes the layout, and operations changes the database. Three people, three classes. It does not mean one method per class, a common misunderstanding.

### Open/closed?
```java
interface Rule { Optional<String> check(int amount); }
static List<String> validate(int amount, List<Rule> rules) {           // never edited again
    return rules.stream().map(r -> r.check(amount)).flatMap(Optional::stream).toList();
}
void main() {
    Rule positive = a -> a > 0 ? Optional.empty() : Optional.of("must be positive");
    Rule limit = a -> a <= 1000 ? Optional.empty() : Optional.of("too high");      // added later
    System.out.println(validate(5000, List.of(positive, limit))); // prints [too high]
}
```
The new limit came as a new object; `validate` and its tests stayed as they were. Do not prepare every class for changes that may never come. Wait for the first real change, then open the code at that point.

### Liskov substitution?
```java
static class Rectangle { int w, h; void width(int x) { w = x; } void height(int x) { h = x; } int area() { return w * h; } }
static class Square extends Rectangle { void width(int x) { w = h = x; } void height(int x) { w = h = x; } }
static int resize(Rectangle r) { r.width(5); r.height(4); return r.area(); }
void main() {
    System.out.println(resize(new Rectangle()) + " " + resize(new Square())); // prints 20 16
}
```
`resize` is right for every rectangle, but not for this one. In mathematics a square is a rectangle; in code with setters it is not. The fix: a `Shape` interface with `area()`, and two unrelated immutable records. In the JDK, `List.of()` bends the same rule, because `add` throws.

### Interface segregation?
```java
interface Reader2 { String read(); }
interface Writer2 { void write(String s); }
static class Disk implements Reader2, Writer2 {
    private String data = ""; public String read() { return data; } public void write(String s) { data = s; }
}
static String report(Reader2 source) { return "report: " + source.read(); }      // cannot write by accident
void main() {
    var disk = new Disk(); disk.write("42");
    System.out.println(report(disk));           // prints report: 42
    System.out.println(report(() -> "test"));   // prints report: test
}
```
`report` asks only for what it needs, so a test can pass a one-line lambda. A sign of trouble is a class full of methods that throw `UnsupportedOperationException` or do nothing.

### Dependency inversion?
```java
interface PaymentGateway { boolean charge(int cents); }                 // owned by the business code
static class OrderService {
    private final PaymentGateway gateway;
    OrderService(PaymentGateway gateway) { this.gateway = gateway; }    // handed in, not created
    String place(int cents) { return gateway.charge(cents) ? "PLACED" : "DECLINED"; }
}
void main() {
    System.out.println(new OrderService(c -> c < 10_000).place(500));   // prints PLACED
    System.out.println(new OrderService(c -> false).place(500));        // prints DECLINED
}
```
The arrow turns round: instead of the order code depending on the payment provider, the provider's class depends on our interface. Changing the provider, or testing a declined card, needs no change in `OrderService`. The principle is not the same as dependency injection: injection is the technique, inversion is the design.
