### What is a functional interface?
```java
@FunctionalInterface interface Tax {
    double on(double amount);                              // the one abstract method
    default Tax plus(double fee) { return a -> on(a) + fee; }
}
void main() {
    Tax vat = a -> a * 0.2;
    System.out.println(vat.on(100));          // prints 20.0
    System.out.println(vat.plus(3).on(100));  // prints 23.0
}
```
The lambda is matched to the one abstract method by its shape: one `double` in, one `double` out. Add a second abstract method, and `@FunctionalInterface` reports the error here instead of at every lambda. Use the built-in interfaces when a plain shape is enough, and your own when the name helps the reader, as `Tax` does.

### Why must variables used in a lambda be effectively final?
```java
static Supplier<Integer> maker() {
    int base = 10;
    return () -> base + 1;               // base lives on, although maker() has ended
}
void main() {
    System.out.println(maker().get());   // prints 11
    // int total = 0; List.of(1, 2).forEach(n -> total += n);   does not compile
    System.out.println(Stream.of(1, 2).mapToInt(n -> n).sum()); // prints 3
}
```
The local variable is gone when `maker()` returns, so the lambda needs its own copy. If either side could change its copy, they would disagree. People get round the rule with an `int[1]` or an `AtomicInteger`; usually a `sum` or `collect` is the better answer. Fields are not copied, so a lambda may change them, with all the usual thread risks.

### Why were default methods added?
```java
interface Shop {                               // version 1 had only price()
    int price();
    default int priceWithTax() { return price() * 120 / 100; }   // added later
}
static class OldShop implements Shop { public int price() { return 50; } }  // not edited
void main() { System.out.println(new OldShop().priceWithTax()); } // prints 60
```
Without `default`, adding a method to `Shop` would break every class that implements it. In Java 8, `Collection` got `stream()` in this way, and thousands of libraries kept working.

### Intermediate vs terminal operations?
```java
var s = Stream.of("a", "bb", "ccc")
        .filter(x -> { System.out.println("filter " + x); return x.length() > 1; })
        .map(x -> { System.out.println("map " + x); return x.toUpperCase(); });
System.out.println("nothing yet");
System.out.println(s.findFirst().get());
// prints nothing yet
// prints filter a
// prints filter bb
// prints map bb
// prints BB
```
Two lessons. Nothing runs until `findFirst` asks. And elements go through the whole pipeline one at a time, so `ccc` is never looked at. That is why putting `filter` before an expensive `map` saves work.

### `map` vs `flatMap`?
```java
record Order(String id, List<String> items) {}
var orders = List.of(new Order("1", List.of("pen", "ink")), new Order("2", List.of("pen")));
System.out.println(orders.stream().map(Order::items).toList());                                  // prints [[pen, ink], [pen]]
System.out.println(orders.stream().flatMap(o -> o.items().stream()).distinct().toList());        // prints [pen, ink]
System.out.println(Optional.of("5").flatMap(x -> Optional.of(Integer.parseInt(x))).get());       // prints 5
```
`map` keeps one result for each order, so you get lists inside a list. `flatMap` empties them into one stream. `Optional.flatMap` works in the same way: use it when your function already returns an `Optional`, to avoid an `Optional<Optional<T>>`.

### `findFirst` vs `findAny`; what does `anyMatch` return?
```java
var n = List.of(3, 8, 5, 10);
System.out.println(n.stream().filter(x -> x > 4).findFirst().get());         // prints 8
System.out.println(n.stream().anyMatch(x -> x > 9));                         // prints true
System.out.println(Stream.<Integer>empty().allMatch(x -> x > 100));          // prints true
System.out.println(Stream.<Integer>empty().anyMatch(x -> true));             // prints false
```
`allMatch` on nothing is true because no element breaks the rule. This can bite: "all approvals given" is true when there are no approvals, so check for an empty list as well. In a parallel stream, `findAny` can return the first one that any thread finds.

