### What are the primitive types?
```java
class Box { int count; boolean open; String label; }
Box b = new Box();
System.out.println(b.count + " " + b.open + " " + b.label); // prints 0 false null
System.out.println(Integer.MAX_VALUE + 1);                  // prints -2147483648
System.out.println(0.1 + 0.2);                              // prints 0.30000000000000004
```
The fields were never set, so they hold their defaults. The second line shows overflow: an `int` wraps around silently, and `Math.addExact` throws instead. The third shows why money belongs in `BigDecimal` or in whole cents, not in `double`.

### Is Java purely object-oriented?
```java
int n = 5;                    // no methods, cannot be null
Integer boxed = n;            // an object
System.out.println(boxed.compareTo(7));  // prints -1
List<Integer> list = List.of(1, 2);      // List<int> would not compile
System.out.println(list.size());         // prints 2
```
In a pure object language, such as Smalltalk, even `5` is an object. Java kept primitives for speed: an `int[]` is one block of numbers, while an `Integer[]` is a block of references to separate objects.

### What is the range of `byte`, `short` and `char`?
```java
System.out.println(Byte.MIN_VALUE + " to " + Byte.MAX_VALUE); // prints -128 to 127
System.out.println((int) Character.MAX_VALUE);                // prints 65535
System.out.println((char) ('a' + 1));                         // prints b
```
With n bits, a signed type runs from -2^(n-1) to 2^(n-1) - 1. There is one more negative value because zero takes a place on the positive side. `char` has no sign, so it starts at 0.

### How do you write binary, octal and hexadecimal numbers?
```java
System.out.println(0b1010 + " " + 012 + " " + 0xA);  // prints 10 10 10
System.out.println(Integer.toBinaryString(10));      // prints 1010
System.out.println(Integer.parseInt("ff", 16));      // prints 255
```
The prefix only changes how you write the number; the stored value is the same. Use `parseInt(text, radix)` to read other bases and `toBinaryString` or `toHexString` to print them.

### Widening vs narrowing conversion?
```java
int big = 130;
long wide = big;                       // automatic
byte small = (byte) big;               // cast required
System.out.println(wide + " " + small);              // prints 130 -126
System.out.println((int) 9.99 + " " + Math.round(9.99)); // prints 9 10
long exact = 9_007_199_254_740_993L;
System.out.println((long) (double) exact);           // prints 9007199254740992
```
A cast to `byte` keeps only the last 8 bits, and 130 - 256 is -126. The last line is a good follow-up: `long` to `double` is automatic, yet very large values lose precision, because a `double` holds only about 15 to 17 digits. `Math.toIntExact` throws instead of cutting silently.

### What is numeric promotion?
```java
byte a = 10, b = 20;
// byte c = a + b;           does not compile: a + b is an int
byte c = (byte) (a + b);
a += 5;                      // compiles: += contains a hidden cast
System.out.println(c + " " + a);      // prints 30 15
System.out.println('a' + 1);          // prints 98
System.out.println(1 / 2 * 2.0);      // prints 0.0
```
The last line catches many people. `1 / 2` is worked out first, as integers, and gives 0. Write `1 / 2.0` to get 0.5.

### What do integer and floating-point division by zero do?
```java
System.out.println(1.0 / 0);              // prints Infinity
System.out.println(0.0 / 0);              // prints NaN
System.out.println(Double.isNaN(0.0 / 0)); // prints true
try { System.out.println(1 / 0); }
catch (ArithmeticException e) { System.out.println(e.getMessage()); } // prints / by zero
```
Integers have no way to represent infinity, so Java must throw. Floating-point numbers follow the IEEE 754 standard, which has special values. The danger is that `NaN` spreads quietly through a calculation, so check the divisor first.

### What does `-7 % 3` give?
```java
System.out.println(-7 % 3);               // prints -1
System.out.println(Math.floorMod(-7, 3)); // prints 2
System.out.println(-3 % 2 == 1);          // prints false
```
Division cuts towards zero, so `-7 / 3` is -2, and -7 - (-2 × 3) is -1. Two real bugs come from this: testing for odd with `n % 2 == 1` fails for negative numbers (use `!= 0`), and `hash % buckets` can give a negative index (use `floorMod`).

### What is autoboxing, and where does it hurt?
```java
Integer a = 127, b = 127, c = 128, d = 128;
System.out.println(a == b);        // prints true
System.out.println(c == d);        // prints false
System.out.println(c.equals(d));   // prints true
Map<String, Integer> stock = new HashMap<>();
try { int n = stock.get("pen"); }
catch (NullPointerException e) { System.out.println("no stock entry"); } // prints no stock entry
```
`Integer.valueOf` keeps -128 to 127 in a cache, so `==` seems to work for small numbers and then fails in production. Always use `equals`. In the map, `get` returned null, and turning null into an `int` throws; `getOrDefault("pen", 0)` avoids it.

### What are `var` and its limits?
```java
var names = new ArrayList<String>();   // type is ArrayList<String>
names.add("Asha");
for (var n : names) System.out.println(n.toUpperCase()); // prints ASHA
// names = "text";     does not compile: the type is fixed
// var x;              does not compile: no value to infer from
// var y = null;       does not compile: null has no type
```
This is not dynamic typing: the compiler decides once. Use `var` when the right side makes the type obvious. Avoid it for something like `var result = service.process()`, where the reader cannot tell.

### Are `null`, `true`, `false`, `goto` and `sizeof` keywords?
```java
// int goto = 1;    does not compile: reserved
// int true = 1;    does not compile: a literal
int record = 1, var = 2, sizeof = 3;   // all fine
System.out.println(record + var + sizeof); // prints 6
```
`record`, `var`, `sealed` and `yield` are contextual keywords: special only in certain places. New ones are made this way so that old code using them as variable names still compiles.

