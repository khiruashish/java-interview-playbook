# Java language basics

The questions that open many interviews, and most written tests. Results marked *(tested)* are checks in [LanguageExamples.java](../practice/language-examples.md).

## Types and literals

### What are the primitive types?

`byte` (8 bits), `short` (16), `int` (32), `long` (64), `float` (32), `double` (64), `char` (16, unsigned) and `boolean`. Everything else is a reference type. Fields get default values (0, false, null); local variables do not, and using one before you set it is a compile error.

### Is Java purely object-oriented?

No, because primitives are not objects, and static members belong to no object. Wrapper classes such as `Integer` let you use primitives where an object is needed.

### What is the range of `byte`, `short` and `char`?

`byte` is -128 to 127, `short` is -32,768 to 32,767, and `char` is 0 to 65,535. One `char` is a UTF-16 unit, so an emoji takes two: `"😀".length()` is 2 *(tested)*.

### How do you write binary, octal and hexadecimal numbers?

`0b1010`, `012` and `0xA` are all 10. Underscores are allowed between digits: `1_000_000`.

!!! warning "Trap"

    A leading zero means octal, so `010` is 8, not 10 *(tested)*.

### Widening vs narrowing conversion?

Widening (`int` to `long`) is automatic. Narrowing needs a cast and can lose data: `(byte) 130` is -126 *(tested)*. Casting a decimal to `int` cuts off the fraction; use `Math.round` to round.

### What is numeric promotion?

In arithmetic, `byte`, `short` and `char` become `int` first. That is why `byte c = a + b;` does not compile. If one side is `long` or `double`, the other is converted to it.

### What do integer and floating-point division by zero do?

`1 / 0` throws `ArithmeticException`. `1.0 / 0` gives `Infinity`, and `0.0 / 0` gives `NaN` *(tested)*.

!!! warning "Trap"

    `NaN == NaN` is false. Use `Double.isNaN`.

### What does `-7 % 3` give?

`-1`: the result takes the sign of the left side. For a result that is never negative, use `Math.floorMod(-7, 3)`, which gives 2 *(both tested)*.

### What is autoboxing, and where does it hurt?

Java converts between `int` and `Integer` for you. Unboxing `null` throws `NullPointerException`, and boxing in a tight loop creates many objects.

### What are `var` and its limits?

`var` lets the compiler infer the type of a local variable (Java 10). It is still a fixed type. It does not work for fields, method parameters, or a variable without an initial value.

### Are `null`, `true`, `false`, `goto` and `sizeof` keywords?

`true`, `false` and `null` are literals, though you cannot use them as names. `goto` and `const` are reserved but unused. `sizeof` is nothing in Java.

## Operators and flow

### `&` vs `&&`?

`&&` stops when the left side is false; `&` always evaluates both. On integers, `&` works bit by bit. Use `&&` for a null check: `s != null && s.isEmpty()`.

### `i++` vs `++i`?

Both add one. `i++` returns the old value, `++i` the new one.

!!! warning "Trap"

    `i = i++` leaves `i` unchanged *(tested)*: the old value is written back.

### `break` vs `continue`, and what is a label for?

`break` leaves the loop; `continue` goes to the next round. A label lets either act on an outer loop: `continue outer;`. If you need labels often, move the loop into a method.

### What can you `switch` on?

`byte`, `short`, `char`, `int`, their wrappers, `String`, enums, and since Java 21 any type with patterns. The arrow form does not fall through and can return a value.

!!! warning "Trap"

    A `switch` on `null` throws `NullPointerException` unless you write `case null`.

### `while` vs `do-while`?

`do-while` runs the body at least once, because it tests at the end.

### How do bitwise operators help in practice?

Flags stored in one number, permissions, and fast checks. `(n & 1) == 0` tests for even, `n & (n - 1)` is 0 for a power of two, and `x ^ x` is 0, which finds the one unpaired number in a list.

### How are negative numbers stored?

In two's complement: flip the bits of the positive number and add one. That is why `~5` is -6 *(tested)*.

## Classes and members

### What access levels are there?