### `reduce` vs `collect`?
```java
var words = List.of("a", "b", "c");
System.out.println(Stream.of(1, 2, 3).reduce(0, Integer::sum));                     // prints 6
System.out.println(words.stream().reduce("", (x, y) -> x + y));                     // prints abc
System.out.println(words.stream().collect(Collectors.joining(",")));                // prints a,b,c
```
The second line works, but creates a new String at each step. `joining` fills one builder. The rule for `reduce`: the first value must be neutral (0 for a sum, 1 for a product) and the function must not care about grouping. Subtraction breaks that rule and gives different results in parallel.

### When should you use a parallel stream?
```java
long sum = LongStream.rangeClosed(1, 1_000_000).parallel().filter(x -> x % 3 == 0).sum();
System.out.println(sum);                                             // prints 166666833333
var unsafe = new ArrayList<Integer>();
// IntStream.range(0, 1000).parallel().forEach(unsafe::add);         loses items or throws
var safe = IntStream.range(0, 1000).parallel().boxed().toList();
System.out.println(safe.size() + " " + safe.get(999));               // prints 1000 999
```
The sum works because the parts are independent. The commented line is the classic mistake: many threads change one ArrayList. Collecting is safe and even keeps the order. In a web server, all requests share the same common pool, so one slow parallel stream delays the others.

### `Optional.of` vs `ofNullable`?
```java
record User(String name, String email) {}
static Optional<User> find(int id) { return id == 1 ? Optional.of(new User("Asha", null)) : Optional.empty(); }
void main() {
    System.out.println(find(1).map(User::name).orElse("guest"));       // prints Asha
    System.out.println(find(1).map(User::email).orElse("no email"));   // prints no email
    System.out.println(find(2).map(User::name).orElse("guest"));       // prints guest
}
```
In the second line the user exists but the email is null; `map` turns that null into an empty Optional, so nothing breaks. Use `of` when null would be a bug you want to notice at once, and `ofNullable` for values from old code that may be null.

### `Collectors.toList()` vs `toSet()` vs `Stream.toList()`?
```java
var in = List.of("b", "a", "b");
System.out.println(in.stream().toList());                                              // prints [b, a, b]
Set<String> ordered = in.stream().collect(Collectors.toCollection(LinkedHashSet::new));
Set<String> sorted = in.stream().collect(Collectors.toCollection(TreeSet::new));
System.out.println(ordered + " " + sorted);                                            // prints [b, a] [a, b]
try { in.stream().toList().add("c"); }
catch (UnsupportedOperationException e) { System.out.println("read-only"); }           // prints read-only
```
Replacing `collect(Collectors.toList())` with `toList()` in old code usually works, but fails if someone adds to or sorts the result later. If you need a list you can change, say so: `toCollection(ArrayList::new)`.

### What happens with duplicate keys in `toMap`?
```java
record Sale(String city, int amount) {}
var sales = List.of(new Sale("Pune", 5), new Sale("Delhi", 7), new Sale("Pune", 3));
try { sales.stream().collect(Collectors.toMap(Sale::city, Sale::amount)); }
catch (IllegalStateException e) { System.out.println(e.getMessage()); }  // prints Duplicate key Pune (attempted merging values 5 and 3)
Map<String, Integer> total = sales.stream().collect(Collectors.toMap(Sale::city, Sale::amount, Integer::sum, TreeMap::new));
System.out.println(total); // prints {Delhi=7, Pune=8}
```
The third argument decides what to do with two values for a key: add them, keep the first `(a, b) -> a`, or keep the last. The fourth picks the kind of map. This fault often appears only in production, when the first duplicate arrives.

### How do you handle exceptions in a stream?
```java
sealed interface Result permits Ok, Bad {}
record Ok(int value) implements Result {}
record Bad(String input) implements Result {}
static Result parse(String s) {
    try { return new Ok(Integer.parseInt(s)); } catch (NumberFormatException e) { return new Bad(s); }
}
void main() {
    var all = Stream.of("1", "x", "3").map(s -> parse(s)).toList();
    System.out.println(all.stream().mapMulti((Result r, Consumer<Integer> out) -> { if (r instanceof Ok o) out.accept(o.value()); }).toList()); // prints [1, 3]
    System.out.println(all.stream().filter(r -> r instanceof Bad).toList()); // prints [Bad[input=x]]
}
```
One bad line did not stop the rest, and you can still report it. If one failure should stop everything, wrap the checked exception in an unchecked one, such as `UncheckedIOException`, inside a small method.