### `&` vs `&&`?
```java
String s = null;
System.out.println(s != null && s.isEmpty()); // prints false
try { System.out.println(s != null & s.isEmpty()); }
catch (NullPointerException e) { System.out.println("& looked at both sides"); } // prints & looked at both sides
System.out.println(6 & 3);                    // prints 2
```
With `&&` the right side was never run, so null did no harm. In the last line 110 AND 011 gives 010, which is 2. The same difference exists between `||` and `|`.

### `i++` vs `++i`?
```java
int i = 5;
System.out.println(i++ + " " + i);   // prints 5 6
System.out.println(++i + " " + i);   // prints 7 7
i = i++;
System.out.println(i);               // prints 7
```
In `i = i++`, Java remembers the old value 7, raises `i` to 8, then stores the remembered 7. As a statement on its own, or in a `for` loop, both forms do the same and are equally fast. Neither is atomic, so two threads can lose an update.

### `break` vs `continue`, and what is a label for?
```java
int[][] grid = {{1, 2}, {3, -1}, {5, 6}};
int sum = 0;
search:
for (int[] row : grid) {
    for (int n : row) {
        if (n < 0) break search;   // leaves both loops
        sum += n;
    }
}
System.out.println(sum); // prints 6
```
A plain `break` would leave only the inner loop, and the 5 and 6 would be added too, giving 17. A method with `return` is usually easier to read than a label.

### What can you `switch` on?
```java
sealed interface Shape permits Circle, Square {}
record Circle(double r) implements Shape {}
record Square(double side) implements Shape {}

static String describe(Object o) {
    return switch (o) {
        case null -> "nothing";
        case Integer n when n > 100 -> "big number";
        case Integer n -> "number " + n;
        case Circle(double r) -> "circle " + r;
        default -> "something else";
    };
}
void main() {
    System.out.println(describe(500));           // prints big number
    System.out.println(describe(new Circle(2))); // prints circle 2.0
    System.out.println(describe(null));          // prints nothing
}
```
`when` adds a condition, and `Circle(double r)` takes the record apart. Order matters: the narrower `Integer` case must come first, or the code does not compile. Use `default` with `Object`; with a sealed type you can leave it out, and the compiler then tells you about a missing case.

### `while` vs `do-while`?
```java
int n = 0, tries = 0;
while (n > 0) tries++;
System.out.println(tries);  // prints 0
do { tries++; } while (n > 0);
System.out.println(tries);  // prints 1
```
A typical use of `do-while` is asking for input: you must ask once before you can check the answer. Another is counting digits, because even 0 has one digit.

### How do bitwise operators help in practice?
```java
final int READ = 1, WRITE = 2, DELETE = 4;
int rights = READ | WRITE;                         // add
System.out.println((rights & WRITE) != 0);         // prints true
rights &= ~WRITE;                                  // remove
System.out.println(rights);                        // prints 1
int single = 0;
for (int x : new int[]{4, 7, 4, 9, 7}) single ^= x;
System.out.println(single);                        // prints 9
System.out.println(-8 >> 1);                       // prints -4
System.out.println(-8 >>> 28);                     // prints 15
```
In the XOR loop each pair cancels out, leaving the one without a partner. `>>` keeps the sign; `>>>` fills with zeros. For permissions in business code, an `EnumSet` is just as compact and much easier to read.

### How are negative numbers stored?
```java
System.out.println(Integer.toBinaryString(-1).length()); // prints 32
System.out.println(~5 + " " + (~5 + 1));                 // prints -6 -5
System.out.println(Math.abs(Integer.MIN_VALUE));         // prints -2147483648
```
-1 is 32 ones. Flipping all bits gives `-n - 1`, so adding 1 gives `-n`. This system needs only one adding circuit for all numbers. The last line is a trap: the smallest `int` has no positive partner, so `Math.abs` returns a negative number.

### What access levels are there?
```java
class Account {
    private long cents;                       // only this class
    protected void audit() {}                 // package and subclasses
    void internal() {}                        // this package
    public void deposit(long amount) {        // everyone
        if (amount <= 0) throw new IllegalArgumentException("amount");
        cents += amount;
    }
    public long balance() { return cents; }
}
var a = new Account(); a.deposit(500);
System.out.println(a.balance()); // prints 500
```
Because `cents` is private, the check in `deposit` cannot be bypassed. Start with `private` and open up only when needed. A detail interviewers like: `protected` also includes the whole package, so it is wider than package access, not narrower.

### What does `final` mean?
```java
final List<String> names = new ArrayList<>();
names.add("Asha");                      // allowed: the object changes
// names = new ArrayList<>();           does not compile: the variable is final
System.out.println(names);              // prints [Asha]
List<String> fixed = List.copyOf(names);
try { fixed.add("Ravi"); }
catch (UnsupportedOperationException e) { System.out.println("cannot change"); } // prints cannot change
```
`final` protects the variable; `List.copyOf` protects the contents. Final fields also have a thread-safety benefit: once the constructor finishes, every thread sees their correct values.

### What does `static` mean?
```java
class Ticket {
    static int sold = 0;     // one for the class
    final int number;        // one per object
    Ticket() { number = ++sold; }
}
var a = new Ticket(); var b = new Ticket();
System.out.println(a.number + " " + b.number + " " + Ticket.sold); // prints 1 2 2
```
Each object has its own `number`, but they share `sold`. That sharing is also the weakness: static state that changes is shared by all threads and all tests, so keep static for constants and helper methods.

### Can you override a static, private or final method?
```java
class Parent { static String s() { return "parent"; } String i() { return "parent"; } }
class Child extends Parent { static String s() { return "child"; } @Override String i() { return "child"; } }
Parent p = new Child();
System.out.println(p.i()); // prints child
System.out.println(p.s()); // prints parent
```
The instance method is chosen by the object, at run time. The static one is chosen by the variable's type, at compile time. Call static methods through the class name, `Child.s()`, so nobody is misled. Adding `@Override` to a static method gives a compile error, which proves that it is not overriding.

