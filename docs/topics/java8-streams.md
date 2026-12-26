# Java 8 and streams

Runnable solutions are in [`../java/CodingProblems.java`](../practice/coding-problems.md).

## Concepts

### What is a functional interface?

An interface with exactly one abstract method, so a lambda can implement it. Default, static and `Object` methods do not count. `@FunctionalInterface` makes the compiler check.

| Interface | Method | Typical use |
|---|---|---|
| `Predicate<T>` | `boolean test(T)` | `filter` |
| `Function<T,R>` | `R apply(T)` | `map` |
| `Consumer<T>` | `void accept(T)` | `forEach` |
| `Supplier<T>` | `T get()` | `orElseGet` |
| `UnaryOperator<T>`, `BinaryOperator<T>` | `T apply(...)` | `replaceAll`, `reduce` |

### Why must variables used in a lambda be effectively final?

The lambda captures a copy of the value and may run later on another thread, so a changing local variable would be ambiguous.

### Why were default methods added?

To add methods such as `Collection.stream()` without breaking every existing implementation. Default methods are inherited and can be overridden; static interface methods are neither.

### Intermediate vs terminal operations?

Intermediate (`filter`, `map`, `sorted`) are lazy and return a stream. A terminal one (`collect`, `reduce`, `count`, `findFirst`) starts the work. A stream can be used only once.

### `map` vs `flatMap`?

`map` turns each element into one result. `flatMap` turns each element into a stream and joins them into **one flat stream**.

!!! warning "Trap"

    Your old table says flatMap produces "a stream of stream value". That is what `map` would give you; flatMap removes the nesting.

### `findFirst` vs `findAny`; what does `anyMatch` return?

`findFirst` respects order; `findAny` may return any element and is quicker in parallel. `anyMatch` returns a boolean and stops at the first match; on an empty stream it is false, while `allMatch` is true.

### `reduce` vs `collect`?

`reduce` combines immutable values into one (a sum). `collect` fills a mutable container such as a list or map.

### When should you use a parallel stream?

Large data, CPU-heavy work without shared state, and a source that splits well (array or ArrayList). Not for I/O: all parallel streams share the common ForkJoinPool. For the question "sum 1 million Integers in a LinkedList": use **sequential**, because a LinkedList splits badly. Measure before claiming a gain.

### `Optional.of` vs `ofNullable`?

`of(null)` throws `NullPointerException` at once; `ofNullable(null)` gives an empty Optional. Use Optional as a return type, not for fields or parameters.

!!! warning "Trap"

    `orElse(x())` always calls `x()`; `orElseGet(() -> x())` calls it only when empty.

### `Collectors.toList()` vs `toSet()` vs `Stream.toList()`?

`toList()` keeps encounter order; `toSet()` removes duplicates and promises no order (use `toCollection(LinkedHashSet::new)`). `Stream.toList()` (Java 16) is unmodifiable, while `Collectors.toList()` currently returns an ArrayList but does not promise to.

### What happens with duplicate keys in `toMap`?

`IllegalStateException`, unless you pass a merge function: `toMap(k, v, (a, b) -> a)`. A null *value* throws `NullPointerException`.

### How do you handle exceptions in a stream?

Lambdas in the standard interfaces cannot throw checked exceptions. Move the code to a method that wraps them, or map each element to a success/failure result so that one bad record does not stop the rest.

### Do streams improve performance?

Not by themselves. The gain is clarity, plus laziness and short-circuiting. A plain loop is often as fast or faster on small data.

## Patterns to know by heart

```java
// Highest salary by department
Map<String, Double> max = emps.stream().collect(
    groupingBy(Employee::dept, collectingAndThen(
        mapping(Employee::salary, maxBy(naturalOrder())), Optional::get)));

// Names by department, salary above 30k
Map<String, List<String>> names = emps.stream()
    .filter(e -> e.salary() > 30_000)
    .collect(groupingBy(Employee::dept, mapping(Employee::name, toList())));

// Frequency count
Map<Character, Long> freq = s.chars().mapToObj(c -> (char) c)
    .collect(groupingBy(identity(), counting()));

// Duplicates
Set<Integer> seen = new HashSet<>();
Set<Integer> dup = list.stream().filter(n -> !seen.add(n)).collect(toSet());   // sequential streams only

// Comma-separated names
String csv = customers.stream().map(Customer::name).collect(joining(", "));

// Index of a name in a list
int i = IntStream.range(0, list.size()).filter(n -> "krishna".equals(list.get(n))).findFirst().orElse(-1);
```

