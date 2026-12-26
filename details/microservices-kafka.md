### Monolith vs microservices?
```text
modular monolith                      microservices
one process, one database             several processes, one database each

orders ──call──> stock                orders ──HTTP──> stock
   └── one transaction ──┘               └─ own data ─┘   └─ own data ─┘
```
In the monolith, "save the order and reduce the stock" is one `@Transactional` method: it takes microseconds and either happens fully or not at all. With two services, the same step can time out, arrive twice, or succeed on one side only. You accept that price to let teams release without waiting for each other. A strong answer names the reason: "We split off payments because it had other security rules and its own team."

### How do services communicate?
```java
// not run: needs a second service and a broker
@HttpExchange("/stock")
interface StockClient {                              // wait for the answer
    @GetExchange("/{sku}") Stock find(@PathVariable String sku);
}

kafka.send("order-placed", order.id(), event);       // do not wait; others react when they can
```
Ask one question: does the user's answer depend on it? "Is it in stock?" must be known now, so call. "Send the confirmation email" can happen a minute later, so publish an event. Five calls in a row add up their delays and their failures: five services with 99.9% each give only about 99.5% together.

### Service A calls B and C, and B is down. What happens, and what do you do?
```java
static String slowB() throws InterruptedException { Thread.sleep(5_000); return "live price"; }
void main() {
    long start = System.nanoTime();
    String price = CompletableFuture.supplyAsync(() -> { try { return slowB(); } catch (InterruptedException e) { return "stopped"; } })
            .completeOnTimeout("price from cache", 200, TimeUnit.MILLISECONDS).join();
    System.out.println(price);                                                      // prints price from cache
    System.out.println(Duration.ofNanos(System.nanoTime() - start).toMillis() < 2_000); // prints true
}
```
Without the limit of 200 ms, each request to A would hold a thread for five seconds. At 50 requests per second, all 200 Tomcat threads are gone after four seconds, and then even pages that never needed B stop working. That is why the **timeout** comes first in the answer. Many HTTP clients have no timeout by default, so set the connect and read timeouts yourself.

### What are the circuit breaker states?
```java
static class Breaker {
    enum State { CLOSED, OPEN, HALF_OPEN }
    State state = State.CLOSED; int failures; long openedAt;
    <T> T call(Supplier<T> action, T fallback, long now) {
        if (state == State.OPEN) { if (now - openedAt < 10) return fallback; state = State.HALF_OPEN; }
        try { T result = action.get(); state = State.CLOSED; failures = 0; return result; }
        catch (RuntimeException e) { if (++failures >= 3 || state == State.HALF_OPEN) { state = State.OPEN; openedAt = now; } return fallback; }
    }
}
void main() {
    var b = new Breaker(); var calls = new AtomicInteger();
    Supplier<String> broken = () -> { calls.incrementAndGet(); throw new IllegalStateException(); };
    for (int second = 1; second <= 8; second++) b.call(broken, "cached", second);
    System.out.println(b.state + ", real calls: " + calls);        // prints OPEN, real calls: 3
    System.out.println(b.call(() -> "live", "cached", 14));        // prints live
    System.out.println(b.state);                                   // prints CLOSED
}
```
Eight requests came, but only three reached the broken service. After ten seconds, one trial call was let through, and it worked. This gives the other service room to recover and gives your users an answer at once. In a project, use Resilience4j's `@CircuitBreaker(name = "payment", fallbackMethod = "cached")`. Do not count a 400 or 404 as a failure: there, the service works well.

### What is the Saga pattern? Payment fails after stock was reserved: what now?
```java
record Step(String name, Runnable action, Runnable undo) { }
static void run(List<Step> steps) {
    var done = new ArrayDeque<Step>();
    for (Step s : steps) {
        try { s.action().run(); System.out.println(s.name()); done.push(s); }
        catch (RuntimeException e) { System.out.println(s.name() + " failed"); done.forEach(d -> { d.undo().run(); System.out.println("undo " + d.name()); }); return; }
    }
}
void main() {
    run(List.of(new Step("create order", () -> { }, () -> { }), new Step("reserve stock", () -> { }, () -> { }),
            new Step("take payment", () -> { throw new IllegalStateException("card declined"); }, () -> { })));
}
// prints create order
// prints reserve stock
// prints take payment failed
// prints undo reserve stock
// prints undo create order
```
The undo steps run backwards. An undo is a new action and not a rollback: a payment is *refunded*, and the customer sees both lines. Other users can see the state in between, so give the order a status such as `PENDING`. The undo steps can fail too, so they must be repeatable, and the progress must be saved in a database.

### How do you save to the database and publish an event reliably?
```java
// not run: needs a database and Kafka
@Transactional
void place(Order order) {
    orders.save(order);
    outbox.save(new OutboxEvent(UUID.randomUUID(), "order-placed", order.id(), toJson(order)));   // same transaction
}

@Scheduled(fixedDelay = 500)
@Transactional
void relay() throws Exception {
    for (var e : outbox.findTop100ByOrderByCreatedAt()) {        // with FOR UPDATE SKIP LOCKED when there are several copies
        kafka.send(e.topic(), e.key(), e.payload()).get();       // wait for the broker
        outbox.delete(e);
    }
}
```
Either both rows are saved or neither. If the relay stops after `send` and before `delete`, the event goes out twice, and so the receiver must check the event id. `@TransactionalEventListener(AFTER_COMMIT)` alone is not enough: if the process dies right after the commit, the event is lost for good.