### Do streams improve performance?
```java
int[] data = IntStream.range(0, 1000).toArray();
int loop = 0;
for (int x : data) if (x % 2 == 0) loop += x;
int stream = Arrays.stream(data).filter(x -> x % 2 == 0).sum();
System.out.println(loop == stream); // prints true
System.out.println(Stream.iterate(1, x -> x + 1).filter(x -> x * x > 50).findFirst().get()); // prints 8
```
Both ways are fast enough for almost any code. A stream has a small start-up cost, and `Stream<Integer>` also boxes each number. The real benefit is in reading, and in laziness: the last line works on an endless stream and stops at 8. To compare speeds properly, use JMH, not `System.nanoTime` around a loop.

### Can a functional interface extend another interface?
```java
interface Named { default String name() { return "rule"; } }
interface Rule { boolean test(int x); }
@FunctionalInterface interface NamedRule extends Rule, Named {}      // one abstract method in all
void main() {
    NamedRule positive = x -> x > 0;
    System.out.println(positive.name() + " " + positive.test(5)); // prints rule true
}
```
Count all abstract methods, including inherited ones. `Comparator` is a good example to mention: it also declares `equals`, but that comes from `Object` and does not count.

### `orElse` vs `orElseGet`?
```java
static String load() { System.out.println("loading"); return "default"; }
void main() {
    Optional<String> found = Optional.of("cached");
    System.out.println(found.orElse(load()));
    System.out.println(found.orElseGet(() -> load()));
}
// prints loading
// prints cached
// prints cached
```
`orElse` is an ordinary method, so its argument is worked out first, even though it is not needed. If `load()` reads or writes a database, that costs time or has side effects. For a constant, `orElse("none")` is fine.

### What does `count()` return?
```java
long n = Stream.of(1, 2, 3).filter(x -> x > 1).count();
System.out.println(n);                                    // prints 2
var seen = new ArrayList<Integer>();
System.out.println(Stream.of(1, 2, 3).peek(seen::add).count()); // prints 3
System.out.println(seen);                                 // prints []
```
The `peek` never ran: the source already knew it had 3 elements, and `peek` cannot change that. With a `filter` in between it would run. So never put needed work in `peek` or in a `map` that is there only for its side effects.

### Stateless vs stateful operations?
```java
Stream.of(3, 1, 2)
      .peek(x -> System.out.println("in " + x))
      .sorted()
      .forEach(x -> System.out.println("out " + x));
// prints in 3
// prints in 1
// prints in 2
// prints out 1
// prints out 2
// prints out 3
```
`sorted` has to see everything before it can pass on the first item, so the one-at-a-time flow stops there. On an endless stream it would never finish. Put `filter` and `limit` before `sorted` when the meaning allows it.

### Types of method reference?
```java
Function<String, Integer> parse = Integer::parseInt;       // static
String greeting = "hello";
Supplier<Integer> length = greeting::length;               // on one object
Function<String, String> upper = String::toUpperCase;      // on whatever object arrives
Supplier<List<String>> maker = ArrayList::new;             // constructor
System.out.println(parse.apply("7") + length.get());       // prints 12
System.out.println(upper.apply("ok") + maker.get());       // prints OK[]
```
The third kind confuses people: `String::toUpperCase` takes the String itself as its input, so it equals `s -> s.toUpperCase()`. Use a lambda if the reference is harder to read.