### What are the rules for overriding?
```java
class Repo { protected Object find(long id) throws IOException { return "row"; } }
class UserRepo extends Repo {
    @Override public String find(long id) { return "user " + id; }
}
System.out.println(new UserRepo().find(7)); // prints user 7
```
Three permitted changes in one line: wider access (`protected` to `public`), a more specific return type (`Object` to `String`), and dropping the checked exception. Each keeps old callers working. Doing the reverse would break code that holds a `Repo` variable, so the compiler refuses.

### Are fields polymorphic?
```java
class Parent { String name = "parent"; String getName() { return name; } }
class Child extends Parent { String name = "child"; @Override String getName() { return name; } }
Parent p = new Child();
System.out.println(p.name);           // prints parent
System.out.println(p.getName());      // prints child
System.out.println(((Child) p).name); // prints child
```
The object really has two fields called `name`, and the variable's type decides which one you see. This is one reason to keep fields private and use methods.

### Which overload is chosen for `null`?
```java
static String f(Object o) { return "Object"; }
static String f(String s) { return "String"; }
void main() {
    System.out.println(f(null));           // prints String
    System.out.println(f((Object) null));  // prints Object
    Object o = "text";
    System.out.println(f(o));              // prints Object
}
```
A String is also an Object, so the String version is more specific and wins. The last line shows the main point: overloads are chosen at compile time from the **variable's** type. Overriding is decided at run time from the object.

### In what order does Java match an overload?
```java
static String f(long n)    { return "long"; }
static String f(Integer n) { return "Integer"; }
static String f(int... n)  { return "varargs"; }
void main() {
    System.out.println(f(5));                  // prints long
    System.out.println(f(Integer.valueOf(5))); // prints Integer
    System.out.println(f(5, 6));               // prints varargs
}
```
Boxing and varargs came in Java 5. They were placed last so that older code would keep calling the same methods as before. A known surprise from this area: `List<Integer>.remove(1)` removes by position, while `remove(Integer.valueOf(1))` removes the value.

### When does the compiler add a constructor?
```java
static class A {}                      // gets A() for free
static class B { B(String name) {} }   // no B() any more
void main() {
    System.out.println(A.class.getDeclaredConstructors()[0].getParameterCount()); // prints 0
    System.out.println(B.class.getDeclaredConstructors()[0].getParameterCount()); // prints 1
    // new B();                 does not compile
    // class C extends B {}     does not compile: the hidden super() finds no B()
}
```
This matters in practice: JPA entities need a no-args constructor, and so do some JSON classes. When you add a constructor with arguments to an entity, add the empty one back.

### How do `this()` and `super()` work?
```java
class Base { Base() { System.out.println("Base"); } }
class Order extends Base {
    final String status;
    Order() { this("NEW"); System.out.println("Order()"); }
    Order(String status) { super(); this.status = status; System.out.println("Order(" + status + ")"); }
}
new Order();
// prints Base
// prints Order(NEW)
// prints Order()
```
Construction always starts at the top: the parent must be ready before the child adds its part. Letting the short constructor call the full one keeps the set-up in one place.

### Can a constructor call an overridable method?
```java
class Report {
    Report() { print(); }                 // risky
    void print() { System.out.println("base"); }
}
class SalesReport extends Report {
    String title = "Sales";
    @Override void print() { System.out.println("title = " + title); }
}
new SalesReport();        // prints title = null
```
The parent constructor runs before `title` gets its value, but the overriding method is already in effect. Make such methods `private` or `final`, or use a static factory that creates the object first and then calls the method.

### Why have a private constructor?
```java
static final class Temperature {
    private final double celsius;
    private Temperature(double c) { celsius = c; }
    static Temperature ofCelsius(double c)    { return new Temperature(c); }
    static Temperature ofFahrenheit(double f) { return new Temperature((f - 32) * 5 / 9); }
    double celsius() { return celsius; }
}
void main() { System.out.println(Temperature.ofFahrenheit(212).celsius()); } // prints 100.0
```
Two constructors that both take a `double` could not exist, but two named methods can, and the call explains itself. For a utility class, a private constructor stops people from writing `new StringUtils()`.

### What are varargs?
```java
static int sum(int... n) { int t = 0; for (int x : n) t += x; return t; }
void main() {
    System.out.println(sum());                   // prints 0
    System.out.println(sum(1, 2, 3));            // prints 6
    System.out.println(sum(new int[]{4, 5}));    // prints 9
}
```
Inside the method, `n` is an ordinary array, and with no arguments it is empty rather than null. If at least one value is needed, write `max(int first, int... rest)`, and the compiler enforces it.

### Is Java pass by value or pass by reference?
```java
static void change(StringBuilder sb) {
    sb.append(" world");              // changes the shared object
    sb = new StringBuilder("other");  // changes only the local copy
}
void main() {
    var text = new StringBuilder("hello");
    change(text);
    System.out.println(text);         // prints hello world
}
```
Think of the reference as an address on a piece of paper. The method gets a copy of the paper. It can go to the house and paint it, but writing a new address on its copy does not change yours. If Java passed by reference, this would print `other`.

### What methods does `Object` have?
```java
record Point(int x, int y) {}
class Plain { }
System.out.println(new Point(1, 2).equals(new Point(1, 2)));  // prints true
System.out.println(new Plain().equals(new Plain()));          // prints false
System.out.println(new Point(1, 2));                          // prints Point[x=1, y=2]
System.out.println(new Plain().toString().contains("@"));     // prints true
```
By default `equals` compares identity, and `toString` prints the class name and a hash. Override `equals` and `hashCode` together, or use a record, which does it for you. `wait` and `notify` are here because every object can act as a lock.

### `instanceof` vs `isInstance`?
```java
Object o = "hello";
if (o instanceof String s && s.length() > 3) System.out.println(s.toUpperCase()); // prints HELLO
Class<?> wanted = Integer.class;                 // perhaps read from settings
System.out.println(wanted.isInstance(o));        // prints false
System.out.println(null instanceof String);      // prints false
```
Use `instanceof` in normal code. `isInstance` is for generic tools that receive the class as a parameter, such as `stream.filter(type::isInstance).map(type::cast)`.