### What does an API gateway do?
```yaml
spring.cloud.gateway.server.webmvc.routes:
  - id: orders
    uri: http://orders:8080
    predicates: [ Path=/api/orders/** ]
    filters:
      - StripPrefix=1
      - AddRequestHeader=X-Gateway, main
```
The browser knows one address, and services can move behind it. The common fault is to trust the gateway alone: if anyone gets into the internal network, every service is open. So each service checks the token itself. A second fault is business rules in the gateway; then every team waits for the team that owns it.

### What is service discovery?
```yaml
apiVersion: v1
kind: Service
metadata: { name: stock }
spec:
  selector: { app: stock }        # finds the pods with this label
  ports: [ { port: 80, targetPort: 8080 } ]
```
Any pod can now call `http://stock`, and Kubernetes chooses a healthy copy. Pods come and go and change their IP addresses, but the name stays. One catch: long-lived connections, such as HTTP/2 and gRPC, stay with the pod they first reached, so the load is uneven; then you need balancing in the client or a mesh.

### How do you trace one request across services?
```java
String incoming = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";     // the traceparent header
String[] p = incoming.split("-");
System.out.println("trace " + p[1].substring(0, 8) + ", caller span " + p[2] + ", sampled " + p[3].equals("01")); // prints trace 4bf92f35, caller span 00f067aa0ba902b7, sampled true
String outgoing = String.join("-", p[0], p[1], "b7ad6b7169203331", p[3]);        // same trace, own span
System.out.println(outgoing.contains(p[1])); // prints true
```
The trace id stays the same through all services, and each step gets its own span id. Spring's instrumented `RestClient` and `WebClient` pass the header on by themselves, but only if you create them from the injected **builder**; with `RestClient.create()` the chain breaks. It also breaks at your own thread pools, unless you pass the context on.

### How do you change config without a restart?
```java
// not run: needs Spring Cloud
@RefreshScope
@Component
class Limits {
    @Value("${order.max-items}") int maxItems;      // read again after POST /actuator/refresh
}
```
The bean is thrown away and built anew at its next use. A connection pool or an open port does not change that way. On Kubernetes, most teams simply change the ConfigMap and do a rolling restart: it is safer, since all copies surely have the same settings, and a wrong one stops at the first new pod.

### How do you split a monolith?
```text
1. gateway ──────────────> monolith                      everything as before
2. gateway ─ /invoices ──> invoice service (new, own data)
           └ all others ─> monolith
3. compare the results, then delete the invoice code in the monolith
4. next part
```
The hard part is the data, not the code. Before moving anything, stop other modules from reading the invoice tables directly, and give them a method to call. During the change, only **one** side may write; the other gets a copy through events. Step 3 is often forgotten, and then you maintain both for years.

### Which patterns should you be able to name?
| Problem | Pattern |
|---|---|
| The other service is slow or down | Timeout, retry, circuit breaker, bulkhead |
| One action touches several services | Saga |
| Save and publish together | Outbox |
| Old system must go, step by step | Strangler fig |
| Reading needs another shape than writing | CQRS |
| Mobile and web need different answers | Backend for frontend |
| The same extra for each service, such as TLS | Sidecar |

Do not just recite the list. Pick two you have used and say what went wrong before you had them. That is what the interviewer remembers.

### Choreography vs orchestration in a saga?
```java
static final Map<String, List<Consumer<String>>> bus = new HashMap<>();
static void on(String event, Consumer<String> c) { bus.computeIfAbsent(event, k -> new ArrayList<>()).add(c); }
static void publish(String event, String id) { System.out.println(event); bus.getOrDefault(event, List.of()).forEach(c -> c.accept(id)); }
void main() {
    on("OrderPlaced", id -> publish("StockReserved", id));       // stock service
    on("StockReserved", id -> publish("PaymentTaken", id));      // payment service
    publish("OrderPlaced", "7");
}
// prints OrderPlaced
// prints StockReserved
// prints PaymentTaken
```
This is choreography: nobody has the whole flow in one place, and to understand it you must read every service. With orchestration, an `OrderSaga` class would say: reserve, then pay, then ship. You can read it, and ask it "where is order 7?". From about four steps on, prefer it. Tools such as Temporal or Camunda save the progress for you.

### What is CQRS?
```java
record OrderPlaced(int id, String customer, int cents) { }
static final List<OrderPlaced> writeSide = new ArrayList<>();                 // rules and full detail
static final Map<String, Integer> totalPerCustomer = new TreeMap<>();         // read side: ready for the screen
static void place(OrderPlaced o) {
    if (o.cents() <= 0) throw new IllegalArgumentException();
    writeSide.add(o); totalPerCustomer.merge(o.customer(), o.cents(), Integer::sum);
}
void main() {
    place(new OrderPlaced(1, "Asha", 500)); place(new OrderPlaced(2, "Asha", 700)); place(new OrderPlaced(3, "Li", 100));
    System.out.println(totalPerCustomer); // prints {Asha=1200, Li=100}
}
```
The screen reads a finished number and joins nothing. In reality, an event updates the read side a moment later. So a user may save something and not see it at once; show the saved data from the answer of the write. A mild form is often enough: entities for writing and DTO queries for reading, on the same database.