### Which date class should you use?
```java
System.out.println(LocalDate.of(2026, 1, 31).plusMonths(1));                                      // prints 2026-02-28
var meeting = ZonedDateTime.of(2026, 7, 1, 9, 0, 0, 0, ZoneId.of("Europe/London"));
System.out.println(meeting.withZoneSameInstant(ZoneId.of("Asia/Kolkata")).toLocalTime());         // prints 13:30
System.out.println(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1))); // prints 59
var night = ZonedDateTime.of(2026, 3, 28, 12, 0, 0, 0, ZoneId.of("Europe/London"));
System.out.println(night.plusDays(1).getHour() + " " + night.plusHours(24).getHour());            // prints 12 13
```
The last line crosses the start of summer time. "One day later" keeps the clock at 12, while "24 hours later" shows 13. Store what happened as an `Instant` in UTC and convert it for display. For a future appointment, store the local time and the zone, since the rules may change.

### What about Nashorn and `jjs`?
```java
import java.util.stream.*;
void main() throws Exception {
    Class<?> manager = Class.forName("javax.script.ScriptEngineManager");
    Object m = manager.getConstructor().newInstance();
    System.out.println(manager.getMethod("getEngineByName", String.class).invoke(m, "nashorn")); // prints null
}
```
The scripting interface is still in the JDK, but no JavaScript engine comes with it, so you get `null` and later a `NullPointerException`. If an old program needs one, add GraalJS or the separate Nashorn library as a dependency.

### What did Java 8 add?
```java
var people = Map.of("Asha", 31, "Li", 25, "Ravi", 40);
// Java 7: a loop, an if, a list and an anonymous Comparator, about 12 lines
System.out.println(people.entrySet().stream()
        .filter(e -> e.getValue() > 30)
        .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
        .map(Map.Entry::getKey)
        .collect(Collectors.joining(", ")));     // prints Ravi, Asha
```
One statement uses lambdas, streams, method references and a static interface method. If you are asked for the most important change, say: behaviour can be passed as a value. Streams, `CompletableFuture` and modern Spring configuration all build on that.

### What is the syntax of a lambda?
```java
Runnable none = () -> System.out.println("run");
Function<Integer, Integer> one = x -> x * x;
BinaryOperator<Integer> two = (a, b) -> a + b;
Comparator<String> block = (a, b) -> {
    int byLength = Integer.compare(a.length(), b.length());
    return byLength != 0 ? byLength : a.compareTo(b);
};
none.run();                                                        // prints run
System.out.println(one.apply(4) + two.apply(1, 2));                // prints 19
System.out.println(Stream.of("bb", "c", "a").sorted(block).toList()); // prints [a, c, bb]
```
With braces you must write `return`; without them the expression is the result. If a lambda grows past about three lines, move it to a named method and use a method reference.

### Which built-in functional interfaces should you know?
```java
Predicate<String> empty = String::isEmpty;
Function<String, Integer> size = String::length;
Consumer<String> show = System.out::println;
Supplier<String> hello = () -> "hello";
BiFunction<Integer, Integer, Integer> times = (a, b) -> a * b;
show.accept(hello.get());                           // prints hello
System.out.println(empty.test("") + " " + size.apply("four") + " " + times.apply(3, 5)); // prints true 4 15
System.out.println(IntStream.of(1, 2, 3).filter(x -> x % 2 == 1).sum());                 // prints 4
```
Remember them by the question they answer: is it so (`Predicate`), what does it become (`Function`), do something with it (`Consumer`), give me one (`Supplier`).

### How do you combine functions?
```java
Predicate<String> notEmpty = Predicate.not(String::isEmpty);
Predicate<String> shortText = s -> s.length() < 5;
System.out.println(Stream.of("", "java", "streams").filter(notEmpty.and(shortText)).toList()); // prints [java]
Function<Integer, Integer> plus1 = x -> x + 1, times2 = x -> x * 2;
System.out.println(plus1.andThen(times2).apply(5));   // prints 12
System.out.println(plus1.compose(times2).apply(5));   // prints 11
```
`andThen` reads from left to right: (5 + 1) × 2. `compose` runs the argument first: 5 × 2 + 1. Small rules with names, joined with `and` and `or`, are easier to test than one long condition.