## More questions

### Can a functional interface extend another interface?

Yes, if there is still exactly one abstract method in total. Some study notes say the parent may not have an abstract method: wrong. A child that adds none of its own is fine; two different ones do not compile.

### `orElse` vs `orElseGet`?

`orElse(load())` calls `load()` even when a value is present. `orElseGet(() -> load())` calls it only when needed.

### What does `count()` return?

A `long`. The `int count = ...count()` example in older notes does not compile.

!!! warning "Trap"

    Since Java 9, `count()` may skip `peek` and `map` when it already knows the size. Use `peek` only for debugging.

### Stateless vs stateful operations?

`map` and `filter` look at one element at a time. `sorted`, `distinct` and `limit` need to remember others, so they cost more, above all in parallel.

### Types of method reference?

Static `Integer::parseInt`, on one object `System.out::println`, on any object of a type `String::length`, constructor `ArrayList::new`. There are no brackets or arguments: `Integer::parseInt(str)` in older notes does not compile.

### Which date class should you use?

`Instant` for a moment (store this), `LocalDate` for a birthday, `ZonedDateTime` for a meeting, `Duration` for hours, `Period` for days and months. All are immutable, so keep the result: `date = date.plusDays(1)`. January 31 plus one month gives February 28 (or 29).

### What about Nashorn and `jjs`?

Removed in Java 15.

## Lambdas and built-in interfaces

### What did Java 8 add?

Lambdas, streams, default and static interface methods, method references, `Optional`, the `java.time` package, `CompletableFuture`, and Metaspace in place of PermGen.

### What is the syntax of a lambda?

`(a, b) -> a + b`, or a block with `return`. Types are optional. One parameter needs no brackets: `x -> x * 2`.

### Which built-in functional interfaces should you know?

| Interface | Method | Shape |
|---|---|---|
| `Predicate<T>` | `test` | T to boolean |
| `Function<T, R>` | `apply` | T to R |
| `Consumer<T>` | `accept` | T to nothing |
| `Supplier<T>` | `get` | nothing to T |
| `UnaryOperator<T>` | `apply` | T to T |
| `BinaryOperator<T>` | `apply` | two T to T |

The `Bi…` versions take two arguments. `IntPredicate`, `ToIntFunction` and others avoid boxing.

### How do you combine functions?

`p1.and(p2)`, `p1.or(p2)`, `p1.negate()`, `f.andThen(g)` (first f) and `f.compose(g)` (first g).

### What are static methods in interfaces for?

Helpers that belong to the interface, such as `Comparator.comparing`. They are called on the interface name and are not inherited by classes.

### Stream vs collection?

A collection stores data. A stream processes it: it holds nothing, is lazy, and can be used once. A second terminal operation throws `IllegalStateException`.

### How do you create a stream?

`list.stream()`, `Stream.of(…)`, `Arrays.stream(array)`, `IntStream.range(0, 10)`, `Files.lines(path)`, `Stream.iterate(1, x -> x < 100, x -> x * 2)`.

### Why use `IntStream` instead of `Stream<Integer>`?

No boxing, and it has `sum`, `average` and `summaryStatistics`.

### `groupingBy` vs `partitioningBy`?

`groupingBy` makes one group per key. `partitioningBy` always gives two, true and false, even when one is empty. Both take a second collector, such as `counting()`.

### What do `takeWhile`, `dropWhile` and `mapMulti` do?

`takeWhile` stops at the first item that fails, while `filter` checks them all. `dropWhile` skips until then (both Java 9). `mapMulti` (Java 16) is a `flatMap` without a stream for each item.

### What are gatherers?

Custom intermediate operations (`Stream.gather`, Java 24), for example `Gatherers.windowFixed(3)` to work in groups of three.

### When should you not use `Optional`?

As a field, a method parameter, or inside a collection. It is meant for return values. Do not call `get()` without a check; use `orElseThrow()`, `map` or `ifPresent`.

### How do you convert between `Date` and `java.time`?

`date.toInstant()` and `Date.from(instant)`. Use `DateTimeFormatter` rather than `SimpleDateFormat`, which is not thread-safe.

### Can you replace every loop with a stream?

You can, but should not. A plain loop is clearer when you need an index, change several variables, or must stop early with complex rules.

### Sum a LinkedList of a million numbers: sequential or parallel?

Sequential: `list.stream().mapToLong(Integer::longValue).sum()`. A linked list splits badly, because finding the middle means walking through it, and each addition is tiny. An array or ArrayList splits well. Measure before you go parallel.