### What is event sourcing?
```java
sealed interface Event permits Deposited, Withdrawn { }
record Deposited(int cents) implements Event { }
record Withdrawn(int cents) implements Event { }
static int balance(List<Event> events) {
    int sum = 0;
    for (Event e : events) sum += switch (e) { case Deposited d -> d.cents(); case Withdrawn w -> -w.cents(); };
    return sum;
}
void main() {
    List<Event> log = List.of(new Deposited(1000), new Withdrawn(300), new Deposited(50));
    System.out.println(balance(log));                 // prints 750
    System.out.println(balance(log.subList(0, 2)));   // prints 700
}
```
The balance is not stored; it is worked out. The second line answers "what was it yesterday?", which a normal table cannot. Events are never changed: a mistake is corrected by another event, as in bookkeeping. Think early about personal data, because a law may demand deletion while the log must not change; one way is to encrypt per person and delete the key.

### What is a bounded context?
```java
record BillingCustomer(String id, String taxNumber, String iban) { }
record SupportCustomer(String id, String name, int openTickets) { }
void main() {
    var a = new BillingCustomer("c7", "DE123", "DE00 0000"); var b = new SupportCustomer("c7", "Asha", 2);
    System.out.println(a.id().equals(b.id())); // prints true
}
```
Same person, two classes, and only the id in common. One shared `Customer` class with 60 fields would tie both teams together: each change needs a talk with the other. To find the borders, listen to people: where a word changes its meaning, or another department takes over, there is probably one.

### How do you test microservices?
```java
// not run: a contract test with Spring Cloud Contract, written by the consumer
Contract.make {
    request  { method 'GET'; url '/stock/pen' }
    response { status 200; body(sku: 'pen', free: 5); headers { contentType(applicationJson()) } }
}
```
From this file, a test for the provider and a fake server for the consumer are generated. If the stock team renames `free`, their own build fails before they release, and nobody had to start both services. Use Testcontainers for the real database and Kafka. Keep end-to-end tests to a handful of important paths, since they are slow and often fail for reasons of their own.

### What should you log and monitor?
```java
// not run: needs SLF4J
log.info("payment accepted orderId={} amountCents={} durationMs={}", order.id(), amount, ms);   // good: can be searched
log.error("payment failed orderId={}", order.id(), exception);                                 // exception last, without {}
log.info("request: " + body);                                                                  // bad: card data, and slow
```
Alert on what users feel: the error rate and the slowest 1% of requests (p99), not on the CPU. An average hides trouble: 99 requests of 10 ms and one of 10 seconds give an average of 110 ms, which looks fine. Every alert should need an action; otherwise people soon ignore them all.

### Which common claims about microservices are wrong or dated?
```java
String payload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"7\",\"role\":\"admin\"}".getBytes());
String jwt = "eyJhbGciOiJIUzI1NiJ9." + payload + ".signature";
System.out.println(new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]))); // prints {"sub":"7","role":"admin"}
```
This is the third line of the table as code: anybody can read a JWT without a key. The signature only prevents changes. If you correct an old claim in an interview, do it kindly and give the reason: "That was common with Netflix tools; today I would use …, because …".

### What are the benefits and costs of microservices?
```java
double one = 0.999;
System.out.printf(Locale.ROOT, "%.2f%%%n", Math.pow(one, 1) * 100);    // prints 99.90%
System.out.printf(Locale.ROOT, "%.2f%%%n", Math.pow(one, 10) * 100);   // prints 99.00%
```
If one request needs ten services, each working 99.9% of the time, then it fails ten times as often: from about 9 hours a year to 87. Timeouts, fallbacks and events exist to win that back. On the other side, a team of 100 people releasing one monolith waits for each other every day. So the question is mostly about **people**, not technology.

### Cohesion vs coupling?
```java
// not run: compares two designs
class OrderService {                       // high coupling: knows how others work inside
    void place(Order o) { stockDb.execute("update stock set free = free - 1 …"); mailServer.connect("smtp…"); }
}
class BetterOrderService {                 // low coupling: only says what happened
    void place(Order o) { orders.save(o); events.publish(new OrderPlaced(o.id())); }
}
```
If stock changes its table, the first version breaks. A simple test from daily work: look at the last ten features. If most needed changes in three services at once, the borders are wrong. Merging two services is no defeat.

### What is domain-driven design?
```java
static class Order {                                   // the aggregate: changes only through its root
    private final List<Integer> lineCents = new ArrayList<>(); private boolean paid;
    void add(int cents) { if (paid) throw new IllegalStateException("already paid"); lineCents.add(cents); }
    void pay() { if (lineCents.isEmpty()) throw new IllegalStateException("empty"); paid = true; }
    int total() { return lineCents.stream().mapToInt(Integer::intValue).sum(); }
}
void main() {
    var o = new Order(); o.add(500); o.pay();
    try { o.add(100); } catch (IllegalStateException e) { System.out.println(e.getMessage() + ", total " + o.total()); } // prints already paid, total 500
}
```
Nobody can add a line past the rule, because the list is private. The methods are named after what people in the business say: `pay`, not `setStatus(3)`. Two hints: one transaction changes one aggregate, and aggregates point to each other by id, not by object. For a simple form that only stores data, all of this would be too much.