| Modifier | Same class | Same package | Subclass elsewhere | Everywhere |
|---|---|---|---|---|
| `private` | Yes | No | No | No |
| none (package) | Yes | Yes | No | No |
| `protected` | Yes | Yes | Yes | No |
| `public` | Yes | Yes | Yes | Yes |

A top-level class can only be public or package-private.

### What does `final` mean?

A `final` variable is assigned once, a `final` method cannot be overridden, and a `final` class cannot be extended.

!!! warning "Trap"

    A `final` reference still points to an object that can change: `final List` can be added to.

### What does `static` mean?

It belongs to the class, not to an object, so there is one copy. A static method has no `this` and cannot use instance fields directly.

### Can you override a static, private or final method?

No. A static method with the same signature in the subclass **hides** the parent's; which one runs depends on the variable's type, not the object *(tested)*. Private methods are invisible to the subclass, and final ones give a compile error.

### What are the rules for overriding?

Same name and parameters, the same return type or a subtype, access that is the same or wider, and no new or broader checked exceptions. Add `@Override`, so the compiler tells you about mistakes.

### Are fields polymorphic?

No. `parent.name` uses the variable's declared type, even if the object is a child *(tested)*. Only instance methods are chosen at run time.

### Which overload is chosen for `null`?

The most specific one: with `f(Object)` and `f(String)`, `f(null)` calls the String version *(tested)*. If two are equally specific, such as `String` and `Integer`, it does not compile.

### In what order does Java match an overload?

Exact or widening first, then boxing, then varargs. So `f(5)` picks `f(long)` over `f(Integer)` *(tested)*.

### When does the compiler add a constructor?

Only when you write none. It takes no arguments and has the same access as the class. As soon as you add one with arguments, the free one is gone.

### How do `this()` and `super()` work?

`this()` calls another constructor of the same class; `super()` calls the parent's. If you write neither, Java adds `super()`. Constructors are not inherited. Before Java 25 the call had to be the first statement; now other statements may come first if they do not use the new object.

### Can a constructor call an overridable method?

It can, but do not. The subclass version runs before the subclass fields are set, so it sees default values *(tested)*.

### Why have a private constructor?

For utility classes, singletons and static factory methods. A factory method has a name, can return a cached object, and can return a subtype: `List.of()`, `Optional.empty()`.

### What are varargs?

`void log(String... lines)` accepts any number of arguments and receives an array. It must be the last parameter, and there can be only one.

### Is Java pass by value or pass by reference?

Always by value. For objects, the value is the reference. So a method can change the object you passed, but it cannot make your variable point to another one *(tested)*.

### What methods does `Object` have?

`equals`, `hashCode`, `toString`, `getClass`, `clone`, `wait`, `notify`, `notifyAll`, and `finalize`, which is deprecated for removal.

### `instanceof` vs `isInstance`?

`instanceof` needs the class name in the code; `Class.isInstance(obj)` takes it at run time. Both return false for null. Since Java 16 you can write `if (o instanceof String s)` and use `s` directly.

### `instanceof` vs `getClass()` in `equals`?

`instanceof` accepts subclasses; `getClass()` needs exactly the same class. `getClass()` is stricter and keeps `equals` symmetrical, but it breaks with Hibernate proxies.

### What is a marker interface?

An empty interface that marks a class, such as `Serializable`, `Cloneable` or `RandomAccess`. Annotations do most of this work today, but an interface can still be used as a type.

### Can an interface have fields and private methods?

Fields are always `public static final`. Interfaces can have default and static methods since Java 8, and private ones since Java 9.

### Can an abstract class have a constructor? Can it be final?

It can have a constructor, which subclasses call through `super()`. It cannot be `final`, because it exists to be extended.

### Why does Java not allow a class to extend two classes?

If both had the same method, it would be unclear which to use: the "diamond problem". A class can implement many interfaces, and it must resolve any clash of default methods itself.

## Nested classes and enums

### What kinds of nested class are there?

| Kind | Needs an outer object | Typical use |
|---|---|---|
| Static nested | No | Builder, node of a list |
| Inner (member) | Yes | Iterator over the outer object |
| Local | Yes, in an instance method | Helper inside one method |
| Anonymous | Yes, in an instance method | One-off implementation; often a lambda now |