### `instanceof` vs `getClass()` in `equals`?
```java
class Point {
    final int x; Point(int x) { this.x = x; }
    @Override public boolean equals(Object o) { return o instanceof Point p && p.x == x; }
    @Override public int hashCode() { return x; }
}
class ColourPoint extends Point {
    final String colour; ColourPoint(int x, String c) { super(x); colour = c; }
    @Override public boolean equals(Object o) { return o instanceof ColourPoint c && c.x == x && c.colour.equals(colour); }
}
Point p = new Point(1), c = new ColourPoint(1, "red");
System.out.println(p.equals(c) + " " + c.equals(p)); // prints true false
```
The rule says `a.equals(b)` and `b.equals(a)` must agree, and here they do not. That makes a `HashSet` behave unpredictably. Either use `getClass()`, or make the class `final` so that no subclass can cause this.

### What is a marker interface?
```java
interface Auditable {}
record Payment(int id) implements Auditable {}
record Click(int id) {}
static void save(Object o) {
    System.out.println(o.getClass().getSimpleName() + (o instanceof Auditable ? " saved and audited" : " saved"));
}
void main() {
    save(new Payment(1)); // prints Payment saved and audited
    save(new Click(2));   // prints Click saved
}
```
The advantage over an annotation is the compiler: you can declare `void audit(Auditable a)`, and nobody can pass a `Click`. An annotation is better when you need to add values, such as `@Audited(level = "HIGH")`.

### Can an interface have fields and private methods?
```java
interface Greeter {
    String PREFIX = "Hello";                         // public static final
    String name();
    default String greet() { return build("!"); }
    default String shout() { return build("!!!").toUpperCase(); }
    private String build(String end) { return PREFIX + " " + name() + end; }
    static Greeter of(String n) { return () -> n; }
}
void main() {
    System.out.println(Greeter.of("Asha").greet()); // prints Hello Asha!
    System.out.println(Greeter.of("Asha").shout()); // prints HELLO ASHA!!!
}
```
The private method lets two default methods share code without showing it to users. The interface still cannot keep data for each object, and that is the main remaining difference from an abstract class.

### Can an abstract class have a constructor? Can it be final?
```java
abstract class Employee {
    private final String name;
    Employee(String name) { this.name = Objects.requireNonNull(name); }
    abstract int pay();
    String slip() { return name + ": " + pay(); }
}
class Contractor extends Employee {
    Contractor(String n) { super(n); }
    @Override int pay() { return 40 * 50; }
}
System.out.println(new Contractor("Li").slip()); // prints Li: 2000
```
The constructor sets up the shared part, although `new Employee(...)` is not allowed. Notice that `slip()` calls `pay()`, which the subclass fills in: that is the template method pattern.

### Why does Java not allow a class to extend two classes?
```java
interface Camera { default String start() { return "camera"; } }
interface Phone  { default String start() { return "phone"; } }
class Smartphone implements Camera, Phone {
    @Override public String start() { return Camera.super.start() + " + " + Phone.super.start(); }
}
System.out.println(new Smartphone().start()); // prints camera + phone
```
Without the override this does not compile, so the ambiguity can never reach run time. Fields would be worse: with two parents, an object could hold the same data twice. Interfaces have no instance fields, so that problem does not exist for them. For reuse, hold the other object as a field instead of extending it.

### What kinds of nested class are there?
```java
class Bank {
    private int rate = 5;
    static class Config { int size = 10; }        // no link to a Bank
    class Account { int interest() { return rate; } } // uses its Bank
}
void main() {
    System.out.println(new Bank.Config().size);           // prints 10
    Bank bank = new Bank();
    System.out.println(bank.new Account().interest());    // prints 5
    Runnable r = new Runnable() { public void run() { System.out.println("anonymous"); } };
    r.run();                                              // prints anonymous
}
```
`Account` can read the private `rate` because it carries a hidden reference to its `Bank`. That hidden reference is the reason for memory leaks: as long as the `Account` lives, the `Bank` cannot be freed.

### Lambda vs anonymous class?
```java
class Screen {
    String name = "screen";
    void show() {
        Runnable a = new Runnable() { String name = "anonymous"; public void run() { System.out.println(this.name); } };
        Runnable l = () -> System.out.println(this.name);
        a.run(); // prints anonymous
        l.run(); // prints screen
    }
}
new Screen().show();
```
An anonymous class can hold fields and implement several methods; a lambda cannot. Both can use only local variables that never change ("effectively final"), because they work with a copy of the value.

### What can an enum do?
```java
enum Plan {
    FREE(0) { int discount() { return 0; } },
    PRO(20) { int discount() { return 10; } };
    final int price;
    Plan(int price) { this.price = price; }
    abstract int discount();
}
void main() {
    System.out.println(Plan.valueOf("PRO").price + " " + Plan.PRO.discount()); // prints 20 10
    var users = new EnumMap<Plan, Integer>(Plan.class);
    users.put(Plan.PRO, 3); users.put(Plan.FREE, 90);
    System.out.println(users); // prints {FREE=90, PRO=3}
}
```
Each constant can have its own behaviour, which replaces a `switch`. `EnumMap` keeps the declared order and uses a plain array inside. In JPA, store the name with `@Enumerated(EnumType.STRING)`, not the number.

### What is a record?
```java
record Order(String id, List<String> items) {
    Order {                                        // compact constructor
        if (id.isBlank()) throw new IllegalArgumentException("id");
        items = List.copyOf(items);                // protective copy
    }
    int count() { return items.size(); }
}
var source = new ArrayList<>(List.of("pen"));
var order = new Order("A1", source);
source.add("book");
System.out.println(order);                         // prints Order[id=A1, items=[pen]]
System.out.println(order.equals(new Order("A1", List.of("pen")))); // prints true
```
Without `List.copyOf`, adding to `source` would change the order from outside. Records suit DTOs, map keys and results with several values. They do not suit JPA entities, which need a no-args constructor and fields that can change.