### Can two services share a database?
```sql
-- orders service, reading the tables of another team
SELECT c.name FROM customer_db.customers c WHERE c.id = :id;
```
On the day the customer team splits `name` into first and last name, orders breaks, and they could not have known. The table had become a public interface, without a version or an owner. If you cannot separate the databases yet, begin with one schema and one user for each service, so the border is at least visible and enforced.

### How do you join data that lives in two services?
```java
record Order(int id, String customerId) { }
void main() {
    List<Order> orders = List.of(new Order(1, "a"), new Order(2, "b"), new Order(3, "a"));        // from the order service
    Set<String> ids = orders.stream().map(Order::customerId).collect(Collectors.toCollection(TreeSet::new));
    Map<String, String> names = Map.of("a", "Asha", "b", "Li");                                  // ONE call: GET /customers?ids=a,b
    System.out.println(ids + " " + orders.stream().map(o -> o.id() + " " + names.get(o.customerId())).toList()); // prints [a, b] [1 Asha, 2 Li, 3 Asha]
}
```
Ask for all the customers at once. A call inside the loop would be the N+1 problem again, this time over the network. If you must sort or filter 10,000 orders by the customer's name, composition no longer works: keep a small copy (id and name) in the order service and update it through events.

### What is a distributed monolith?
```text
Signs:
- "Please release B before A."
- One change in a shared library means all twelve services are rebuilt.
- web -> orders -> customers -> address -> geo, all waiting for each other
- One developer needs seven services running to test one button.
```
It has the costs of both worlds. First steps out: make API changes in a way that old callers still work (add, do not rename), share no business classes through libraries, and replace long chains with events or a local copy. Sometimes the honest answer is to join services again.

### What are the twelve factors?
```yaml
server.shutdown: graceful                                   # finish running requests before stopping
spring.lifecycle.timeout-per-shutdown-phase: 20s
spring.datasource.url: ${DB_URL}                            # settings come from outside
spring.datasource.password: ${DB_PASSWORD}
logging.structured.format.console: ecs                      # logs to standard output, as JSON
```
The idea behind it: any copy may be stopped at any moment and replaced by another. So no uploads on the local disk, no login state in memory, and the same image in test and production, with only the environment variables changing. A simple check: kill a pod in the middle of the day. Does a user notice?

### What is an idempotent service, and why does it matter?
```java
static final Map<String, String> done = new ConcurrentHashMap<>(); static final AtomicInteger charged = new AtomicInteger();
static String pay(String key, int cents) { return done.computeIfAbsent(key, k -> { charged.addAndGet(cents); return "receipt " + k; }); }
void main() {
    pay("order-7", 500); pay("order-7", 500);          // the first answer was lost, so the client tried again
    System.out.println(charged);                       // prints 500
}
```
The client did the right thing: it cannot know whether the lost answer meant yes or no. In a real system, the map is a database table with a unique constraint on the key, written in the same transaction as the payment. "Set the price to 5" is idempotent by nature; "add 5" is not.

### What is a client certificate?
```yaml
server.ssl:
  bundle: server
  client-auth: need                 # no certificate, no connection
spring.ssl.bundle.pem.server:
  keystore:   { certificate: file:/certs/tls.crt, private-key: file:/certs/tls.key }
  truststore: { certificate: file:/certs/ca.crt }
```
With normal HTTPS, only the server proves who it is. Here, the caller does too, before the first byte of the request is read. It identifies the **service**, not the user; for the user you still need a token. The usual accident is an expired certificate at 3 in the morning, so renew them automatically and set an alert.

### What is a service mesh?
```yaml
# Istio: retries and a timeout for every caller of "stock", without touching code
apiVersion: networking.istio.io/v1
kind: VirtualService
metadata: { name: stock }
spec:
  hosts: [ stock ]
  http:
    - route: [ { destination: { host: stock } } ]
      timeout: 2s
      retries: { attempts: 2, perTryTimeout: 500ms, retryOn: 5xx }
```
It helps when services are written in several languages and all need the same rules. Be careful with retries in two places: 3 tries in the code times 3 in the mesh are 9 calls to a service that is already struggling. A mesh does not know your business, so a fallback such as "show the cached price" stays in the code.

### API gateway vs load balancer vs service mesh?
```text
browser ─> load balancer ─> API gateway (2 copies) ─> orders ─mesh─> stock
              which copy?      who are you?                    encrypted, retried,
                               which service?                  measured
```
A picture: the load balancer sends you to a free counter, the gateway is the reception that checks your pass, and the mesh is the internal post. Small systems need only one of them: an ingress controller on Kubernetes does the balancing and simple routing in one.

### What does Spring Cloud offer?
```java
// not run: needs Spring Cloud
@FeignClient(name = "stock", fallback = StockFallback.class)
interface StockClient { @GetMapping("/stock/{sku}") Stock find(@PathVariable("sku") String sku); }
```
OpenFeign is complete and gets only fixes; for new code, Spring's own `@HttpExchange` interface does the same without an extra library. Versions of Spring Cloud belong to certain versions of Spring Boot, and a wrong pair fails at start-up in confusing ways. So import the `spring-cloud-dependencies` BOM that the compatibility table names.

