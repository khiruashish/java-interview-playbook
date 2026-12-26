# Core Java

Each answer is what you would say in about 30 seconds. **Trap** marks the usual follow-up or mistake.

## OOP and classes

### What are the four OOP principles?

Encapsulation (hide state behind methods), inheritance (reuse through is-a), polymorphism (one interface, many behaviours) and abstraction (expose what, hide how). Give an example from your project for each.

### Overloading vs overriding?

Overloading: same name, different parameters, chosen at compile time. Overriding: same signature in a subclass, chosen at run time by the object's real type.

!!! warning "Trap"

    Static, private and final methods cannot be overridden. A static method with the same signature *hides* the parent's. `main` can be overloaded, but the JVM starts only the standard entry point.

### Abstract class vs interface, now that interfaces have default methods?

Use an interface for a capability that unrelated classes share; a class can implement many. Use an abstract class for shared *state*, constructors or non-public members. Interfaces still cannot hold instance fields.

### Two interfaces have the same default method. What happens?

A compile error, unless the class overrides it. Inside the override, pick one with `InterfaceA.super.method()`. If a superclass already defines the method, the class wins and there is no error. If a default method declares a checked exception, callers must handle it, but your override may drop it.

### Composition vs aggregation vs inheritance?

Composition: the part dies with the whole (Order and OrderLine). Aggregation: the part lives on (Team and Player). Prefer composition over inheritance, because it avoids being tied to a parent's internals.

### SOLID in one line each?

- **S**: one reason to change.
- **O**: add behaviour without editing existing code (a new `PaymentMethod` class, not another `if`).
- **L**: a subtype must work wherever the parent does (Square extending Rectangle breaks this).
- **I**: several small interfaces, not one large one.
- **D**: depend on abstractions. Spring's DI supports this.

### How do you make a class immutable?

Final class, private final fields, no setters, copy mutable inputs in the constructor, and never return the internal mutable object. A `record` gives you most of this, but it does **not** copy a mutable `List` for you.

### How do you write a singleton?

An enum (safe against reflection and serialization) or the static holder idiom (lazy, no locking). Double-checked locking also works, but only if the field is `volatile`. A Spring singleton is one per *container*, not one per JVM.

### Ways to create an object?

`new`, `Constructor.newInstance()`, `clone()`, deserialization, and factory methods (which use one of the others).

!!! warning "Trap"

    `Class.newInstance()` has been deprecated since Java 9. Use `getDeclaredConstructor().newInstance()`.

### Shallow vs deep copy?

Shallow copies the references, so both objects share the nested ones. Deep copies the nested objects too. In new code prefer a copy constructor to `clone()`.

### In what order do static blocks, instance blocks and constructors run?

Static once when the class is initialised, then instance block and constructor for *each* object. For two objects: `static, instance, ctor, instance, ctor`.

## Strings and equality

### Why is String immutable?

Safe sharing in the string pool, thread safety, a cacheable hash code for map keys, and security, since a checked file path or URL cannot change afterwards.

### `==` vs `equals()`?

`==` compares references (or primitive values); `equals()` compares content if the class overrides it. `"abc" == "abc"` is true because both literals come from the pool; `new String("abc") == "abc"` is false.
**Trap 1:** `StringBuffer` and `StringBuilder` do not override `equals`, so two with the same text are not equal.
**Trap 2:** `"e1 == e2 " + e1 == e2` prints only `false`, because `+` runs before `==`.

### String vs StringBuilder vs StringBuffer?

String is immutable. StringBuilder is mutable and unsynchronised: the default choice for building text in a loop. StringBuffer is the synchronised, rarely needed version.

### The equals/hashCode contract?

Equal objects must have equal hash codes; the reverse is not required. Break it, and a `HashMap` can fail to find a key that is there. Never change a field used in `hashCode` while the object is a map key.

## Exceptions

### Checked vs unchecked?

Checked (`IOException`, `SQLException`) must be caught or declared: for conditions a caller can recover from. Unchecked (`RuntimeException` subclasses) usually signal a bug. `Error` (such as `OutOfMemoryError`) is not normally caught.

### ClassNotFoundException vs NoClassDefFoundError?

