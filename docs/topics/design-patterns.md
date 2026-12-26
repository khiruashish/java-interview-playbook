# Design patterns

The patterns interviewers ask about most, and where you already use them. Java samples marked *(tested)* are in [PatternExamples.java](../practice/pattern-examples.md). Singleton is in [Core Java](core-java.md).

### What are the three groups?

**Creational**: how objects are made (Singleton, Factory, Builder). **Structural**: how they fit together (Adapter, Decorator, Proxy, Facade). **Behavioural**: how they work together (Strategy, Observer, Template Method, Chain of Responsibility).

### Factory method vs abstract factory?

A factory method decides which class to create: `NumberFormat.getInstance()`. An abstract factory creates a family of related objects, such as all the parts for one database.

### When do you use a Builder?

When an object has many optional values. It reads better than a constructor with eight arguments, and it can check everything in `build()`. For a few required values, use a record. *(tested)*

### What problem does Strategy solve?

Several ways to do one thing, chosen while running, without a long `if` chain. In Java it is often a map of lambdas or, in Spring, an injected `Map<String, PaymentHandler>`. A `Comparator` is a strategy. *(tested)*

### Strategy vs State?

The structure is the same. With Strategy, the caller picks the behaviour. With State, the object changes its own behaviour, such as an order that is new, paid or shipped.

### Observer?

Objects sign up and are told about changes. Spring events, UI listeners and message topics work this way. `java.util.Observer` is deprecated; write a small interface. *(tested)*

### Decorator vs Proxy vs Adapter?

A decorator adds behaviour with the same interface: `new BufferedReader(new FileReader(f))`. A proxy controls access with the same interface: `@Transactional`. An adapter changes one interface into another: `InputStreamReader`. *(decorator tested)*

### Facade?

One simple entry to a complicated part. A service class that hides four clients is a facade.

### Template method?

The parent sets the steps, and subclasses fill in some of them. `JdbcTemplate` has the same idea, but takes the varying part as a lambda, which is more flexible.

### Chain of responsibility?

A request passes through handlers until one deals with it. Servlet filters and Spring Security are chains.

### Which patterns does Spring use?

Singleton (scope), Factory (`BeanFactory`), Proxy (AOP), Template (`JdbcTemplate`), Observer (events), Front controller (`DispatcherServlet`), Strategy (`PasswordEncoder`).

### What is a DAO, and how does it differ from a repository?

A DAO wraps access to one table. A repository acts like a collection of business objects and may use several tables. In Spring projects the words are often mixed.

### What are common anti-patterns?

God class (does everything), copy and paste, too many layers that only pass calls on, magic numbers, and using a pattern where a simple method would do.

### DRY, KISS, YAGNI?

Do not repeat knowledge. Keep it simple. Do not build what nobody needs yet. They can clash: a little repetition is better than the wrong shared abstraction.

### How do you talk about a pattern in an interview?

Name a real problem you had, why the pattern fitted, and what it cost. "We had five payment types and a growing switch, so…" is better than a definition.

## The other patterns, briefly

### Simple factory vs factory method?

A simple factory is one method with a switch that returns the right class. With a factory method, subclasses decide what to create, so you add a type without changing the old code.

### Prototype?

Copy an existing object rather than build a new one, when building is expensive. In Java, a copy constructor is safer than `clone()`.

### Object pool vs prototype vs flyweight?

A pool lends objects out and takes them back, such as database connections. A prototype makes a new copy each time. A flyweight shares one unchangeable object among many users, such as `Integer.valueOf(5)`.

### Bridge?

Split two things that vary independently, such as message type and channel, so you do not need a class for each combination. JDBC separates your code from the driver in this way.

### Composite?

Treat one item and a group of items alike, in a tree: a file and a folder both have a size.

### Command, Iterator, Mediator, Memento, Visitor?

| Pattern | In one line | Example |
|---|---|---|
| Command | An action stored as an object | `Runnable` in an executor queue, undo |
| Iterator | Walk through without knowing the structure | `Iterator` |
| Mediator | Objects talk through one centre | Chat room, message broker |
| Memento | Save a state to return to | Undo, savepoint |
| Visitor | Add an operation without changing the classes | Today often a sealed interface with `switch` |

## SOLID with examples

### Single responsibility?

A class has one reason to change. An `Invoice` that calculates, prints and saves should be three classes.

### Open/closed?

Add behaviour with a new class, not by editing the old one. A new payment type is a new strategy, not another `else if`.

### Liskov substitution?

A subclass must work wherever the parent does. If `Square extends Rectangle` and setting the width also changes the height, code that expects a rectangle breaks.

### Interface segregation?

Several small interfaces rather than one large one, so that nobody has to write methods that throw `UnsupportedOperationException`.

### Dependency inversion?

Business code depends on an interface, and the detail implements it. `OrderService` knows `PaymentGateway`, not the class that calls the provider. Dependency injection is the usual way to do it.