### Retry, bulkhead, rate limiter, time limiter?
```java
static <T> T retry(int times, Supplier<T> action) {
    for (int i = 1; ; i++) {
        try { return action.get(); }
        catch (RuntimeException e) { if (i == times) throw e; try { Thread.sleep((1L << i) * 10 + ThreadLocalRandom.current().nextInt(10)); } catch (InterruptedException x) { throw e; } }
    }
}
void main() {
    var n = new AtomicInteger();
    System.out.println(retry(3, () -> { if (n.incrementAndGet() < 3) throw new IllegalStateException(); return "ok after " + n; })); // prints ok after 3
    var bulkhead = new Semaphore(2); bulkhead.acquireUninterruptibly(2);
    System.out.println(bulkhead.tryAcquire() ? "call" : "refused at once");                                                       // prints refused at once
}
```
The waiting time doubles each time, and the small random part ("jitter") stops a thousand clients from coming back at the same moment. Retry only what may work next time: a timeout or a 503, never a 400. The bulkhead is named after the walls in a ship: one compartment fills up, but the ship floats.

### What is the strangler fig pattern?
```nginx
location /invoices/ { proxy_pass http://invoice-service; }   # new
location /          { proxy_pass http://monolith; }          # everything else
```
The name comes from a plant that grows around a tree until the tree is gone. The big gain is that you can go back at any time: one line in the proxy. A full rewrite, in contrast, brings no value until the last day, while the old system keeps changing underneath. Sending 5% of the traffic to the new service first makes it safer still.

### What are the levels of the test pyramid?
```text
        /  UI, end to end  \        5      minutes, break often
      /  service, contract   \      50     seconds
    /     unit tests           \    500    milliseconds
```
If a bug is found at the top, ask whether a test further down could have found it, and write that one. The numbers are only an example. In small services with little logic and much database work, many teams have more tests in the middle, and that is fine; what matters is that the tests are quick and that people trust them.

### What is synthetic (semantic) monitoring?
```java
// not run: runs against production
@Scheduled(fixedRate = 60_000)
void canOrder() {
    var answer = client.post().uri("/orders").header("X-Synthetic", "true").body(TEST_ORDER).retrieve().toBodilessEntity();
    meter.gauge("synthetic.order.ok", answer.getStatusCode().is2xxSuccessful() ? 1 : 0);
}
```
All servers can be green while nobody can buy, for example because a certificate at the payment provider ran out. At night there are few real users, so a robot notices first. Mark these orders clearly, or the warehouse sends a parcel to a test customer and the sales report is wrong.

### What is eventual consistency?
```java
var writeSide = new AtomicInteger(5); var readCopy = new AtomicInteger(5);
var update = CompletableFuture.runAsync(() -> readCopy.set(writeSide.get()), CompletableFuture.delayedExecutor(200, TimeUnit.MILLISECONDS));
writeSide.set(4);
System.out.println("right after: " + readCopy);     // prints right after: 5
update.join();
System.out.println("a moment later: " + readCopy);  // prints a moment later: 4
```
For 200 ms, two people could get different answers, and both were told "the truth". Ask the business, not only the developers: a shop may sell one item too many and apologise, but an account may not be overdrawn. For the user's own changes, show what they just saved, so nobody thinks it was lost.

### What does "design for failure" mean?
```java
static String recommendations() { throw new IllegalStateException("service down"); }
static String page() {
    String extra; try { extra = recommendations(); } catch (RuntimeException e) { extra = "(bestsellers)"; }
    return "product, price, " + extra;
}
void main() { System.out.println(page()); } // prints product, price, (bestsellers)
```
Go through each call and ask: what does the user see if this fails? Some parts may be missing, as here; others, such as the price, may not. Then really try it: switch the service off in the test system, or make it slow, which is worse than off. Netflix made this famous by stopping servers at random in production.

### The main parts?
```java
// not run: needs a broker
try (var producer = new KafkaProducer<String, String>(config)) {
    producer.send(new ProducerRecord<>("orders", "order-7", "{\"cents\":500}"),        // topic, key, value
            (meta, error) -> System.out.println("partition " + meta.partition() + ", offset " + meta.offset()));
}
```
Read it like an address: *topic* orders, *partition* 2, *offset* 1041 is exactly one record. Compare it with a book series: the topic is the series, partitions are the volumes, the offset is the page, and each reader group has its own bookmark. Reading does not remove anything.

### Is order guaranteed?
```java
static int partition(String key, int count) { return Math.floorMod(key.hashCode(), count); }    // Kafka uses murmur2; the idea is the same
void main() {
    Map<Integer, List<String>> log = new TreeMap<>();
    for (String e : List.of("o1:created", "o2:created", "o1:paid", "o2:cancelled", "o1:sent")) log.computeIfAbsent(partition(e.split(":")[0], 2), k -> new ArrayList<>()).add(e);
    log.values().forEach(System.out::println);
}
// prints [o1:created, o1:paid, o1:sent]
// prints [o2:created, o2:cancelled]
```
Within each order, the events are in the right order. Whether o2 or o1 comes first overall is not promised, and usually nobody cares. The order can still break in **your** code: if the listener gives records to a thread pool, or a failed record goes to a retry topic, a later one may overtake it.