### What are static methods in interfaces for?
```java
interface Validator<T> {
    boolean valid(T value);
    static <T> Validator<T> all(List<Validator<T>> rules) { return v -> rules.stream().allMatch(r -> r.valid(v)); }
}
void main() {
    Validator<String> v = Validator.all(List.of(s -> s.length() > 3, s -> s.contains("@")));
    System.out.println(v.valid("a@b.c") + " " + v.valid("abcd")); // prints true false
}
```
Before Java 8 this helper would have needed a separate class, `Validators`, just as `Collections` exists beside `Collection`. Now it lives where people look for it.

### Stream vs collection?
```java
var list = new ArrayList<>(List.of(1, 2));
var stream = list.stream();
list.add(3);                                  // before the terminal operation
System.out.println(stream.count());           // prints 3
try { stream.count(); }
catch (IllegalStateException e) { System.out.println("already used"); } // prints already used
```
The stream did not copy the list: it reads it only when the work starts, so it saw the 3. Because a stream can be used once, return a `List` from your methods, unless the data is too large to hold.

### How do you create a stream?
```java
System.out.println(Stream.iterate(1, x -> x < 100, x -> x * 3).toList());         // prints [1, 3, 9, 27, 81]
System.out.println(IntStream.rangeClosed(1, 5).sum());                            // prints 15
System.out.println("banana".chars().filter(c -> c == 'a').count());               // prints 3
System.out.println(Pattern.compile("[,;]").splitAsStream("a,b;c").toList());      // prints [a, b, c]
System.out.println(Stream.concat(Stream.of(1), Stream.of(2)).toList());           // prints [1, 2]
```
`range` leaves out the end, `rangeClosed` includes it. `chars()` gives numbers, not characters, so add `.mapToObj(c -> (char) c)` when you need characters. `Stream.ofNullable(x)` gives no elements for null.

### Why use `IntStream` instead of `Stream<Integer>`?
```java
record Item(String name, int price) {}
var cart = List.of(new Item("pen", 10), new Item("bag", 50), new Item("ink", 30));
var stats = cart.stream().mapToInt(Item::price).summaryStatistics();
System.out.println(stats.getMin() + " " + stats.getMax() + " " + stats.getAverage()); // prints 10 50 30.0
System.out.println(IntStream.empty().average().isPresent());                          // prints false
System.out.println(IntStream.of(1, 2).boxed().toList());                              // prints [1, 2]
```
One pass gives minimum, maximum, sum and average. `average()` returns an `OptionalDouble`, because an empty list has no average. Use `boxed()` to get back to objects, since `IntStream` has no `collect(toList())`.

### `groupingBy` vs `partitioningBy`?
```java
record Emp(String name, String dept, int pay) {}
var emps = List.of(new Emp("Asha", "IT", 50), new Emp("Ravi", "IT", 70), new Emp("Li", "HR", 40));
Map<String, Double> average = emps.stream()
        .collect(Collectors.groupingBy(Emp::dept, TreeMap::new, Collectors.averagingInt(Emp::pay)));
Map<Boolean, Long> rich = emps.stream()
        .collect(Collectors.partitioningBy(e -> e.pay() > 100, Collectors.counting()));
Map<String, List<String>> names = emps.stream()
        .collect(Collectors.groupingBy(Emp::dept, TreeMap::new, Collectors.mapping(Emp::name, Collectors.toList())));
System.out.println(average); // prints {HR=40.0, IT=60.0}
System.out.println(rich);    // prints {false=3, true=0}
System.out.println(names);   // prints {HR=[Li], IT=[Asha, Ravi]}
```
Nobody earns above 100, yet `true=0` is there; with `groupingBy` that key would be missing and `get(true)` would be null. In SQL terms: `groupingBy` is `GROUP BY`, and the last collector is the aggregate function.

### What do `takeWhile`, `dropWhile` and `mapMulti` do?
```java
var temps = List.of(18, 21, 35, 19);
System.out.println(temps.stream().takeWhile(t -> t < 30).toList());  // prints [18, 21]
System.out.println(temps.stream().filter(t -> t < 30).toList());     // prints [18, 21, 19]
System.out.println(temps.stream().dropWhile(t -> t < 30).toList());  // prints [35, 19]
System.out.println(Stream.of(1, 2).<Integer>mapMulti((x, out) -> { out.accept(x); out.accept(x * 10); }).toList()); // prints [1, 10, 2, 20]
```
`takeWhile` fits sorted data, such as log lines up to a certain time, because it can stop early. On unsorted data the result is rarely what you want.