!!! warning "Trap"

    An inner class keeps its outer object in memory. Make it `static` unless it needs the outer object.

### Lambda vs anonymous class?

A lambda works only for an interface with one abstract method, and `this` means the surrounding object. In an anonymous class, `this` is the anonymous object.

### What can an enum do?

It has a fixed set of instances, and can have fields, a private constructor, methods and interfaces. Compare with `==`. `EnumMap` and `EnumSet` are the fast collections for enums.

!!! warning "Trap"

    Do not store `ordinal()` in a database. Adding a value in the middle changes the numbers.

### What is a record?

A short, immutable data class (Java 16). Java writes the constructor, accessors, `equals`, `hashCode` and `toString`. You can check values in a compact constructor. Its fields cannot be reassigned, but a list inside it can still change, so copy it with `List.copyOf`.

### What is a sealed class?

One that names the classes allowed to extend it (Java 17). With pattern matching in `switch`, the compiler can check that you handled every case.

## Exceptions

### `throw` vs `throws`?

`throw` raises an exception. `throws` in a method signature warns callers that they may get one.

### `Error` vs `Exception`?

An `Error`, such as `OutOfMemoryError`, is a problem you normally cannot fix, so do not catch it. An `Exception` is something a program may handle.

### Which runtime exceptions do you see most?

`NullPointerException`, `IllegalArgumentException`, `IllegalStateException`, `IndexOutOfBoundsException`, `ClassCastException`, `NumberFormatException` and `ConcurrentModificationException`.

### In what order do you write catch blocks?

Specific first, general last; the other way round does not compile. `catch (IOException | SQLException e)` handles several at once.

### How do you write a custom exception?

Extend `RuntimeException`, or `Exception` if callers must handle it. Pass the original exception as the cause, or you lose its stack trace.

```java
class OrderNotFoundException extends RuntimeException {
    OrderNotFoundException(long id, Throwable cause) { super("No order " + id, cause); }
}
```

### Good habits with exceptions?

Catch only what you can handle. Log or rethrow, not both. Never leave a catch block empty. Do not use exceptions for normal flow.

### `final`, `finally` and `finalize`?

`final` prevents change, `finally` runs after try and catch, and `finalize` was a clean-up hook before garbage collection. `finalize` is deprecated for removal: use try-with-resources.

## Generics

### Why use generics?

The compiler checks types, and you need no casts. `List<String>` rejects an Integer when you compile, not when a customer uses it.

### What is type erasure?

Generic types exist only for the compiler. At run time `List<String>` and `List<Integer>` are the same class *(tested)*, so you cannot write `new T()` or `x instanceof List<String>` on an `Object`.

### Is `List<Dog>` a `List<Animal>`?

No. If it were, you could add a Cat to a list of Dogs. Arrays do allow it, and fail at run time with `ArrayStoreException` *(tested)*.

### `? extends T` vs `? super T`?

`List<? extends Animal>`: you can read Animals, but not add. `List<? super Dog>`: you can add Dogs, but you read only Objects. Remember **PECS**: producer extends, consumer super.

### `List<?>` vs `List<Object>` vs `List`?

`List<?>` is a list of some unknown type, so you can only read from it. `List<Object>` holds anything, but a `List<String>` is not one. Plain `List` turns the checks off; avoid it.

## Input, output and serialization

### Byte stream vs character stream?

`InputStream` and `OutputStream` handle bytes, such as images. `Reader` and `Writer` handle text and need a character set. Since Java 18 the default is UTF-8 everywhere.

### How do you read a file today?

`Files.readString(path)` for a small one, `Files.lines(path)` in try-with-resources for a large one. The `lines` stream reads as it goes, so the file need not fit in memory.

### `File` vs `Path`?

`Path` with `Files` (Java 7) is the modern choice: clear exceptions, attributes, links and directory watching. `File` methods often just return false.

### What is serialization?

Turning an object into bytes to store or send it. The class implements `Serializable`, and so must everything it refers to, or you get `NotSerializableException` *(tested)*. Parent classes that are not serializable need a no-args constructor.