### More consumers than partitions?
```java
static Map<Integer, List<Integer>> assign(int partitions, int consumers) {
    var result = new TreeMap<Integer, List<Integer>>();
    for (int c = 0; c < consumers; c++) result.put(c, new ArrayList<>());
    for (int p = 0; p < partitions; p++) result.get(p % consumers).add(p);
    return result;
}
void main() {
    System.out.println(assign(3, 2)); // prints {0=[0, 2], 1=[1]}
    System.out.println(assign(3, 5)); // prints {0=[0], 1=[1], 2=[2], 3=[], 4=[]}
}
```
Two of the five have nothing to do; they are only spare. So choose the number of partitions with growth in mind, perhaps 12 rather than 3, since adding some later moves the keys. Three copies of a service with `concurrency = 4` are 12 consumers. Newer versions of Kafka also have *share groups*, where several consumers work on one partition, but without order.

### How do you avoid losing messages?
```properties
# producer
acks=all
enable.idempotence=true
delivery.timeout.ms=120000
# topic
min.insync.replicas=2          # with replication factor 3
# consumer
enable.auto.commit=false
```
`acks=all` alone is not enough: "all" means all replicas *in sync*, and that may be only the leader. `min.insync.replicas=2` closes this gap; if only one is left, writing fails and you notice. And look at the result of `send`: it returns at once, and an error arrives later in the future or callback. Ignoring it is the most common way to lose data.

### At-most-once, at-least-once, exactly-once?
```java
static int run(boolean commitFirst) {                      // the consumer crashes once, between its two steps, at record 1
    int committed = 0, processed = 0; boolean crashed = false;
    while (committed < 3) {
        int record = committed;
        if (commitFirst) { committed++; if (record == 1 && !crashed) { crashed = true; continue; } processed++; }
        else { processed++; if (record == 1 && !crashed) { crashed = true; continue; } committed++; }
    }
    return processed;
}
void main() {
    System.out.println("commit first: " + run(true) + " of 3");    // prints commit first: 2 of 3
    System.out.println("commit after: " + run(false) + " of 3");   // prints commit after: 4 of 3
}
```
The same crash loses a record in one case and repeats it in the other. Repeating can be handled, losing cannot, so commit after. Then make the work repeatable: `insert into processed(event_id)` with a unique key, in the same transaction as the change. A duplicate then fails on the insert and is skipped.

### Does retry still work if my listener catches the exception?
```java
// not run: needs Spring Kafka
@KafkaListener(topics = "orders")
void wrong(Order order) {
    try { service.save(order); } catch (Exception e) { log.error("failed", e); }   // the offset is committed: record gone
}
@Bean DefaultErrorHandler errors(KafkaTemplate<Object, Object> template) {
    var handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), new FixedBackOff(1_000, 3));
    handler.addNotRetryableExceptions(IllegalArgumentException.class);
    return handler;
}
```
From Spring's view, a method that returns normally was successful. Let the exception out: the handler waits a second, tries three more times, and puts the record into the dead-letter topic. A record that cannot even be read as JSON fails **before** your method; wrap the deserializer in `ErrorHandlingDeserializer`, or it is tried again for ever.

### What is a rebalance?
```properties
max.poll.interval.ms=300000      # longest time between two polls
max.poll.records=50              # 50 records x 2 s = 100 s, well below 300 s
session.timeout.ms=45000         # no heartbeat for so long: considered dead
partition.assignment.strategy=org.apache.kafka.clients.consumer.CooperativeStickyAssignor
```
A typical story: a slow web call makes 500 records take ten minutes. Kafka thinks the consumer is stuck and gives its partitions to another, which starts the same records and is slow as well, and so on without end. The commit then fails with `CommitFailedException`. The cooperative assignor moves only the partitions that must move, so the others go on working.

### Is consumption synchronous?
```java
// not run: needs a broker
while (running) {
    ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));   // ask for the next records
    for (var r : records) process(r);                                                  // one after the other
    consumer.commitSync();
}
```
Because the consumer asks, a slow one is not flooded; it only falls behind. `@KafkaListener` hides this loop. The consumer is not thread-safe: do not touch it from another thread, except for `wakeup()`. The producer never waits for a consumer and does not even know whether one exists.

### How does Kafka store messages?
```java
var log = new ArrayList<String>(); var offsets = new HashMap<String, Integer>(Map.of("billing", 0, "search", 0));
Collections.addAll(log, "a", "b", "c");
offsets.put("billing", 3);                                          // billing has read everything
offsets.put("search", 1);                                           // search is slower
System.out.println(log.subList(offsets.get("search"), log.size())); // prints [b, c]
offsets.put("billing", 0);                                          // read again after fixing a bug
System.out.println(log.subList(offsets.get("billing"), 3));         // prints [a, b, c]
```
Each group moves only its own number, and nothing is deleted by reading. Appending at the end of a file and reading in sequence are what disks do fastest, and this explains Kafka's speed. After `retention.ms`, whole old files are dropped, whether read or not. So a group that is off for longer than that loses data.

### What do replicas and ISR mean?
```text
partition 0     broker 1 (leader)    0 1 2 3 4 5
                broker 2 (follower)  0 1 2 3 4 5     in sync
                broker 3 (follower)  0 1 2           behind: not in the ISR

min.insync.replicas=2: writing works. If broker 2 fails too, it stops with NotEnoughReplicas.
```
If broker 1 dies, broker 2 becomes the leader and nothing is lost. Broker 3 may not take over, since records 3 to 5 would vanish; `unclean.leader.election.enable=true` would allow that. With replication factor 3 you can restart one broker at a time without anyone noticing. Factor 2 with `min.insync.replicas=2` stops at the first restart.