### What are gatherers?
```java
System.out.println(Stream.of(1, 2, 3, 4, 5).gather(Gatherers.windowFixed(2)).toList());     // prints [[1, 2], [3, 4], [5]]
System.out.println(Stream.of(1, 2, 3, 4).gather(Gatherers.windowSliding(3)).toList());      // prints [[1, 2, 3], [2, 3, 4]]
System.out.println(Stream.of(1, 2, 3, 4).gather(Gatherers.scan(() -> 0, Integer::sum)).toList()); // prints [1, 3, 6, 10]
```
Fixed windows suit sending records in batches, sliding windows a moving average, and `scan` a running total. All three were awkward with streams before. `Gatherers.mapConcurrent(10, f)` calls `f` on up to 10 virtual threads and keeps the order.

### When should you not use `Optional`?
```java
record Customer(String name, String phone) {                       // field stays a plain String
    Optional<String> findPhone() { return Optional.ofNullable(phone); }  // the getter is honest
}
void main() {
    var c = new Customer("Asha", null);
    c.findPhone().ifPresentOrElse(System.out::println, () -> System.out.println("no phone")); // prints no phone
    try { c.findPhone().orElseThrow(() -> new IllegalStateException("phone required")); }
    catch (IllegalStateException e) { System.out.println(e.getMessage()); }                   // prints phone required
}
```
As a parameter, `Optional` forces every caller to wrap the value, and the Optional itself could still be null: use two methods instead. For a collection, return an empty list, never `Optional<List<T>>`.

### How do you convert between `Date` and `java.time`?
```java
Date old = new Date(0);
Instant now = old.toInstant();
System.out.println(now);                                               // prints 1970-01-01T00:00:00Z
LocalDate day = now.atZone(ZoneId.of("UTC")).toLocalDate();
System.out.println(day.format(DateTimeFormatter.ofPattern("dd.MM.uuuu"))); // prints 01.01.1970
System.out.println(Date.from(now).equals(old));                        // prints true
System.out.println(LocalDate.parse("2026-12-26").getDayOfWeek());      // prints SATURDAY
```
A `Date` is a moment without a time zone, so you must name a zone to get a calendar day. A shared `SimpleDateFormat` in a static field gives wrong dates under load, a bug that is very hard to reproduce. `DateTimeFormatter` cannot change, so sharing it is safe.

### Can you replace every loop with a stream?
```java
int[] a = {5, 1, 4};
for (int i = 0; i < a.length - 1; i++)           // compares neighbours: a loop is clearer
    if (a[i] > a[i + 1]) { int t = a[i]; a[i] = a[i + 1]; a[i + 1] = t; }
System.out.println(Arrays.toString(a));          // prints [1, 4, 5]
System.out.println(Arrays.stream(a).filter(x -> x > 1).boxed().toList()); // prints [4, 5]
```
Streams suit "filter, change, collect". Loops suit changing things in place, several results at once, or throwing checked exceptions. A `forEach` that changes outside variables is a loop in disguise: write the loop.

### Sum a LinkedList of a million numbers: sequential or parallel?
```java
var list = new LinkedList<Integer>();
for (int i = 1; i <= 1_000_000; i++) list.add(i);
System.out.println(list.stream().mapToLong(Integer::longValue).sum());   // prints 500000500000
System.out.println(list.stream().mapToInt(Integer::intValue).sum());     // prints 1784293664
System.out.println(new ArrayList<>(list).spliterator().trySplit().estimateSize());  // prints 500000
System.out.println(list.spliterator().trySplit().estimateSize());                   // prints 1024
```
The second line is the hidden trap: the total does not fit in an `int`. The last two show the first cut for parallel work: an ArrayList splits in half, while a LinkedList hands over only 1,024 items, after walking through them. Mentioning both points makes this a strong answer.