### What is a sealed class?
```java
sealed interface Payment permits Card, Cash {}
record Card(String number) implements Payment {}
record Cash(int notes) implements Payment {}
static String text(Payment p) {
    return switch (p) {                    // no default needed
        case Card c -> "card " + c.number();
        case Cash c -> c.notes() + " notes";
    };
}
void main() { System.out.println(text(new Cash(3))); } // prints 3 notes
```
Add a third payment type, and every such `switch` stops compiling until you handle it. That is safer than a `default` branch, which would hide the gap. Each permitted class must itself be `final`, `sealed` or `non-sealed`; records are already final.

### `throw` vs `throws`?
```java
static int parseAge(String s) throws IOException {      // a warning to callers
    if (s == null) throw new IOException("no input");   // the event itself
    return Integer.parseInt(s);
}
void main() {
    try { parseAge(null); }
    catch (IOException e) { System.out.println(e.getMessage()); } // prints no input
}
```
Because `IOException` is checked, the caller must catch it or declare it too. `parseInt` can throw `NumberFormatException`, but that is unchecked, so nothing has to be declared.

### `Error` vs `Exception`?
```java
static int depth = 0;
static void forever() { depth++; forever(); }
void main() {
    try { forever(); }
    catch (StackOverflowError e) { System.out.println(depth > 1000); }      // prints true
    Throwable error = new StackOverflowError(), runtime = new RuntimeException();
    System.out.println(error instanceof Exception);                         // prints false
    System.out.println(runtime instanceof Exception);                       // prints true
}
```
Both extend `Throwable`, but they are separate branches, so `catch (Exception e)` does not catch an `Error`. The example catches one only to show it. In real code, let the program fail and fix the cause, because after an `OutOfMemoryError` you cannot trust its state.

### Which runtime exceptions do you see most?
```java
static void run(Runnable r) {
    try { r.run(); } catch (RuntimeException e) { System.out.println(e.getClass().getSimpleName()); }
}
void main() {
    run(() -> Integer.parseInt("12a"));                       // prints NumberFormatException
    run(() -> { Object o = 1; String s = (String) o; });      // prints ClassCastException
    run(() -> List.of(1).get(5));                             // prints IndexOutOfBoundsException
    run(() -> { var l = new ArrayList<>(List.of(1, 2, 3)); for (var x : l) l.remove(x); }); // prints ConcurrentModificationException
}
```
Know when to throw which: `IllegalArgumentException` when the caller passed a bad value, `IllegalStateException` when the value is fine but the object is not ready, such as shipping an unpaid order. The last case involves only one thread, despite its name; use `removeIf`.

### In what order do you write catch blocks?
```java
static String read(String text) {
    try { return "" + Integer.parseInt(text); }
    catch (NumberFormatException e) { return "not a number"; }     // specific
    catch (RuntimeException e)      { return "other problem"; }    // general
}
void main() { System.out.println(read("x")); } // prints not a number
```
Java uses the first block that fits. `NumberFormatException` is a `RuntimeException`, so in the reverse order the second block could never run, and the compiler reports it. In a multi-catch, the types must not be parent and child, for the same reason.

### How do you write a custom exception?
```java
class OrderNotFoundException extends RuntimeException {
    private final long id;
    OrderNotFoundException(long id, Throwable cause) { super("No order " + id, cause); this.id = id; }
    long id() { return id; }
}
try {
    try { throw new IOException("connection reset"); }
    catch (IOException e) { throw new OrderNotFoundException(42, e); }
} catch (OrderNotFoundException e) {
    System.out.println(e.getMessage() + ", id " + e.id());  // prints No order 42, id 42
    System.out.println(e.getCause().getMessage());          // prints connection reset
}
```
The upper layer gets a name it understands, and the log still shows the real cause under "Caused by". Keeping the id as a field lets the error handler build a proper 404 answer. By default Spring rolls back a transaction for unchecked exceptions only, one more reason to extend `RuntimeException`.

### Good habits with exceptions?
```java
class Resource implements AutoCloseable {
    void use() { throw new IllegalStateException("work failed"); }
    @Override public void close() { throw new IllegalStateException("close failed"); }
}
try (var r = new Resource()) { r.use(); }
catch (IllegalStateException e) {
    System.out.println(e.getMessage());                    // prints work failed
    System.out.println(e.getSuppressed()[0].getMessage()); // prints close failed
}
```
Try-with-resources closes in every case and keeps both errors, with the important one first. With a hand-written `finally`, the close error would have replaced the real one. Logging **and** rethrowing makes one problem appear several times in the log, so do it once, where you handle it.

### `final`, `finally` and `finalize`?
```java
static int f() {
    int x = 1;
    try { return x; }
    finally { x = 99; System.out.println("finally"); }
}
void main() { System.out.println(f()); }
// prints finally
// prints 1
```
The return value was fixed before `finally` ran, so changing `x` has no effect. A `return` inside `finally` would replace the result and even swallow an exception; never write one. `finally` is skipped only if the JVM stops, for example with `System.exit`.

### Why use generics?
```java
static <T extends Comparable<T>> T max(List<T> list) {
    T best = list.get(0);
    for (T x : list) if (x.compareTo(best) > 0) best = x;
    return best;
}
void main() {
    System.out.println(max(List.of(3, 9, 4)));      // prints 9
    System.out.println(max(List.of("kiwi", "fig"))); // prints kiwi
}
```
One method works for every type that can be compared, and the result needs no cast. `T extends Comparable<T>` is a bound: it is what permits the call to `compareTo`. Passing a list of objects that cannot be compared is a compile error.