### How do you choose a key?
```java
static int partition(String key) { return Math.floorMod(key.hashCode(), 6); }
void main() {
    var byCountry = new TreeMap<Integer, Integer>(); var byOrder = new TreeMap<Integer, Integer>();
    for (int i = 0; i < 6000; i++) { byCountry.merge(partition(i % 10 < 9 ? "IN" : "DE"), 1, Integer::sum); byOrder.merge(partition("order-" + i), 1, Integer::sum); }
    System.out.println(Collections.max(byCountry.values()) >= 5400);              // prints true
    System.out.println(byOrder.size() + " " + (Collections.max(byOrder.values()) < 1500)); // prints 6 true
}
```
With the country as key, one partition got at least 5,400 of 6,000 records, and one consumer does nearly all the work. Ask what must stay in order: the events of one order, usually. If nothing has to, send no key, and Kafka spreads the records by itself.

### How do you handle a message that always fails?
```java
var topic = new ArrayDeque<>(List.of("1", "2", "oops", "4")); var deadLetters = new ArrayList<String>(); int sum = 0;
while (!topic.isEmpty()) {
    String record = topic.poll();
    for (int attempt = 1; attempt <= 3; attempt++) {
        try { sum += Integer.parseInt(record); break; }
        catch (NumberFormatException e) { if (attempt == 3) deadLetters.add(record); }
    }
}
System.out.println(sum + " " + deadLetters); // prints 7 [oops]
```
Record 4 was still processed. Without the limit, the consumer would try "oops" for ever, and everything behind it in the partition would wait: a "poison pill". Decide who looks at the dead letters, and build a way to send them again after the fix. A topic nobody reads is only a slower way to lose data.

### What is consumer lag?
```bash
kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group billing
# PARTITION  CURRENT-OFFSET  LOG-END-OFFSET  LAG
# 0          1041            1043            2
# 1          800             95210           94410
```
Look at each partition, not only at the sum. Here, one is fine and the other is far behind: a hot key, or a record that keeps failing there. If all of them grow evenly, the whole group is too slow. Lag in **seconds** says more than a number of records: "users see their order four minutes late".

### What is a schema registry for?
```json
{ "type": "record", "name": "OrderPlaced", "fields": [
    { "name": "id",       "type": "string" },
    { "name": "cents",    "type": "long" },
    { "name": "currency", "type": "string", "default": "EUR" } ] }
```
`currency` is new and has a default, so a new reader can still read old records: the registry accepts it. Without the default it would refuse, and the build would fail, not the consumers at night. With *backward* compatibility, the usual setting, update the consumers first and then the producers. Each record carries only a small schema id, not the whole schema.

### Kafka vs RabbitMQ?
| Question | Kafka | RabbitMQ |
|---|---|---|
| After reading | Stays until its time is up | Deleted once confirmed |
| A new reader wants old messages | Yes | No (except with streams) |
| Order | Per partition | Per queue, with one consumer |
| Slow single message | Blocks its partition | Others go on |
| Delay, priority, routing rules | You build it | Built in |

"Resize this image" is a task: one worker does it and it is over, so RabbitMQ or SQS. "An order was placed" is a fact that billing, search and reports want to know, some of them only next month: Kafka.

### What is log compaction?
```java
var log = List.of("7:Pune", "8:Delhi", "7:Goa", "8:null", "9:Agra");
var latest = new LinkedHashMap<String, String>();
for (String r : log) { String[] p = r.split(":"); if (p[1].equals("null")) latest.remove(p[0]); else latest.put(p[0], p[1]); }
System.out.println(latest); // prints {7=Goa, 9=Agra}
```
Set `cleanup.policy=compact`. A new service reads the topic from the start and has the current address of every customer, without asking anyone. A record with an empty value (a "tombstone") deletes the key. It happens in the background now and then, so readers may still see older values for a time. Every record needs a key.

### An API is slow. How do you improve it?
```java
static String slow(String name) { try { Thread.sleep(300); } catch (InterruptedException e) { } return name; }
void main() {
    long t = System.nanoTime();
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
        var a = CompletableFuture.supplyAsync(() -> slow("price"), pool); var b = CompletableFuture.supplyAsync(() -> slow("stock"), pool); var c = CompletableFuture.supplyAsync(() -> slow("reviews"), pool);
        System.out.println(List.of(a.join(), b.join(), c.join()));              // prints [price, stock, reviews]
    }
    System.out.println(Duration.ofNanos(System.nanoTime() - t).toMillis() < 800); // prints true
}
```
Three calls of 300 ms took about 300 ms together, not 900. But do this only after measuring. If the trace shows 1,200 ms in one SQL statement, an index is the answer, and threads would not help. Tell it as a story with numbers: "p95 was 2.1 s; the trace showed 80 queries; a fetch join brought it to 180 ms."