### Which fields are not serialized?

`static` and `transient` ones. After reading, a transient field has its default value *(tested)*.

### What is `serialVersionUID`?

A version number for the class. If the number in the data differs from the class, you get `InvalidClassException`. Declare it yourself; otherwise it is calculated, and a small edit can change it.

### `Serializable` vs `Externalizable`?

`Serializable` works by itself, and you can adjust it with private `writeObject` and `readObject` methods. With `Externalizable` you write every field yourself, and it needs a public no-args constructor.

### Should you use Java serialization?

Avoid it for new work. Reading untrusted data can run harmful code. Use JSON, Avro or Protocol Buffers.

## Around the language

### Why is Java platform-independent?

The compiler produces bytecode, and each platform's JVM runs it. The JVM itself is platform-dependent. The JIT compiler turns code that runs often into machine code.

### Java vs C++?

Java has no pointer arithmetic, no destructors and no multiple class inheritance. Memory is freed by the garbage collector. C++ compiles to machine code for one platform and gives more control.

### What is reflection?

Inspecting and calling classes, methods and fields at run time. Spring, Hibernate and JUnit rely on it. It is slower, skips compile-time checks, and since Java 17 cannot open JDK internals by default.

### What are annotations?

Data about code, read by the compiler, tools or frameworks. `@Retention` says how long it is kept (`SOURCE`, `CLASS`, `RUNTIME`) and `@Target` says where it may be used. Without RUNTIME retention, reflection cannot see it.

### What is JNI?

The way Java calls native code such as C. Since Java 22 the Foreign Function and Memory API is a safer choice.

### Does garbage collection prevent `OutOfMemoryError`?

No. It frees only objects nothing can reach. Objects held in a static list stay for ever. `System.gc()` is only a request.

### Strong, soft, weak and phantom references?

Strong is the normal kind. A soft reference is cleared when memory is short, a weak one at the next collection, and a phantom one is used for clean-up after an object is gone. `WeakHashMap` drops entries whose keys are no longer used.

### Why must `main` be `public static void`?

The JVM calls it without creating an object. Java 25 relaxed this: `void main()` in a small source file also works.

### How would you validate a user name with a regular expression?

`"^[a-z][a-z0-9_]{2,14}$"`: starts with a letter, 3 to 15 characters in all. `*` means none or more, `+` one or more, `?` none or one. If you use a pattern often, keep a compiled `Pattern` in a constant.

### Which Unix commands does a Java developer use most?

`grep -rn text .`, `tail -f app.log`, `ps -ef | grep java`, `df -h` (free disk), `du -sh * | sort -h` (largest folders), `lsof -i :8080` (who uses the port), `curl -v`.

## Asked in real interviews

### Can you overload `main`?

Yes, but the JVM starts only the standard one. The others are normal methods.

### Can anything run before `main`?

Yes: the static blocks and static fields of the class that holds it.

### Is an array a primitive or an object?

An object, even `int[]`. It has a `length` field and inherits from `Object`.

### Can you have `try` without `catch`?

Yes, with `finally` or with resources. `try` alone does not compile.

### Can you change what a `final StringBuilder` holds?

Yes, you can `append` to it. You cannot make the variable point to another StringBuilder.

### How can someone break a singleton, and how do you stop it?

Through reflection, deserialization or `clone()`. An enum singleton resists all three. Otherwise, throw an exception in the constructor if an instance exists, add `readResolve()`, and do not implement `Cloneable`.

### Is `+` slow for joining strings?

Not in a single line: the compiler makes it efficient. In a loop it creates a new String each time, so use a `StringBuilder` there.

### Which tools do you use to analyse memory and speed?

Java Flight Recorder with JDK Mission Control (low cost, fine in production), VisualVM, JProfiler, and Eclipse MAT for heap dumps. Products such as Dynatrace and AppDynamics watch the whole system.

### What are RMI, CORBA and applets?

Old ways to call remote objects and run Java in a browser. Know that they existed: REST, gRPC and messaging replaced the first two, and browsers no longer run applets.