`ClassNotFoundException` is a checked exception from loading by name (`Class.forName`). `NoClassDefFoundError` is an Error: the class was there at compile time but is missing at run time, or its static initialiser failed earlier.

### What does try-with-resources add?

It closes every `AutoCloseable` in reverse order, even on an exception, and keeps close-time errors as *suppressed* exceptions rather than hiding the original.

!!! warning "Trap"

    A `return` inside `finally` swallows the exception.

## Memory and JVM

### JDK, JRE, JVM?

The JVM runs bytecode. The JRE is the JVM plus core libraries. The JDK adds tools such as `javac`. Since Java 11 Oracle ships no separate JRE; you can build a small runtime with `jlink`.

### Heap vs stack?

The heap holds objects, is shared by all threads and is garbage collected. Each thread has its own stack of method frames with local variables and references. `StackOverflowError` means recursion too deep; `OutOfMemoryError: Java heap space` means too many live objects.

### What changed in memory with Java 8?

PermGen was removed. Class metadata moved to Metaspace, in native memory, which grows unless you cap it with `-XX:MaxMetaspaceSize`.

### How does garbage collection work?

Objects unreachable from GC roots are reclaimed. Most die young, so collectors clean the young generation often and the old one rarely. G1 has been the default on server-class machines since Java 9. Parallel favours throughput; ZGC targets very short pauses on large heaps. Java 8 did not introduce a new collector.

### How do you find a memory leak?

Watch whether heap use *after* GC keeps rising. Take a heap dump (`jcmd <pid> GC.heap_dump file.hprof`, or `-XX:+HeapDumpOnOutOfMemoryError`), open it in Eclipse MAT and follow the dominator tree to the GC root. Usual causes: static collections, caches without a limit, `ThreadLocal`s left in thread pools, unclosed resources, listeners never removed.

### What are the class loaders?

Bootstrap (core classes), Platform (called Extension before Java 9) and Application (your classpath). Each asks its parent first, so nobody can replace `java.lang.String`.

### `transient` vs `volatile`?

Unrelated. `transient` leaves a field out of serialization. `volatile` makes writes visible to other threads.

### Why keep a password in `char[]`, not String?

You can overwrite a `char[]` after use; a String stays in memory until GC. It narrows the exposure rather than removing it.

## Java versions

| Version | Worth knowing |
|---|---|
| 8 | Lambdas, streams, `Optional`, `java.time`, default methods |
| 11 (LTS) | `var` (since 10), `HttpClient`, `String.isBlank/strip/lines`, single-file `java App.java` |
| 17 (LTS) | Records, sealed classes, text blocks, switch expressions, pattern matching for `instanceof` |
| 21 (LTS) | Virtual threads, pattern matching for `switch`, record patterns, sequenced collections |
| 25 (LTS) | Scoped values, compact source files, flexible constructor bodies |

### What are virtual threads for?

Many concurrent *blocking* tasks, such as one thread per request. They are cheap, so do not pool them. They do not speed up CPU-bound work. In Java 21 to 23, blocking inside `synchronized` could pin the carrier thread; Java 24 fixed most of that.

## Small traps

Each result below was run on Java 25.

### What does `char c = 'a'; c += 1;` do, compared with `c = c + 1`?

`c += 1` gives `'b'`, because compound assignment casts for you. `c = c + 1` does not compile: `c + 1` is an int.

### `Integer a = 127, b = 127; a == b`? And with 128?

True, then false. Integer objects from -128 to 127 are cached. Compare with `equals`.

### Why is `0.1 + 0.2` not 0.3?

Binary floating point gives `0.30000000000000004`. Use `BigDecimal` for money, built from a String.

!!! warning "Trap"

    `new BigDecimal("2.0").equals(new BigDecimal("2.00"))` is false. Use `compareTo`.

### What is `Integer.MAX_VALUE + 1`?

`-2147483648`: overflow is silent. `Math.addExact` throws instead.

### `try { return 1; } finally { return 2; }`?

Returns 2, and would also hide an exception. Never return from `finally`. Older notes say `finally` always runs; `System.exit()` or a JVM crash prevents it.

### `>>` vs `>>>`?

`>>` keeps the sign; `>>>` fills with zeros. `-1 >>> 22` is 1023.
