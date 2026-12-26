### JPA vs Hibernate vs Spring Data JPA?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name; Person() { } Person(String n) { name = n; } }
interface People extends JpaRepository<Person, Long> { List<Person> findByName(String name); }
void main() {
    try (var emf = db(Person.class); EntityManager em = emf.createEntityManager()) {
        em.getTransaction().begin();
        em.persist(new Person("Asha"));                                                                          // JPA
        System.out.println(em.createQuery("select p from Person p", Person.class).getSingleResult().name);       // prints Asha
        System.out.println(repo(em, People.class).findByName("Asha").size());                                    // prints 1
        System.out.println(em.getClass().getName().startsWith("org.hibernate"));                                 // prints true
        em.getTransaction().commit();
    }
}
```
Three levels in one example. `EntityManager` comes from the JPA standard, the object behind it is Hibernate's `Session`, and `findByName` was written by Spring Data from the method's name. When something goes wrong, ask which level it belongs to: the SQL is always Hibernate's.

### CrudRepository vs JpaRepository?
```java
@Entity(name = "Item") static class Item { @Id @GeneratedValue Long id; String name; Item() { } Item(String n) { name = n; } }
interface Items extends JpaRepository<Item, Long> { }
void main() {
    try (var emf = db(Item.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        var items = repo(em, Items.class);
        items.saveAll(List.of(new Item("b"), new Item("a"), new Item("c")));
        System.out.println(items.findAll(Sort.by("name")).stream().map(i -> i.name).toList());                   // prints [a, b, c]
        System.out.println(items.findAll(PageRequest.of(0, 2, Sort.by("name"))).getTotalPages());                // prints 2
        em.getTransaction().commit();
    }
}
```
If a class should only read, extend the bare `Repository` interface and declare just `findById`: then nobody can call `deleteAll`. There is also `ListCrudRepository`, which returns lists without the JPA extras. `deleteAllInBatch` sends one `DELETE`, while `deleteAll` loads every row and deletes them one by one.

### Entity states?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name; }
void main() {
    try (var emf = db(Person.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        var p = new Person(); p.name = "Asha";      System.out.println(em.contains(p));       // prints false
        em.persist(p);                              System.out.println(em.contains(p));       // prints true
        p.name = "Ravi";                            // managed: this alone is enough
        em.flush(); em.detach(p);                   System.out.println(em.contains(p));       // prints false
        p.name = "ignored";
        System.out.println(em.find(Person.class, p.id).name);                                 // prints Ravi
        em.getTransaction().commit();
    }
}
```
Transient, managed, detached, in this order. `Ravi` was saved without any call to save. The change after `detach` was lost without an error, a common bug when an entity travels to a web page and back. In Spring, everything becomes detached when the transactional method ends.

### What is the N+1 problem?
```java
@Entity(name = "Author") static class Author { @Id @GeneratedValue Long id; @OneToMany(mappedBy = "author") List<Book> books = new ArrayList<>(); }
@Entity(name = "Book") static class Book { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Author author; }
void main() {
    try (var emf = db(Author.class, Book.class)) {
        emf.runInTransaction(em -> { for (int i = 0; i < 5; i++) { var a = new Author(); em.persist(a); var b = new Book(); b.author = a; em.persist(b); } });
        statements(emf);
        emf.runInTransaction(em -> em.createQuery("select a from Author a", Author.class).getResultList().forEach(a -> a.books.size()));
        System.out.println(statements(emf));     // prints 6
        emf.runInTransaction(em -> em.createQuery("select a from Author a left join fetch a.books", Author.class).getResultList().forEach(a -> a.books.size()));
        System.out.println(statements(emf));     // prints 1
    }
}
```
Five authors, six queries. With 500 authors it is 501, and each costs a trip over the network. On a developer's machine with ten rows, nobody notices. So write a test that counts, as here. `left join fetch` also keeps the authors who have no books.

### LAZY vs EAGER?
```java
@Entity(name = "Author") static class Author { @Id @GeneratedValue Long id; @OneToMany(mappedBy = "author") List<Book> books = new ArrayList<>(); }
@Entity(name = "Book") static class Book { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Author author; }
void main() {
    try (var emf = db(Author.class, Book.class)) {
        emf.runInTransaction(em -> em.persist(new Author()));
        Author a = emf.callInTransaction(em -> em.createQuery("select a from Author a", Author.class).getSingleResult());
        System.out.println(emf.getPersistenceUnitUtil().isLoaded(a, "books"));       // prints false
        try { a.books.size(); }
        catch (LazyInitializationException e) { System.out.println("session is closed"); } // prints session is closed
    }
}
```
The wrong fixes are EAGER, open-in-view and `enable_lazy_load_no_trans`: they hide the message and bring extra queries. The right one is to load what you need inside the transaction, with a fetch join or a DTO query. EAGER in a mapping applies to every query for ever; LAZY can be changed for each query.

### `JOIN` vs `JOIN FETCH`?
```java
@Entity(name = "Author") static class Author { @Id @GeneratedValue Long id; @OneToMany(mappedBy = "author") List<Book> books = new ArrayList<>(); }
@Entity(name = "Book") static class Book { @Id @GeneratedValue Long id; String title; @ManyToOne(fetch = FetchType.LAZY) Author author; }
void main() {
    try (var emf = db(Author.class, Book.class)) {
        emf.runInTransaction(em -> { var a = new Author(); em.persist(a); for (String t : List.of("Java", "SQL")) { var b = new Book(); b.title = t; b.author = a; em.persist(b); } });
        for (String query : List.of("select a from Author a join a.books b where b.title = 'Java'", "select a from Author a join fetch a.books")) emf.runInTransaction(em -> {
            var a = em.createQuery(query, Author.class).getSingleResult();
            System.out.println("loaded " + emf.getPersistenceUnitUtil().isLoaded(a, "books") + ", size " + a.books.size());
        });
    }
}
// prints loaded false, size 2
// prints loaded true, size 2
```
The first query used the books only to find the author, so reading the list ran a second query. The second loaded everything at once. Do not combine them into `join fetch a.books b where b.title = 'Java'`: the standard does not allow an alias there, and with Hibernate, which does, the list would hold one book and pretend that the author has no others.

### What does `mappedBy` mean?
```java
@Entity(name = "Orders") static class Orders {
    @Id @GeneratedValue Long id;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL) List<Line> lines = new ArrayList<>();
    void add(Line l) { lines.add(l); l.order = this; }                        // both sides
}
@Entity(name = "Line") static class Line { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Orders order; }
static long lines(EntityManagerFactory emf, String order) { return emf.callInTransaction(em -> em.createQuery("select count(l) from Line l where l.order is " + order, Long.class).getSingleResult()); }
void main() {
    try (var emf = db(Orders.class, Line.class)) {
        emf.runInTransaction(em -> { var o = new Orders(); o.lines.add(new Line()); em.persist(o); });     // only the list
        System.out.println(lines(emf, "null"));      // prints 1
        emf.runInTransaction(em -> { var o = new Orders(); o.add(new Line()); em.persist(o); });           // the helper
        System.out.println(lines(emf, "not null"));  // prints 1
    }
}
```
The first line was saved, but belongs to no order, because `mappedBy` makes the list a mirror that is never written. The foreign key sits in the `Line` table, so `Line.order` decides. Mark the column `nullable = false`, and this mistake becomes an error at once.

### Cascade vs orphanRemoval?
```java
@Entity(name = "Orders") static class Orders {
    @Id @GeneratedValue Long id;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true) List<Line> lines = new ArrayList<>();
}
@Entity(name = "Line") static class Line { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Orders order; Line() { } Line(Orders o) { order = o; } }
static long lines(EntityManagerFactory emf) { return emf.callInTransaction(em -> em.createQuery("select count(l) from Line l", Long.class).getSingleResult()); }
void main() {
    try (var emf = db(Orders.class, Line.class)) {
        emf.runInTransaction(em -> { var o = new Orders(); o.lines.add(new Line(o)); o.lines.add(new Line(o)); em.persist(o); });
        System.out.println(lines(emf));                                                                      // prints 2
        emf.runInTransaction(em -> em.createQuery("select o from Orders o", Orders.class).getSingleResult().lines.remove(0));
        System.out.println(lines(emf));                                                                      // prints 1
        emf.runInTransaction(em -> em.remove(em.createQuery("select o from Orders o", Orders.class).getSingleResult()));
        System.out.println(lines(emf));                                                                      // prints 0
    }
}
```
One `persist` saved three objects (cascade), taking a line out of the list deleted its row (orphanRemoval), and removing the order removed the rest. Use both when the child cannot live without the parent. A trap: replacing the list, `order.lines = new ArrayList<>()`, throws an error; use `clear()` and `addAll()`.

### First- vs second-level cache?
```java
@Entity(name = "Country") static class Country { @Id String code; String name; Country() { } Country(String c, String n) { code = c; name = n; } }
void main() {
    try (var emf = db(Country.class)) {
        emf.runInTransaction(em -> em.persist(new Country("IN", "India")));
        statements(emf);
        emf.runInTransaction(em -> { var a = em.find(Country.class, "IN"); var b = em.find(Country.class, "IN"); System.out.println(a == b); });   // prints true
        System.out.println(statements(emf));                       // prints 1
        emf.runInTransaction(em -> em.find(Country.class, "IN"));
        System.out.println(statements(emf));                       // prints 1
    }
}
```
In one session, the second `find` was free and gave the very same object. The next session had to ask again; a second-level cache would have answered it. Only `find` by id uses the cache directly: a query always goes to the database. With several servers, a local second-level cache can be out of date.

### Pagination?
```java
@Entity(name = "Item") static class Item { @Id @GeneratedValue Long id; }
interface Items extends JpaRepository<Item, Long> { Slice<Item> findByIdGreaterThan(Long id, Pageable p); }
void main() {
    try (var emf = db(Item.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin(); for (int i = 0; i < 25; i++) em.persist(new Item()); em.getTransaction().commit();
        var items = repo(em, Items.class); statements(emf);
        var page = items.findAll(PageRequest.of(1, 10, Sort.by("id")));
        System.out.println(page.getTotalElements() + " " + page.getContent().getFirst().id + ", queries " + statements(emf)); // prints 25 11, queries 2
        var slice = items.findByIdGreaterThan(20L, PageRequest.of(0, 10));
        System.out.println(slice.getContent().size() + " " + slice.hasNext() + ", queries " + statements(emf));               // prints 5 false, queries 1
    }
}
```
Page numbers start at 0. `Slice` asks for one row more than the page size to learn whether there is a next page, and so saves the count, which is slow on large tables. Always sort by something unique, or a row may appear on two pages. Limit the size too, since a client may ask for a million.

### Latest 5 comments for a user?
```java
@Entity(name = "Comment") static class Comment { @Id @GeneratedValue Long id; Long userId; Instant createdDate; String text; }
interface Comments extends JpaRepository<Comment, Long> { List<Comment> findTop5ByUserIdOrderByCreatedDateDesc(Long userId); }
void main() {
    try (var emf = db(Comment.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        for (int i = 1; i <= 8; i++) { var c = new Comment(); c.userId = i == 8 ? 2L : 1L; c.text = "c" + i; c.createdDate = Instant.ofEpochSecond(i); em.persist(c); }
        System.out.println(repo(em, Comments.class).findTop5ByUserIdOrderByCreatedDateDesc(1L).stream().map(c -> c.text).toList()); // prints [c7, c6, c5, c4, c3]
        em.getTransaction().commit();
    }
}
```
With the index on `(user_id, created_date)`, the database reads just five entries and does not sort. The follow-up is usually "the latest 5 for **every** user". A derived method cannot do that; use a window function: `row_number() over (partition by user_id order by created_date desc) <= 5`.

### `@Entity` on a plain class: does it fail?
```java
@Entity(name = "NoId") static class NoId { String name; }
void main() {
    try { db(NoId.class); }
    catch (org.hibernate.AnnotationException e) { System.out.println(e.getMessage().contains("has no identifier")); } // prints true
}
```
Start-up fails, which is good: you see it at once. The other cases are later and less friendly. A missing column gives an SQL error at the first query, and a missing no-args constructor an error when a row is read. With `ddl-auto=validate`, the missing column is also found at start-up. Never use `update` in production: it adds columns, but never renames, removes or tidies.

### What does ACID mean?
```java
void main() {
    var ds = new DriverManagerDataSource(url()); var jdbc = new JdbcTemplate(ds);
    jdbc.execute("create table account(name varchar(9), cents int check (cents >= 0))");
    jdbc.update("insert into account values('asha', 100), ('ravi', 0)");
    var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    try {
        tx.executeWithoutResult(s -> {
            jdbc.update("update account set cents = cents + 150 where name = 'ravi'");
            jdbc.update("update account set cents = cents - 150 where name = 'asha'");      // breaks the rule
        });
    } catch (DataIntegrityViolationException e) { System.out.println(jdbc.queryForList("select cents from account order by name", Integer.class)); } // prints [100, 0]
}
```
The check is **consistency**, and undoing the first update is **atomicity**. **Isolation** means that nobody saw Ravi with 150 in between. **Durability** means that once `commit` returned, a power cut cannot take it back, because the database wrote it to its log first. Answering with one transfer as an example is better than four definitions.

### How does `@Transactional` work?
```java
@Service static class Orders {
    @Transactional public boolean save()  { return TransactionSynchronizationManager.isActualTransactionActive(); }
    public boolean plain() { return TransactionSynchronizationManager.isActualTransactionActive(); }
}
@Configuration @EnableTransactionManagement @Import(Orders.class) static class App {
    @Bean DataSource ds() { return new DriverManagerDataSource(url()); }
    @Bean PlatformTransactionManager tx(DataSource ds) { return new DataSourceTransactionManager(ds); }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        var o = c.getBean(Orders.class);
        System.out.println(o.save() + " " + o.plain() + " " + o.getClass().getSimpleName().contains("$$")); // prints true false true
    }
}
```
The bean you get is a proxy, as its strange class name shows. It takes a connection, ties it to the current thread, calls your method, and commits or rolls back. Every repository called on the way finds the same connection on that thread. This also shows why another thread is outside the transaction.

### When does it NOT do what you expect?
```java
@Service static class Orders {
    @Autowired JdbcTemplate db;
    @Transactional public void unchecked() { db.update("insert into t values(1)"); throw new IllegalStateException(); }
    @Transactional public void checked() throws IOException { db.update("insert into t values(1)"); throw new IOException(); }
    @Transactional(rollbackFor = Exception.class) public void fixed() throws IOException { db.update("insert into t values(1)"); throw new IOException(); }
    public void outer() { unchecked(); }                                  // own method: no proxy
}
@Configuration @EnableTransactionManagement @Import(Orders.class) static class App {
    @Bean DataSource ds() { return new DriverManagerDataSource(url()); }
    @Bean JdbcTemplate db(DataSource ds) { return new JdbcTemplate(ds); }
    @Bean PlatformTransactionManager tx(DataSource ds) { return new DataSourceTransactionManager(ds); }
}
void main() {
    try (var c = new AnnotationConfigApplicationContext(App.class)) {
        var o = c.getBean(Orders.class); var db = c.getBean(JdbcTemplate.class); db.execute("create table t(id int)");
        for (Callable<?> call : List.<Callable<?>>of(() -> { o.unchecked(); return 0; }, () -> { o.checked(); return 0; }, () -> { o.fixed(); return 0; }, () -> { o.outer(); return 0; })) {
            try { call.call(); } catch (Exception e) { }
            System.out.println("rows left: " + db.queryForObject("select count(*) from t", Integer.class)); db.update("delete from t");
        }
    }
}
// prints rows left: 0
// prints rows left: 1
// prints rows left: 0
// prints rows left: 1
```
Four failures, and two of them left half the work in the database. Case two: a checked exception commits. Case four: the call from inside had no transaction at all, so each statement was committed by itself. Since Spring 6.2, `@EnableTransactionManagement(rollbackOn = ALL_EXCEPTIONS)` changes the rule for the whole application.

### Propagation types?
```java
void main() {
    var ds = new DriverManagerDataSource(url()); var jdbc = new JdbcTemplate(ds); jdbc.execute("create table log(t varchar(20))");
    var manager = new DataSourceTransactionManager(ds);
    var outer = new TransactionTemplate(manager);
    var separate = new TransactionTemplate(manager); separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    outer.executeWithoutResult(s -> {
        jdbc.update("insert into log values('order')");
        separate.executeWithoutResult(x -> jdbc.update("insert into log values('audit')"));   // commits now
        s.setRollbackOnly();                                                                 // the order fails
    });
    System.out.println(jdbc.queryForList("select t from log", String.class)); // prints [audit]
}
```
The audit entry survived the failed order: the classic use of `REQUIRES_NEW`. Its price is a **second** connection while the first one waits. If ten threads each hold one and want another from a pool of ten, everything stands still. `MANDATORY` is useful as a safeguard: it fails if the caller forgot to open a transaction.

### Method A calls B. How do you keep A safe if B fails?
```java
void main() {
    var ds = new DriverManagerDataSource(url()); var jdbc = new JdbcTemplate(ds); jdbc.execute("create table t(x varchar(9))");
    var manager = new DataSourceTransactionManager(ds);
    for (int mode : new int[]{TransactionDefinition.PROPAGATION_REQUIRED, TransactionDefinition.PROPAGATION_REQUIRES_NEW}) {
        var a = new TransactionTemplate(manager); var b = new TransactionTemplate(manager); b.setPropagationBehavior(mode);
        try {
            a.executeWithoutResult(s -> {
                jdbc.update("insert into t values('A')");
                try { b.executeWithoutResult(x -> { throw new IllegalStateException("B fails"); }); } catch (IllegalStateException e) { }  // caught!
            });
            System.out.println("A committed");
        } catch (UnexpectedRollbackException e) { System.out.println("A lost, although we caught the exception"); }
    }
}
// prints A lost, although we caught the exception
// prints A committed
```
With `REQUIRED`, both share one transaction, and B marks it as failed when the exception passes its border. The catch in A comes too late. Before using `REQUIRES_NEW`, ask whether B has to run at that moment: sending a mail, for example, is better done after A's commit.

### Isolation levels?
```java
void main() throws SQLException {
    String db = url();
    try (var reader = DriverManager.getConnection(db); var writer = DriverManager.getConnection(db)) {
        writer.createStatement().execute("create table p(cents int)"); writer.createStatement().execute("insert into p values(100)");
        for (int level : new int[]{Connection.TRANSACTION_READ_COMMITTED, Connection.TRANSACTION_REPEATABLE_READ}) {
            reader.setAutoCommit(false); reader.setTransactionIsolation(level);
            int first = read(reader);
            writer.createStatement().executeUpdate("update p set cents = cents + 1");
            System.out.println(read(reader) - first); reader.commit();
        }
    }
}
static int read(Connection c) throws SQLException { var r = c.createStatement().executeQuery("select cents from p"); r.next(); return r.getInt(1); }
// prints 1
// prints 0
```
With READ COMMITTED, the same query gave two answers inside one transaction (a non-repeatable read). With REPEATABLE READ, the reader keeps its picture from the beginning. Neither prevents a lost update when two people read, calculate and write back; for that you need a version or a lock. Raise the level only for the method that needs it: `@Transactional(isolation = …)`.

### Two users update the same row. What do you do?
```java
@Entity(name = "Account") static class Account { @Id Long id = 1L; int cents = 100; @Version int version; }
void main() {
    try (var emf = db(Account.class)) {
        emf.runInTransaction(em -> em.persist(new Account()));
        Account anna = emf.callInTransaction(em -> em.find(Account.class, 1L)), ben = emf.callInTransaction(em -> em.find(Account.class, 1L));   // both see 100
        anna.cents = 50; emf.runInTransaction(em -> em.merge(anna));
        ben.cents = 70;
        try { emf.runInTransaction(em -> em.merge(ben)); }
        catch (OptimisticLockException e) { System.out.println("Ben must reload"); }                     // prints Ben must reload
        int rows = emf.callInTransaction(em -> em.createQuery("update Account set cents = cents - 80 where id = 1 and cents >= 80").executeUpdate());
        System.out.println(rows);                                                                        // prints 0
    }
}
```
Without `@Version`, Ben would have overwritten Anna's change, and 50 cents would be gone without a trace. For a web form, send the version to the page and back, or the check covers only the few milliseconds of the request. The last statement is the best for simple counters: the condition and the change are one step, and 0 rows mean "not enough money".

### One transaction over two databases?
```java
void main() {
    var ds = new DriverManagerDataSource(url()); var orders = new JdbcTemplate(ds);
    orders.execute("create table orders(id int)"); orders.execute("create table outbox(id identity, message varchar(50), sent boolean default false)");
    new TransactionTemplate(new DataSourceTransactionManager(ds)).executeWithoutResult(s -> {   // one database, one transaction
        orders.update("insert into orders values(42)");
        orders.update("insert into outbox(message) values('OrderPlaced 42')");
    });
    for (var row : orders.queryForList("select id, message from outbox where sent = false")) {  // a separate job, may repeat
        System.out.println("send " + row.get("MESSAGE"));                                       // prints send OrderPlaced 42
        orders.update("update outbox set sent = true where id = ?", row.get("ID"));
    }
}
```
The order and the message are saved together or not at all. If the job crashes after sending and before marking, the message goes out twice, so the receiver has to ignore repeats. The naive way, saving and then calling the other system, loses the second step whenever the process dies in between.

### A query is slow. What do you do?
```java
void main() {
    var jdbc = new JdbcTemplate(new DriverManagerDataSource(url()));
    jdbc.execute("create table orders as select x as id, mod(x, 1000) as customer_id from system_range(1, 20000)");
    String q = "explain select id from orders where customer_id = 5";
    System.out.println(jdbc.queryForObject(q, String.class).contains("tableScan"));      // prints true
    jdbc.execute("create index ix_customer on orders(customer_id)");
    System.out.println(jdbc.queryForObject(q, String.class).contains("IX_CUSTOMER"));    // prints true
}
```
Measure first, and change one thing at a time. The plan shows a full table scan before, and the index after. If the plan is good and it is still slow, look at how **often** the query runs, how many rows it returns, and whether it waits for a lock. Things that switch an index off: `upper(name) = …`, `like '%x'`, and comparing a text column with a number.

### How do derived query methods work?
```java
@Entity(name = "Orders") static class Orders { @Id @GeneratedValue Long id; String status; int cents; Orders() { } Orders(String s, int c) { status = s; cents = c; } }
interface Repo extends JpaRepository<Orders, Long> {
    List<Orders> findByStatusAndCentsGreaterThanOrderByCentsDesc(String status, int cents);
    boolean existsByStatus(String status);
    long countByStatusIn(Collection<String> status);
}
void main() {
    try (var emf = db(Orders.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        var r = repo(em, Repo.class); r.saveAll(List.of(new Orders("NEW", 5), new Orders("NEW", 50), new Orders("NEW", 90), new Orders("PAID", 70)));
        System.out.println(r.findByStatusAndCentsGreaterThanOrderByCentsDesc("NEW", 10).stream().map(o -> o.cents).toList()); // prints [90, 50]
        System.out.println(r.existsByStatus("LOST") + " " + r.countByStatusIn(List.of("NEW", "PAID")));                       // prints false 4
        em.getTransaction().commit();
    }
}
```
A misspelled field, such as `findByStatuss`, stops the application at start-up and not at the first call. The first method is already hard to read; from about two conditions on, `@Query` with a good name is better. For "is there one?", use `existsBy…` rather than counting or loading.

### `@Query` with JPQL or native SQL?
```java
@Entity(name = "Sale") static class Sale { @Id @GeneratedValue Long id; String city; int cents; Sale() { } Sale(String c, int n) { city = c; cents = n; } }
interface Sales extends JpaRepository<Sale, Long> {
    @Query("select sum(s.cents) from Sale s where s.city = :city") Long total(@Param("city") String city);
    @Query(value = "select city from (select city, rank() over (order by sum(cents) desc) r from sale group by city) where r = 1", nativeQuery = true) String best();
}
void main() {
    try (var emf = db(Sale.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        var r = repo(em, Sales.class); r.saveAll(List.of(new Sale("Pune", 5), new Sale("Pune", 6), new Sale("Delhi", 9)));
        System.out.println(r.total("Pune") + " " + r.best());   // prints 11 Pune
        em.getTransaction().commit();
    }
}
```
JPQL is checked at start-up; native SQL only when it runs, so cover it with a test on the real database. Hibernate 6 and later understand window functions in HQL too, so native SQL is needed less often than it was. An `UPDATE` or `DELETE` needs `@Modifying`.

### Interface projection vs DTO projection?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name; String cv; Person() { } Person(String n) { name = n; cv = "long text"; } }
interface NameOnly { String getName(); }
record PersonName(String name) { }
interface People extends JpaRepository<Person, Long> { List<NameOnly> findByNameStartingWith(String s); List<PersonName> findByName(String s); }
void main() {
    try (var emf = db(Person.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin(); var r = repo(em, People.class); r.save(new Person("Asha")); em.flush(); sql();
        System.out.println(r.findByNameStartingWith("A").getFirst().getName() + " " + r.findByName("Asha"));  // prints Asha [PersonName[name=Asha]]
        System.out.println(sql().stream().noneMatch(q -> q.contains("cv")));                                  // prints true
        em.getTransaction().commit();
    }
}
```
The SQL never mentions the long `cv` column. Nothing is tracked either, so there is less memory and no dirty checking. For a list page, this is often the largest and easiest gain. A trap: an interface with `@Value("#{target.…}")` loads the whole entity again.

### How do you build a search with optional filters?
```java
import org.springframework.data.jpa.domain.Specification;
@Entity(name = "Car") static class Car { @Id @GeneratedValue Long id; String brand; int price; Car() { } Car(String b, int p) { brand = b; price = p; } }
interface Cars extends JpaRepository<Car, Long>, JpaSpecificationExecutor<Car> { }
static Specification<Car> search(String brand, Integer max) {
    Specification<Car> s = (car, q, cb) -> cb.conjunction();                                 // "always true"
    if (brand != null) s = s.and((car, q, cb) -> cb.equal(car.get("brand"), brand));
    if (max != null)   s = s.and((car, q, cb) -> cb.le(car.get("price"), max));
    return s;
}
void main() {
    try (var emf = db(Car.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin(); var r = repo(em, Cars.class); r.saveAll(List.of(new Car("Audi", 40), new Car("Audi", 60), new Car("Fiat", 20)));
        System.out.println(r.count(search("Audi", 50)) + " " + r.count(search(null, 50)) + " " + r.count(search(null, null))); // prints 1 2 3
        em.getTransaction().commit();
    }
}
```
Only the filters that are set reach the SQL, so the database can choose the best index each time. A fixed query with `(:brand is null or …)` has a single plan for all cases, which is often a poor one. And never build the text by joining strings.

### What does `save()` do?
```java
@Entity(name = "Country") static class Country { @Id String code; String name; Country() { } Country(String c, String n) { code = c; name = n; } }
interface Countries extends JpaRepository<Country, String> { }
void main() {
    try (var emf = db(Country.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        var given = new Country("IN", "India");
        var saved = repo(em, Countries.class).save(given); em.flush();
        System.out.println(given == saved);                                                              // prints false
        System.out.println(sql().stream().map(q -> q.substring(0, 6)).toList());                         // prints [select, insert]
        em.getTransaction().commit();
    }
}
```
The id was already set, so Spring Data thought the row existed and called `merge`: one useless SELECT and a different object as the result. That is why you should always go on with the **returned** object. For an import of 100,000 rows with own ids, implement `Persistable`, and the SELECTs disappear.

### How do you fill in "created by" and "created at"?
```java
@MappedSuperclass static abstract class Audited {
    Instant createdAt, updatedAt;
    @PrePersist void created() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void updated() { updatedAt = Instant.now(); }
}
@Entity(name = "Note") static class Note extends Audited { @Id @GeneratedValue Long id; String text; }
void main() {
    try (var emf = db(Note.class)) {
        Long id = emf.callInTransaction(em -> { var n = new Note(); n.text = "a"; em.persist(n); return n.id; });
        emf.runInTransaction(em -> em.find(Note.class, id).text = "b");
        var n = emf.callInTransaction(em -> em.find(Note.class, id));
        System.out.println(n.createdAt != null && n.updatedAt.isAfter(n.createdAt)); // prints true
    }
}
```
This is what Spring's auditing does for you: `@CreatedDate`, `@LastModifiedDate`, an `AuditingEntityListener`, and an `AuditorAware` bean that returns the name of the logged-in user. Neither notices bulk updates or changes made directly in SQL. If that matters, use a database trigger.

### What does `@Transactional(readOnly = true)` give you?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name = "Asha"; }
void main() {
    try (var emf = db(Person.class)) {
        Long id = emf.callInTransaction(em -> { var p = new Person(); em.persist(p); return p.id; });
        emf.runInTransaction(em -> { em.unwrap(org.hibernate.Session.class).setDefaultReadOnly(true); em.find(Person.class, id).name = "changed"; });
        System.out.println(emf.callInTransaction(em -> em.find(Person.class, id)).name); // prints Asha
    }
}
```
The change was dropped without a message: useful as an optimisation, unpleasant if somebody writes in a read-only method by mistake. It is not a security feature. A good habit: `readOnly = true` on the service class, and plain `@Transactional` on the methods that write.

### How do you change the schema safely?
```sql
-- V7__split_name.sql       first release: only add
ALTER TABLE person ADD (first_name VARCHAR2(50), last_name VARCHAR2(50));

-- V8__copy_names.sql       in small portions for a large table
UPDATE person SET first_name = SUBSTR(name, 1, INSTR(name || ' ', ' ') - 1) WHERE first_name IS NULL;

-- V9__drop_name.sql        a later release, when no old version is running any more
ALTER TABLE person DROP COLUMN name;
```
During a rolling update, the old and the new version of the program run side by side, so the schema must suit both. That is the reason for three steps. It also means you can go back one version at any time. Never edit a script that has already run: Flyway compares checksums and refuses to start. Correct a mistake with a new script.