### What is type erasure?
```java
static <T> T create(Supplier<T> maker) { return maker.get(); }  // instead of new T()
void main() {
    List<String> a = new ArrayList<>();
    List<Integer> b = new ArrayList<>();
    System.out.println(a.getClass() == b.getClass());             // prints true
    System.out.println(create(StringBuilder::new).append("ok"));  // prints ok
}
```
The compiler checks the types, removes them and adds casts where needed. This kept old libraries working when generics arrived. When you need the type at run time, pass a `Class<T>` or a `Supplier<T>`. For the same reason, `f(List<String>)` and `f(List<Integer>)` cannot both exist in one class.

### Is `List<Dog>` a `List<Animal>`?
```java
Object[] array = new String[1];
try { array[0] = 42; }
catch (ArrayStoreException e) { System.out.println("fails at run time"); } // prints fails at run time
List<Integer> ints = List.of(1, 2);
// List<Number> nums = ints;                  does not compile
List<? extends Number> nums = ints;           // fine, but read-only
System.out.println(nums.get(0).doubleValue()); // prints 1.0
```
Arrays accept the wrong assignment and fail later. Generics find it when you compile. The wildcard gives you back the flexibility, at the price of not being able to add.

### `? extends T` vs `? super T`?
```java
static void copy(List<? extends Number> from, List<? super Number> to) {
    for (Number n : from) to.add(n);
}
void main() {
    List<Object> target = new ArrayList<>(List.of("start"));
    copy(List.of(1, 2.5), target);
    System.out.println(target); // prints [start, 1, 2.5]
}
```
`from` produces values, so it uses `extends`. `to` consumes them, so it uses `super`. This method accepts a `List<Integer>` as the source and a `List<Object>` as the target, which would fail with plain `List<Number>`. `Collections.copy` is declared in the same way.

### `List<?>` vs `List<Object>` vs `List`?
```java
static int size(List<?> any) { return any.size(); }
void main() {
    System.out.println(size(List.of("a", "b")) + size(List.of(1))); // prints 3
    List raw = new ArrayList<>(List.of("text"));
    List<Integer> numbers = raw;                 // only a warning
    try { int n = numbers.get(0); }
    catch (ClassCastException e) { System.out.println("fails far from the mistake"); } // prints fails far from the mistake
}
```
With the raw type the compiler gives up, and the error appears later, somewhere else. `List<?>` says honestly "I do not care about the type" and stays safe.

### Byte stream vs character stream?
```java
byte[] bytes = "é".getBytes(StandardCharsets.UTF_8);
System.out.println(bytes.length);                                        // prints 2
System.out.println(new String(bytes, StandardCharsets.UTF_8).length());  // prints 1
System.out.println(new String(bytes, StandardCharsets.ISO_8859_1));      // prints Ã©
```
One character can take several bytes, so text needs a character set to turn bytes into letters. The last line shows the well-known garbled text you get with the wrong one. `InputStreamReader` is the bridge from bytes to characters; always give it the character set.

### How do you read a file today?
```java
Path p = Files.createTempFile("log", ".txt");
Files.writeString(p, "INFO start\nERROR disk\nERROR net\n");
System.out.println(Files.readString(p).length());                // prints 32
try (Stream<String> lines = Files.lines(p)) {
    System.out.println(lines.filter(l -> l.startsWith("ERROR")).count()); // prints 2
}
Files.delete(p);
```
`readString` loads everything, so keep it for small files. `lines` holds one line at a time and works for a file of many gigabytes. It keeps the file open, and that is why it needs try-with-resources.

### `File` vs `Path`?
```java
System.out.println(new File("/no/such/file").delete());    // prints false
try { Files.delete(Path.of("/no/such/file")); }
catch (NoSuchFileException e) { System.out.println("missing: " + e.getMessage()); } // prints missing: /no/such/file
Path p = Path.of("/app/logs").resolve("../config/a.yml").normalize();
System.out.println(p);                                      // prints /app/config/a.yml
```
`false` does not tell you whether the file was missing, locked or protected. The exception does. If a file name comes from a user, normalise the path and check that it still starts with your folder, or `../` can reach other files.

### What is serialization?
```java
record User(String name, int age) implements Serializable {}
void main() throws Exception {
    var out = new ByteArrayOutputStream();
    try (var o = new ObjectOutputStream(out)) { o.writeObject(new User("Asha", 30)); }
    try (var in = new ObjectInputStream(new ByteArrayInputStream(out.toByteArray()))) {
        System.out.println(in.readObject()); // prints User[name=Asha, age=30]
    }
}
```
The whole graph is written: if `User` had an `Address`, that class would have to be serializable too. For a normal class, reading does **not** run its constructor, so checks in it are skipped. Records are safer, because they do go through the constructor.

### Which fields are not serialized?
```java
static class Session implements Serializable {
    String user = "asha";
    transient String password = "secret";
}
void main() throws Exception {
    var out = new ByteArrayOutputStream();
    new ObjectOutputStream(out).writeObject(new Session());
    var s = (Session) new ObjectInputStream(new ByteArrayInputStream(out.toByteArray())).readObject();
    System.out.println(s.user + " " + s.password); // prints asha null
}
```
Mark secrets, caches, loggers and connections as `transient`. The initial value `"secret"` does not come back either, because the constructor and field initialisers do not run on reading. Static fields belong to the class, not to the object being saved.

### What is `serialVersionUID`?
```java
static class A implements Serializable { @Serial private static final long serialVersionUID = 1L; int x; }
static class B implements Serializable { int x; }
void main() {
    System.out.println(ObjectStreamClass.lookup(A.class).getSerialVersionUID());       // prints 1
    System.out.println(ObjectStreamClass.lookup(B.class).getSerialVersionUID() == 1);  // prints false
}
```
Class `B` gets a number calculated from its fields and methods. Add a method, and data saved yesterday can no longer be read. With a fixed `1L`, new fields simply get default values. Change the number on purpose only when old data must be rejected.