### Caching: what are the risks?
```java
var cache = new ConcurrentHashMap<String, String>(); var dbCalls = new AtomicInteger();
try (var pool = Executors.newFixedThreadPool(20)) {
    for (int i = 0; i < 20; i++) pool.submit(() -> cache.computeIfAbsent("top", k -> { dbCalls.incrementAndGet(); try { Thread.sleep(50); } catch (InterruptedException e) { } return "bestsellers"; }));
}
System.out.println(dbCalls); // prints 1
```
Twenty users asked at the same moment, and the database was asked once, since the others waited for the first. With a plain `get` followed by `put`, all twenty would have gone through: that is the stampede. In Spring: `@Cacheable(sync = true)`. This works inside one server; with Redis, use a short lock. Also give the expiry times a small random part, so that not everything expires at once.

### Sending a large file to the UI?
```java
// not run: needs Spring MVC and the AWS SDK
@GetMapping("/reports/{id}")
ResponseEntity<StreamingResponseBody> download(@PathVariable("id") String id) {
    StreamingResponseBody body = out -> { try (var in = storage.open(id)) { in.transferTo(out); } };   // small pieces
    return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=\"report.csv\"").body(body);
}
@GetMapping("/reports/{id}/link")
URL link(@PathVariable("id") String id) {
    return presigner.presignGetObject(b -> b.signatureDuration(Duration.ofMinutes(5)).getObjectRequest(r -> r.bucket("reports").key(id))).url();
}
```
With `byte[]`, ten users and a file of 500 MB need 5 GB of memory. `transferTo` uses a few kilobytes. With the link, the file does not pass through your server at all. Check that the user may see the report **before** creating the link, because whoever has it can download. A report that takes minutes to create should be a job: answer 202 and tell the user when it is ready.

### Updating the UI without a page refresh?
```java
// not run: needs Spring MVC
@GetMapping(path = "/orders/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
SseEmitter events(@PathVariable("id") String id) {
    var emitter = new SseEmitter(60_000L);
    listeners.put(id, emitter); emitter.onCompletion(() -> listeners.remove(id));
    return emitter;                                      // later: emitter.send(new StatusChanged("SENT"))
}
// browser:  new EventSource("/orders/7/events").onmessage = e => show(JSON.parse(e.data));
```
The browser reconnects on its own after a break. With several servers, the event may arrive at another copy than the one the browser is connected to; send it to all copies through Redis or Kafka. Take WebSocket if the client also talks a lot, as in a chat or a game. And if a delay of 30 seconds is fine, polling is the cheapest.

### How do you collect logs from many services?
```java
String traceId = "4bf92f35";
String line = "{\"time\":\"2026-12-26T10:00:00Z\",\"level\":\"ERROR\",\"service\":\"payment\",\"traceId\":\"%s\",\"message\":\"card declined\"}".formatted(traceId);
System.out.println(line.contains("\"traceId\":\"4bf92f35\"")); // prints true
```
As JSON, `service = payment and level = ERROR` is a real query, not a text search. Spring Boot writes such lines with `logging.structured.format.console=ecs`. Write to standard output and not to a file: a container's disk disappears with the container. Agree on field names across teams, or one has `orderId` and the other `order_id`. Keep an eye on the bill: debug logs in production are expensive.

### What do Prometheus and Grafana do?
```promql
# share of failed requests in the last five minutes
sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))

# 95% of the requests were faster than …
histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))
```
Prometheus **fetches** the numbers every 15 seconds or so; your service does not send them. A counter only goes up, so you always look at its `rate`. The second query needs `management.metrics.distribution.percentiles-histogram.http.server.requests=true`. Never use a user id as a label: each value makes a new time series, and Prometheus runs out of memory.

### Metrics, logs and traces: which for what?
```text
10:02  metric   error rate of "checkout" is 8%                 something is wrong
10:03  trace    checkout -> payment -> bank: 5.0 s, timeout    where
10:04  log      "bank: certificate expired", traceId=4bf9…     why
```
That is a good story for an interview, because it shows the three working together. Metrics are cheap, since a million requests are still one number. Traces are usually kept only in part, for example 10% and every failed one. Logs are the most detailed and the most expensive.

### SOA vs microservices?
| | SOA | Microservices |
|---|---|---|
| Goal | Reuse across the company | Teams can release alone |
| In the middle | Enterprise service bus with rules | Simple HTTP or a broker |
| Data | Often one large shared model | Each service has its own |
| Messages | SOAP, XML | REST, gRPC, events |

Both split a system into services, so the difference is one of degree and purpose. In SOA, duplication was the enemy. In microservices, a little duplication is accepted if two teams then do not have to wait for each other.

### Payment and product service: how do you keep them consistent?
```java
enum Status { PENDING, CONFIRMED, CANCELLED }
static int free = 1;
static Status order(boolean cardWorks) {
    if (free == 0) return Status.CANCELLED;
    free--;                                            // reserve, with an expiry time in real life
    if (cardWorks) return Status.CONFIRMED;
    free++;                                            // compensate
    return Status.CANCELLED;
}
void main() {
    System.out.println(order(false) + " " + free);     // prints CANCELLED 1
    System.out.println(order(true) + " " + free);      // prints CONFIRMED 0
    System.out.println(order(true) + " " + free);      // prints CANCELLED 0
}
```
Why reserve first and pay second? Releasing an item is free and invisible, but refunding money costs fees and trust. Let the reservation expire after 15 minutes, in case the payment service never answers. When it is unclear whether a payment went through, ask the provider with the same idempotency key before you do anything else. "We would use XA transactions" is the answer to avoid: slow, and most providers do not support it.