### `Serializable` vs `Externalizable`?
```java
public static class Point implements Externalizable {
    int x, y;
    public Point() { System.out.println("constructor"); }
    public void writeExternal(ObjectOutput o) throws IOException { o.writeInt(x); o.writeInt(y); }
    public void readExternal(ObjectInput i) throws IOException { x = i.readInt(); y = i.readInt(); }
}
void main() throws Exception {
    var p = new Point(); p.x = 3; p.y = 4;         // prints constructor
    var out = new ByteArrayOutputStream();
    try (var o = new ObjectOutputStream(out)) { o.writeObject(p); }
    var q = (Point) new ObjectInputStream(new ByteArrayInputStream(out.toByteArray())).readObject(); // prints constructor
    System.out.println(q.x + "," + q.y);           // prints 3,4
}
```
Here the constructor does run on reading, which is why it must be public and have no arguments. You must read the fields in the order you wrote them. You gain smaller data and full control, and pay with more code to maintain.

### Should you use Java serialization?
```java
var out = new ByteArrayOutputStream();
try (var o = new ObjectOutputStream(out)) { o.writeObject(new Date(0)); }
var in = new ObjectInputStream(new ByteArrayInputStream(out.toByteArray()));
in.setObjectInputFilter(ObjectInputFilter.Config.createFilter("java.lang.*;!*"));
try { in.readObject(); }
catch (InvalidClassException e) { System.out.println("rejected"); } // prints rejected
```
The danger is that `readObject` builds whatever class the sender chose, before your code sees it, and classes on your classpath can be chained into an attack. If you must keep it, use a filter that allows only known classes, as here. JSON contains only data, and any language can read it.

### Why is Java platform-independent?
```java
System.out.println(File.separator.length());                 // prints 1
System.out.println(Path.of("logs", "app.txt").getNameCount()); // prints 2
```
The steps: `javac Hello.java` makes `Hello.class`, which holds bytecode. The same file runs on a Mac, Windows or Linux, because each has its own JVM. Your code can still break this promise by writing `C:\logs` or assuming a line ending. Build paths with `Path.of`, as here. Methods that run often are compiled to machine code while the program runs, so Java gets faster after a warm-up.

### Java vs C++?
```java
int[] a = new int[3];
try { a[3] = 1; }
catch (ArrayIndexOutOfBoundsException e) { System.out.println("stopped"); } // prints stopped
```
In C++ the same line may silently overwrite other memory, a classic security hole. Java checks every index. Other points worth saying: C++ frees objects at a known moment (destructors), while in Java the collector decides, so you close files with try-with-resources. C++ templates create separate code for each type; Java generics share one version.

### What is reflection?
```java
class Service { private String secret(String who) { return "hi " + who; } }
Method m = Service.class.getDeclaredMethod("secret", String.class);
m.setAccessible(true);
System.out.println(m.invoke(new Service(), "Asha")); // prints hi Asha
```
Spring finds your `@Autowired` fields and JUnit finds your `@Test` methods in this way. The price: a typing mistake in `"secret"` appears only at run time, and tools cannot rename it for you. An exception thrown by the method arrives wrapped in `InvocationTargetException`.

### What are annotations?
```java
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
@interface Limit { int value() default 10; }
class Api { @Limit(5) public void search() {} @Limit public void list() {} }
void main() throws Exception {
    System.out.println(Api.class.getMethod("search").getAnnotation(Limit.class).value()); // prints 5
    System.out.println(Api.class.getMethod("list").getAnnotation(Limit.class).value());   // prints 10
}
```
An annotation does nothing by itself. Something has to read it: here our own two lines, in Spring an aspect or a bean processor. Without `RUNTIME`, `getAnnotation` would return null. `@Override` is `SOURCE` only, because just the compiler needs it.

### What is JNI?
```java
Linker linker = Linker.nativeLinker();
MethodHandle strlen = linker.downcallHandle(
        linker.defaultLookup().find("strlen").orElseThrow(),
        FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
try (Arena arena = Arena.ofConfined()) {
    System.out.println((long) strlen.invokeExact(arena.allocateFrom("hello"))); // prints 5
}
```
This calls the C function `strlen` without writing any C code, using the API from Java 22. With the older JNI you declared a `native` method, wrote C glue code and shipped a library for each platform. In both cases, a mistake in native code can crash the whole JVM.

### Does garbage collection prevent `OutOfMemoryError`?
```java
static final Map<Integer, byte[]> CACHE = new HashMap<>();     // grows for ever
static final Map<Integer, byte[]> LIMITED = new LinkedHashMap<>() {
    @Override protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> e) { return size() > 100; }
};
void main() {
    for (int i = 0; i < 1000; i++) { CACHE.put(i, new byte[10]); LIMITED.put(i, new byte[10]); }
    System.out.println(CACHE.size() + " " + LIMITED.size()); // prints 1000 100
}
```
Everything in a static map is reachable, so the collector must keep it. Always give a cache a limit or an expiry time. Other usual suspects are listeners that are never removed and `ThreadLocal` values in thread pools. To find a leak, start with `-XX:+HeapDumpOnOutOfMemoryError` and open the dump in Eclipse MAT.

### Strong, soft, weak and phantom references?
```java
Object strong = new Object();
WeakReference<Object> weak = new WeakReference<>(strong);
System.gc();
System.out.println(weak.get() != null);  // prints true
strong = null;
for (int i = 0; i < 50 && weak.get() != null; i++) { System.gc(); Thread.sleep(10); }
System.out.println(weak.get());          // prints null
```
While the strong reference exists, the weak one changes nothing. Once it is gone, the collector may take the object. `ThreadLocal` uses weak keys inside. For a real cache, prefer Caffeine: soft references give you no control over what goes and when.

### Why must `main` be `public static void`?
```java
class App {
    public static void main(String[] args) {
        System.out.println(args.length == 0 ? "no arguments" : args[0]); // prints no arguments
    }
}
void main() { App.main(new String[0]); }
```
`public` lets the JVM call it from outside, `static` means that no object is needed first, and `void` because the exit code comes from `System.exit(n)` instead. The outer `void main()` in this sample is the new short form from Java 25. Production code still uses the classic one.

### How would you validate a user name with a regular expression?
```java
Pattern USER = Pattern.compile("[a-z][a-z0-9_]{2,14}");
for (String s : List.of("asha_1", "1asha", "ab"))
    System.out.println(s + " " + USER.matcher(s).matches());
// prints asha_1 true
// prints 1asha false
// prints ab false
System.out.println("a1b22".replaceAll("\\d+", "#")); // prints a#b#
```
`matches()` tests the whole text, while `find()` looks for a part. Avoid nested repeats such as `(a+)+`: on some input they take extremely long, and an attacker can use this to block your server.

### Which Unix commands does a Java developer use most?
```bash
# not run: a typical search for a problem
lsof -i :8080                          # who is using the port?
ps -ef | grep java                     # find the process id
jcmd <pid> Thread.print > threads.txt  # what is it doing?
grep -c ERROR app.log                  # how many errors?
grep ERROR app.log | sort | uniq -c | sort -rn | head   # the most frequent
tail -f app.log | grep --line-buffered order-42         # follow one order
```
Interviewers want to hear a method, not a list. For "the app is slow": check the process with `top`, take three thread dumps a few seconds apart, look for threads stuck in the same place, then read the log for that time.

### Can you overload `main`?
```java
class App {
    public static void main(String[] args) { main(5); }
    static void main(int n) { System.out.println("int " + n); }
}
void main() { App.main(new String[0]); } // prints int 5
```
The JVM looks only for its standard signature, and the other version runs because our code calls it. `main` can also be hidden by a subclass, but not overridden, because it is static.

### Can anything run before `main`?
```java
class App {
    static { System.out.println("static block"); }
    static int port = init();
    static int init() { System.out.println("static field"); return 80; }
    public static void main(String[] a) { System.out.println("main"); }
}
void main() { App.main(null); }
// prints static block
// prints static field
// prints main
```
Static parts run once, from top to bottom, when the class is first used. If one throws, you get `ExceptionInInitializerError`, and every later use gives `NoClassDefFoundError`. That second message is often reported, while the first one holds the real cause.

### Is an array a primitive or an object?
```java
int[] a = {1, 2, 3}, b = {1, 2, 3};
System.out.println(a instanceof Object);   // prints true
System.out.println(a.equals(b));           // prints false
System.out.println(Arrays.equals(a, b));   // prints true
System.out.println(Arrays.toString(a));    // prints [1, 2, 3]
int[] copy = a.clone(); copy[0] = 9;
System.out.println(a[0]);                  // prints 1
```
Arrays inherit `equals` and `toString` from `Object` unchanged, so use the helpers in `Arrays`. That also makes an array a bad key for a `HashMap`. For two-dimensional arrays, `clone` copies only the outer level.

### Can you have `try` without `catch`?
```java
Lock lock = new ReentrantLock();
int count = 0;
lock.lock();
try { count++; }
finally { lock.unlock(); }
System.out.println(count);                               // prints 1
System.out.println(((ReentrantLock) lock).isLocked());   // prints false
```
`try` with `finally` means: "I cannot handle the problem, but I must clean up". The exception still travels on to the caller. With a lock this is essential, because an exception without `finally` would leave it locked for ever.

### Can you change what a `final StringBuilder` holds?
```java
final StringBuilder sb = new StringBuilder("a");
sb.append("b");
System.out.println(sb);   // prints ab
// sb = new StringBuilder();   does not compile
```
`final` locks the variable, not the object. A `String` cannot change for a different reason: the class has no method that would change it.

### How can someone break a singleton, and how do you stop it?
```java
static class Settings { static final Settings INSTANCE = new Settings(); private Settings() {} }
enum Safe { INSTANCE }
void main() throws Exception {
    var c = Settings.class.getDeclaredConstructor();
    c.setAccessible(true);
    System.out.println(c.newInstance() == Settings.INSTANCE);   // prints false
    var e = Safe.class.getDeclaredConstructors()[0];
    e.setAccessible(true);
    try { e.newInstance("X", 1); }
    catch (IllegalArgumentException x) { System.out.println("enum refuses"); } // prints enum refuses
}
```
Reflection opened the private constructor and made a second object. For an enum, the JVM itself forbids that, and serialization stores only the name. In a Spring project you rarely need any of this: let the container keep one bean.

### Is `+` slow for joining strings?
```java
var sb = new StringBuilder();
for (int i = 0; i < 5; i++) sb.append(i).append(',');
System.out.println(sb);                                    // prints 0,1,2,3,4,
System.out.println(String.join(",", List.of("a", "b")));   // prints a,b
String a = "ja", b = "va";
System.out.println((a + b) == "java");                     // prints false
```
`s += x` in a loop copies the whole text each time. For 10,000 rounds that is about 50 million characters copied, so the time grows with the square of the length. A `StringBuilder` adds to the end of one buffer. The last line is a reminder: a String made at run time is a new object, so compare with `equals`.

### Which tools do you use to analyse memory and speed?
```bash
# not run
jcmd <pid> JFR.start duration=60s filename=rec.jfr   # record for a minute, open in Mission Control
jcmd <pid> GC.heap_dump heap.hprof                   # snapshot of all objects, open in Eclipse MAT
jcmd <pid> GC.class_histogram | head -20             # which classes use the most memory?
jstat -gcutil <pid> 1000                             # garbage collection, every second
```
Choose by symptom. High CPU: a flight recording. Memory that keeps rising: a heap dump, then the "dominator tree" to see who holds it. A program that hangs: a thread dump. A heap dump pauses the program and contains customer data, so take care in production.

### What are RMI, CORBA and applets?
```java
// not run: RMI in short
interface Prices extends java.rmi.Remote {
    int price(String item) throws java.rmi.RemoteException;
}
```
RMI made a call to another JVM look like a local one. That was also its flaw: a network can be slow or fail, and hiding it leads to bad design. It also relied on Java serialization. CORBA tried the same across languages and was removed from the JDK in Java 11. Today you would define a REST or gRPC interface.
