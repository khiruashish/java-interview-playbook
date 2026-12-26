### `SessionFactory` and `Session` vs `EntityManagerFactory` and `EntityManager`?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name = "Asha"; }
void main() {
    try (EntityManagerFactory emf = new PersistenceConfiguration("demo")          // once for the application
            .managedClass(Person.class)
            .property(PersistenceConfiguration.JDBC_URL, url())
            .property(PersistenceConfiguration.SCHEMAGEN_DATABASE_ACTION, "create")
            .createEntityManagerFactory()) {
        Long id = emf.callInTransaction(em -> { var p = new Person(); em.persist(p); return p.id; });
        try (var a = emf.createEntityManager(); var b = emf.createEntityManager()) {     // one for each piece of work
            System.out.println(a.find(Person.class, id) == a.find(Person.class, id));    // prints true
            System.out.println(a.find(Person.class, id) == b.find(Person.class, id));    // prints false
        }
        System.out.println(emf.unwrap(org.hibernate.SessionFactory.class) != null);      // prints true
    }
}
```
This is all standard Jakarta Persistence 3.2: `PersistenceConfiguration` replaces `persistence.xml`, and `callInTransaction` begins, commits, rolls back and closes. The factory reads all mappings, which takes seconds in a real project, so build it once. An entity manager is cheap: a small notebook of the objects it loaded. The last line shows that Hibernate's `SessionFactory` is the same object behind the standard interface. In the other examples, `db(…)` does this set-up.

### Is `Session` or `EntityManager` thread-safe?
```java
@Entity(name = "Hit") static class Hit { @Id @GeneratedValue Long id; }
void main() {
    try (var emf = db(Hit.class)) {
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 20; i++) pool.submit(() -> emf.runInTransaction(em -> em.persist(new Hit())));   // own entity manager each
        }
        long n = emf.callInTransaction(em -> em.createQuery("select count(h) from Hit h", Long.class).getSingleResult());
        System.out.println(n); // prints 20
    }
}
```
The factory is shared, and every task gets its own entity manager. Sharing one would mix up its internal maps and use one JDBC connection from several threads. In Spring you inject an `EntityManager` into a singleton, and that looks like sharing. It is a proxy, which finds the right one for the current thread.

### `getCurrentSession()` vs `openSession()`?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; }
void main() {
    try (var emf = db(Person.class)) {
        var em = emf.createEntityManager();                       // like openSession(): you close it
        try { System.out.println(em.isOpen()); } finally { em.close(); }                                       // prints true
        System.out.println(em.isOpen());                                                                       // prints false
        System.out.println(emf.callInTransaction(e -> e.getTransaction().isActive()).toString());              // prints true
        try { emf.unwrap(org.hibernate.SessionFactory.class).getCurrentSession(); }
        catch (org.hibernate.HibernateException e) { System.out.println("no context configured"); }            // prints no context configured
    }
}
```
"Current" needs someone who decides what the current one is: Spring or a JTA server. In standard code, a container gives you that one through `@PersistenceContext EntityManager em`; Spring does the same, and also accepts it in the constructor. A write outside a transaction gives `TransactionRequiredException`, which nearly always means a missing `@Transactional`.

### `find`/`get` vs `getReference`/`load`?
```java
@Entity(name = "Dept") static class Dept { @Id Long id; Dept() { } Dept(long i) { id = i; } }
@Entity(name = "Emp") static class Emp { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Dept dept; }
void main() {
    try (var emf = db(Dept.class, Emp.class)) {
        emf.runInTransaction(em -> em.persist(new Dept(1))); sql();
        emf.runInTransaction(em -> { var e = new Emp(); e.dept = em.getReference(Dept.class, 1L); em.persist(e); });
        System.out.println(sql().stream().filter(q -> q.startsWith("select") && q.contains("Dept")).count());   // prints 0
        emf.runInTransaction(em -> System.out.println(em.find(Dept.class, 99L)));                                         // prints null
        emf.runInTransaction(em -> { try { Hibernate.initialize(em.getReference(Dept.class, 99L)); } catch (EntityNotFoundException e) { System.out.println("missing"); } }); // prints missing
    }
}
```
To store the employee, only the department's number was needed, so no SELECT was sent. That is what `getReference` is for. If you need the data or are not sure the row exists, use `find`. The exception is the standard `EntityNotFoundException`. A foreign key in the database is then your safety net against a wrong number.

### HQL vs Criteria vs native SQL?
```java
@Entity(name = "Emp") static class Emp { @Id @GeneratedValue Long id; String name; int pay; Emp() { } Emp(String n, int p) { name = n; pay = p; } }
void main() {
    try (var emf = db(Emp.class)) {
        emf.runInTransaction(em -> { em.persist(new Emp("Asha", 70)); em.persist(new Emp("Li", 40)); });
        emf.runInTransaction(em -> {
            System.out.println(em.createQuery("select e.name from Emp e where e.pay > :min", String.class).setParameter("min", 50).getSingleResult());   // prints Asha
            var cb = em.getCriteriaBuilder(); var q = cb.createQuery(String.class); var e = q.from(Emp.class);
            System.out.println(em.createQuery(q.select(e.get("name")).where(cb.gt(e.get("pay"), 50))).getSingleResult());                             // prints Asha
            System.out.println(em.createNativeQuery("select name from Emp where pay > ?", String.class).setParameter(1, 50).getSingleResult());       // prints Asha
        });
    }
}
```
Three ways to the same row. HQL reads best. Criteria is built from pieces, which helps if the user may fill in any of ten search fields; use the generated metamodel (`Emp_.pay`) so that the compiler finds a wrong name. Native SQL is for hints, `CONNECT BY` and other special features.

### `setMaxResults` vs `setFetchSize`?
```java
@Entity(name = "Item") static class Item { @Id @GeneratedValue Long id; }
void main() {
    try (var emf = db(Item.class)) {
        emf.runInTransaction(em -> { for (int i = 0; i < 100; i++) em.persist(new Item()); }); sql();
        emf.runInTransaction(em -> System.out.println(em.createQuery("select i from Item i order by id", Item.class).setMaxResults(10).getResultList().size()));   // prints 10
        System.out.println(sql().getFirst().contains("fetch first"));                                                               // prints true
        emf.runInTransaction(em -> System.out.println(em.createQuery("select i from Item i", Item.class).setHint("org.hibernate.fetchSize", 10).getResultList().size()));                // prints 100
    }
}
```
The first changes the SQL and the result. The second changes nothing you can see: all 100 rows came, only in portions of ten. The standard has no method for it, so it is passed as a hint. A picture: `setMaxResults` is how many boxes you order, and `setFetchSize` is how many the driver carries at once.

### What is a named query for?
```java
@Entity(name = "Emp") @NamedQuery(name = "Emp.rich", query = "from Emp where pay > :min") static class Emp { @Id @GeneratedValue Long id; int pay = 90; }
@Entity(name = "Bad") @NamedQuery(name = "Bad.q", query = "from Bad where salary > 1") static class Bad { @Id Long id; }
void main() {
    try (var emf = db(Emp.class)) {
        emf.runInTransaction(em -> em.persist(new Emp()));
        emf.runInTransaction(em -> System.out.println(em.createNamedQuery("Emp.rich", Emp.class).setParameter("min", 50).getResultList().size())); // prints 1
    }
    try { db(Bad.class); } catch (RuntimeException e) { System.out.println("found at start-up"); }                              // prints found at start-up
}
```
`Bad` has no field `salary`, and the application refused to start. A query inside a method would fail only when a user gets there. With Spring Data, `@Query` on a repository method gives the same early check and keeps the query next to its use, so named queries have become rare.

### Is Hibernate safe from SQL injection?
```java
@Entity(name = "Users") static class Users { @Id @GeneratedValue Long id; String name; Users() { } Users(String n) { name = n; } }
void main() {
    try (var emf = db(Users.class)) {
        emf.runInTransaction(em -> { em.persist(new Users("asha")); em.persist(new Users("ravi")); });
        String input = "x' or '1'='1";
        emf.runInTransaction(em -> {
            System.out.println(em.createQuery("select u from Users u where name = '" + input + "'", Users.class).getResultList().size());                     // prints 2
            System.out.println(em.createQuery("select u from Users u where name = :n", Users.class).setParameter("n", input).getResultList().size());         // prints 0
        });
    }
}
```
The attack works in HQL just as in SQL: the first query returned every user. "We use Hibernate, so we are safe" is therefore a wrong answer. Bind every value, and check names of sort columns against a list, because they cannot be bound.

### How does dirty checking work?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name = "Asha"; String city = "Pune"; }
@Entity(name = "Slim") @DynamicUpdate static class Slim { @Id @GeneratedValue Long id; String name = "Asha"; String city = "Pune"; }
void main() {
    try (var emf = db(Person.class, Slim.class)) {
        emf.runInTransaction(em -> { em.persist(new Person()); em.persist(new Slim()); }); sql();
        emf.runInTransaction(em -> { em.createQuery("select p from Person p", Person.class).getSingleResult().city = "Goa"; em.createQuery("select s from Slim s", Slim.class).getSingleResult().city = "Goa"; });
        sql().stream().filter(q -> q.startsWith("update")).forEach(System.out::println);
        // prints update Person set city=?,name=? where id=?
        // prints update Slim set city=? where id=?
    }
}
```
Nobody called save. Hibernate compared each object with the copy taken when it was loaded. The full UPDATE is the default because one fixed statement can be reused and batched; `@DynamicUpdate` helps with wide tables. The comparison costs time: 10,000 loaded entities are checked at each flush, so read-only work should use DTOs.

### When does a flush happen?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name = "Asha"; }
static long count(EntityManager em) { return em.createQuery("select count(p) from Person p", Long.class).getSingleResult(); }
void main() {
    try (var emf = db(Person.class); var em = emf.createEntityManager()) {
        em.getTransaction().begin();
        em.persist(new Person()); sql();
        System.out.println(count(em) + " " + sql().stream().map(q -> q.substring(0, 6)).toList());   // prints 1 [insert, select]
        em.getTransaction().rollback();
        System.out.println(count(em));                                                               // prints 0
    }
}
```
Hibernate sent the INSERT just before the SELECT, or the count would have been wrong. The rollback removed it again: flushed is not committed. A result of this is that a constraint error may appear at a harmless-looking query, or only at the commit, far from the line that caused it. Call `em.flush()` when you want it at a certain place.

### `persist` vs `merge`?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name; }
void main() {
    try (var emf = db(Person.class)) {
        var p = new Person(); p.name = "Asha";
        emf.runInTransaction(em -> em.persist(p));                     // p is detached from here on
        p.name = "Ravi";
        emf.runInTransaction(em -> {
            var managed = em.merge(p);
            System.out.println((managed == p) + " " + em.contains(p) + " " + em.contains(managed)); // prints false false true
            p.name = "lost"; managed.name = "Li";
        });
        System.out.println(emf.callInTransaction(em -> em.find(Person.class, p.id)).name);                 // prints Li
        try { emf.runInTransaction(em -> em.persist(p)); } catch (PersistenceException e) { System.out.println("already has an id"); } // prints already has an id
    }
}
```
Changing `p` after the merge had no effect: work with the object `merge` returns. One more danger: `merge` copies **all** fields, also those that are null because the web form did not send them, and so deletes data. Safer: load the entity and set only what the user may change.

### What about `save`, `update` and `saveOrUpdate`?
```java
void main() {
    var names = Arrays.stream(org.hibernate.Session.class.getMethods()).map(java.lang.reflect.Method::getName).collect(Collectors.toSet());
    for (String m : List.of("save", "saveOrUpdate", "delete", "persist", "merge", "remove")) System.out.println(m + " " + names.contains(m));
}
// prints save false
// prints saveOrUpdate false
// prints delete false
// prints persist true
// prints merge true
// prints remove true
```
This looked at the real interface of Hibernate 7. For old code: `save` returned the id at once, `update` tied a detached object to the session and failed if that row was already loaded, and `saveOrUpdate` chose between the two. When you migrate, `save` becomes `persist`, and `update` and `saveOrUpdate` become `merge`, with its different result.

### Does a bulk HQL update change loaded entities?
```java
@Entity(name = "Emp") static class Emp { @Id @GeneratedValue Long id; int pay = 100; }
void main() {
    try (var emf = db(Emp.class)) {
        emf.runInTransaction(em -> em.persist(new Emp()));
        emf.runInTransaction(em -> {
            var e = em.createQuery("select e from Emp e", Emp.class).getSingleResult();
            em.createQuery("update Emp set pay = pay + 10").executeUpdate();
            System.out.println(e.pay);      // prints 100
            em.refresh(e);
            System.out.println(e.pay);      // prints 110
        });
    }
}
```
One statement for all rows is far quicker than loading and changing each. But the entity manager does not know what happened. If you now changed `e` without the refresh, the full UPDATE would write the old 100 back. A bulk update also skips `@PreUpdate`, cascades, and the version number, unless you write `update versioned Emp …`.

### How do you insert 100,000 rows?
```java
@Entity(name = "Item") static class Item { @Id @GeneratedValue(strategy = GenerationType.SEQUENCE) Long id; }
void main() {
    try (var emf = db(Item.class)) {
        statements(emf);
        emf.runInTransaction(em -> {
            em.unwrap(org.hibernate.Session.class).setJdbcBatchSize(50);   // or the setting hibernate.jdbc.batch_size
            for (int i = 1; i <= 1000; i++) { em.persist(new Item()); if (i % 50 == 0) { em.flush(); em.clear(); } }
        });
        System.out.println(statements(emf) < 100); // prints true
    }
}
```
A thousand rows with fewer than 100 statements: ids are fetched in blocks of 50, and so are the inserts sent. Without `clear()`, the session holds all 100,000 objects and checks each one at every flush, so it gets slower and slower and finally runs out of memory. For millions of rows, use the database's own loader, such as SQL*Loader or `COPY`.

### What does an entity class need?
```java
@Entity(name = "Good") static class Good {
    @Id @GeneratedValue private Long id;
    private String name;
    protected Good() { }                              // for Hibernate
    Good(String name) { this.name = name; }           // for you
}
void main() {
    try (var emf = db(Good.class)) {
        emf.runInTransaction(em -> em.persist(new Good("Asha")));
        System.out.println(emf.callInTransaction(em -> em.createQuery("select g from Good g", Good.class).getSingleResult()).name); // prints Asha
    }
}
```
Hibernate creates the object with the empty constructor and then sets the fields by reflection. Making it `protected` tells people to use the other one. Placing `@Id` on the field, as here, means all annotations go on fields; mixing fields and getters leads to confusing errors. A record cannot be an entity, but it can be an `@Embeddable` or a query result.

### Inheritance strategies?
```java
@Entity(name = "Pay") @Inheritance(strategy = InheritanceType.SINGLE_TABLE) static abstract class Pay { @Id @GeneratedValue Long id; }
@Entity(name = "Card") static class Card extends Pay { String number = "42"; }
@Entity(name = "Cash") static class Cash extends Pay { int notes = 3; }
void main() {
    try (var emf = db(Pay.class, Card.class, Cash.class)) {
        emf.runInTransaction(em -> { em.persist(new Card()); em.persist(new Cash()); }); sql();
        System.out.println(emf.callInTransaction(em -> em.createQuery("select p from Pay p", Pay.class).getResultList()).size());   // prints 2
        String q = sql().getFirst();
        System.out.println(q.contains("DTYPE") + " " + q.contains("join"));                            // prints true false
    }
}
```
A single table with a column that names the type: the fastest, but `number` must allow null, because cash rows have none. `JOINED` keeps the tables clean and joins for each level. With `TABLE_PER_CLASS`, a query on the parent unites all tables. Start with `SINGLE_TABLE`. If the types only share fields such as `createdAt`, use `@MappedSuperclass`.

### How should you map one-to-many?
```java
@Entity(name = "A") static class A { @Id @GeneratedValue Long id; @OneToMany List<Child> children = new ArrayList<>(); }                       // no mappedBy
@Entity(name = "B") static class B { @Id @GeneratedValue Long id; @OneToMany(mappedBy = "parent") List<Child> children = new ArrayList<>(); }
@Entity(name = "Child") static class Child { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) B parent; }
void main() {
    try (var emf = db(A.class, B.class, Child.class)) {
        var tables = emf.callInTransaction(em -> em.createNativeQuery("select table_name from information_schema.tables where table_schema = 'PUBLIC' and table_name not like 'HTE%' order by 1", String.class).getResultList());
        System.out.println(tables); // prints [A, A_CHILD, B, CHILD]
    }
}
```
`A` got an extra table `A_CHILD`, which nobody wanted, and each child costs two inserts. `B` uses the foreign key in `CHILD`. Ask as well whether you need the list at all: a customer with a million orders should have no `orders` collection, just a paged query.

### How should you map many-to-many?
```java
@Entity(name = "Tag") static class Tag { @Id Long id; Tag() { } Tag(long i) { id = i; } }
@Entity(name = "WithList") static class WithList { @Id Long id = 1L; @ManyToMany List<Tag> tags = new ArrayList<>(); }
@Entity(name = "WithSet") static class WithSet { @Id Long id = 1L; @ManyToMany Set<Tag> tags = new HashSet<>(); }
void main() {
    try (var emf = db(Tag.class, WithList.class, WithSet.class)) {
        emf.runInTransaction(em -> { var a = new WithList(); var b = new WithSet(); em.persist(a); em.persist(b);
            for (long i = 1; i <= 4; i++) { var t = new Tag(i); em.persist(t); a.tags.add(t); b.tags.add(t); } }); sql();
        emf.runInTransaction(em -> em.find(WithList.class, 1L).tags.removeIf(t -> t.id == 1));
        System.out.println(sql().stream().filter(q -> q.startsWith("insert")).count());   // prints 3
        emf.runInTransaction(em -> em.find(WithSet.class, 1L).tags.removeIf(t -> t.id == 1));
        System.out.println(sql().stream().filter(q -> q.startsWith("insert")).count());   // prints 0
    }
}
```
Taking one of four tags off the list deleted all link rows and wrote three of them again. With a set, it was one DELETE. In practice, links soon need a date or a role, so many teams create an entity such as `Enrolment` from the start, with two `@ManyToOne`.

### Why is a `@OneToOne` sometimes loaded anyway?
```java
@Entity(name = "Users") static class Users { @Id @GeneratedValue Long id; @OneToOne(mappedBy = "user", fetch = FetchType.LAZY) Profile profile; }
@Entity(name = "Profile") static class Profile { @Id Long id; @MapsId @OneToOne(fetch = FetchType.LAZY) Users user; }
void main() {
    try (var emf = db(Users.class, Profile.class)) {
        emf.runInTransaction(em -> { for (int i = 0; i < 3; i++) em.persist(new Users()); }); statements(emf);
        emf.runInTransaction(em -> em.createQuery("select u from Users u", Users.class).getResultList());
        System.out.println(statements(emf)); // prints 4
    }
}
```
Three users, and three extra queries, despite `LAZY`. Hibernate must put either `null` or a proxy into `profile`, and only the other table knows which. The remedy: drop the field on this side. As the profile has the same id as the user (`@MapsId`), `find(Profile.class, user.id)` gets it when you need it.

### How do you write `equals` and `hashCode` for an entity?
```java
@Entity(name = "Bad") static class Bad { @Id @GeneratedValue Long id; public boolean equals(Object o) { return o instanceof Bad b && Objects.equals(id, b.id); } public int hashCode() { return Objects.hash(id); } }
@Entity(name = "Good") static class Good { @Id @GeneratedValue Long id; public boolean equals(Object o) { return this == o || o instanceof Good g && id != null && id.equals(g.id); } public int hashCode() { return Good.class.hashCode(); } }
void main() {
    try (var emf = db(Bad.class, Good.class)) {
        var bad = new Bad(); var good = new Good(); var a = new HashSet<>(List.of(bad)); var b = new HashSet<>(List.of(good));
        emf.runInTransaction(em -> { em.persist(bad); em.persist(good); });          // now they get their ids
        System.out.println(a.contains(bad) + " " + b.contains(good));         // prints false true
    }
}
```
The id changed from null to 1, and so did the hash of `Bad`, and its set no longer finds it. A constant hash looks strange, but is correct, and collections of entities are small. Use `instanceof` rather than `getClass()`, because a lazy proxy is a subclass. Do not let Lombok's `@Data` write these methods: it includes all fields and even loads collections.

### How do you make an entity read-only?
```java
@Entity(name = "Country") @Immutable static class Country { @Id String code = "IN"; String name = "India"; }
void main() {
    try (var emf = db(Country.class)) {
        emf.runInTransaction(em -> em.persist(new Country()));
        emf.runInTransaction(em -> em.find(Country.class, "IN").name = "changed");
        System.out.println(emf.callInTransaction(em -> em.find(Country.class, "IN")).name); // prints India
    }
}
```
No error, simply no update. Inserting and deleting still work. Good for reference data and for entities mapped to a database **view**. Because Hibernate keeps no comparison copy, it saves memory as well. For a single column, use `@Column(updatable = false)`, for example on `created_at`.

### How do you fix N+1?
```java
@Entity(name = "Author") static class Author { @Id @GeneratedValue Long id; @OneToMany(mappedBy = "author") @BatchSize(size = 10) List<Book> books = new ArrayList<>(); }
@Entity(name = "Book") static class Book { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Author author; }
record Row(Long author, Long books) { }
void main() {
    try (var emf = db(Author.class, Book.class)) {
        emf.runInTransaction(em -> { for (int i = 0; i < 10; i++) { var a = new Author(); em.persist(a); var b = new Book(); b.author = a; em.persist(b); } }); statements(emf);
        emf.runInTransaction(em -> em.createQuery("select a from Author a", Author.class).getResultList().forEach(a -> a.books.size()));
        System.out.println("batch size: " + statements(emf));   // prints batch size: 2
        emf.runInTransaction(em -> em.createQuery("select new Row(a.id, count(b)) from Author a left join a.books b group by a.id", Row.class));
        var rows = emf.callInTransaction(em -> em.createQuery("select a.id, count(b) from Author a left join a.books b group by a.id", Row.class).getResultList());
        System.out.println("dto: " + rows.size() + " rows, " + statements(emf)); // prints dto: 10 rows, 1
    }
}
```
With `@BatchSize`, the first access loads the books of ten authors at once, so 11 queries became 2, and no query had to be changed. Setting `hibernate.default_batch_fetch_size` does that for the whole application, a cheap safety net. If you only need the number of books, do not load them: the DTO query counts in the database.

### `JOIN FETCH` with pagination?
```java
@Entity(name = "Author") static class Author { @Id @GeneratedValue Long id; @OneToMany(mappedBy = "author") List<Book> books = new ArrayList<>(); }
@Entity(name = "Book") static class Book { @Id @GeneratedValue Long id; @ManyToOne(fetch = FetchType.LAZY) Author author; }
void main() {
    try (var emf = db(Author.class, Book.class)) {
        emf.runInTransaction(em -> { for (int i = 0; i < 20; i++) { var a = new Author(); em.persist(a); for (int j = 0; j < 3; j++) { var b = new Book(); b.author = a; em.persist(b); } } }); sql();
        emf.runInTransaction(em -> {
            var page = em.createQuery("select a from Author a join fetch a.books order by a.id", Author.class).setMaxResults(5).getResultList();
            System.out.println(page.size() + " authors, " + page.stream().mapToInt(a -> a.books.size()).sum() + " books");   // prints 5 authors, 15 books
        });
        System.out.println(sql().getFirst().contains("from (select a1_0.id from Author"));                                   // prints true
        emf.runInTransaction(em -> {                                                     // the way that works on every version
            var ids = em.createQuery("select a.id from Author a order by a.id", Long.class).setMaxResults(5).getResultList();
            System.out.println(em.createQuery("select a from Author a join fetch a.books where a.id in :ids order by a.id", Author.class).setParameter("ids", ids).getResultList().size()); // prints 5
        });
    }
}
```
The problem: five **rows** are not five **authors**, so a simple limit would cut an author's books off. Up to 7.1, Hibernate therefore read all 60 rows and paged in memory, which can exhaust a server. Version 7.4 first picks five author ids in a subquery and then joins the books. Most projects still run an older version, so know the two-step way, and check the SQL of yours.

### What does the query cache store?
```java
// not run: needs a cache provider
List<Country> all = em.createQuery("select c from Country c where active = true", Country.class)
        .setCacheable(true)                        // and hibernate.cache.use_query_cache=true
        .setCacheRegion("countries")
        .getResultList();
```
Stored is: "this query with these parameters gives the ids IN, FR, DE". The countries themselves come from the second-level cache. If they are not there, each id causes a query of its own, so the query cache alone can make things **slower**. One change to any country throws the entry away. It pays off for small, stable tables. Caching the finished result in the service with `@Cacheable` is often simpler.

### Cache concurrency strategies?
```java
// not run: needs hibernate-jcache and a provider
@Entity @Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE, region = "product")
class Product { … }

@Entity @Immutable @Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_ONLY)
class Country { … }
```
With `READ_WRITE`, an entry is locked while its row changes, and other sessions read from the database during that time. `NONSTRICT_READ_WRITE` only throws the entry away after the commit, so for a moment someone may read the old value. No strategy notices changes made outside Hibernate, by SQL scripts or other programs; for that, set an expiry time.

### What is `@Version` for?
```java
@Entity(name = "Doc") static class Doc { @Id Long id = 1L; String text = "a"; @Version int version; }
void main() {
    try (var emf = db(Doc.class)) {
        emf.runInTransaction(em -> em.persist(new Doc())); sql();
        emf.runInTransaction(em -> em.find(Doc.class, 1L).text = "b");
        System.out.println(sql().getLast());                                                   // prints update Doc set text=?,version=? where id=? and version=?
        System.out.println(emf.callInTransaction(em -> em.find(Doc.class, 1L)).version);                // prints 1
    }
}
```
The whole trick is in the `where`. If another transaction has raised the version, the UPDATE finds no row, and Hibernate throws. No lock is held while a user fills in a form for ten minutes. If a change to an order line should also count as a change of the order, lock the order with `OPTIMISTIC_FORCE_INCREMENT`.

### How do you see the SQL?
```yaml
logging.level:
  org.hibernate.SQL: debug                  # the statements
  org.hibernate.orm.jdbc.bind: trace        # the values of the parameters
spring.jpa.properties.hibernate:
  format_sql: true
  highlight_sql: true
```
Do not use `show_sql: true`: it writes to the console, past the logging system. Turn on the parameter values for a short time only, since they contain personal data. Better than reading logs is a test that fails when a page needs more than, say, five statements; the `Statistics` object gives you the number, as in the N+1 example.

### What is open-in-view?
```yaml
spring.jpa.open-in-view: false     # Boot's default is true, and it logs a warning at start-up
```
With `true`, the session lives until the JSON is written. A getter called by the JSON converter can then start a query, outside your service, where nobody looks. The connection is also held longer. After switching it off in an old project, expect several `LazyInitializationException`; each one shows a place that loaded data by accident. Fix them one by one with fetch joins or DTOs.

### What is ORM, and what does Hibernate give you over JDBC?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name; Person() { } Person(String n) { name = n; } }
void main() {
    try (var emf = db(Person.class)) {
        emf.runInTransaction(em -> em.persist(new Person("Asha")));                                          // insert
        emf.runInTransaction(em -> em.createQuery("select p from Person p", Person.class).getSingleResult().name = "Li"); // select + update
        System.out.println(emf.callInTransaction(em -> em.createQuery("select p from Person p", Person.class).getResultList()).getFirst().name); // prints Li
    }
}
```
The same in JDBC: three statements written by hand, setting and reading each column, and closing things in the right order, about 40 lines. The two worlds do not fit perfectly, though ("impedance mismatch"): tables know nothing of inheritance or object identity, and a harmless getter may run a query. ORM saves typing, not understanding.

### When would you not use Hibernate?
```java
record CityTotal(String city, long total) { }
void main() {
    var db = JdbcClient.create(new DriverManagerDataSource(url()));
    db.sql("create table sale(city varchar(20), cents int)").update(); db.sql("insert into sale values('Pune', 5), ('Pune', 6), ('Delhi', 9)").update();
    System.out.println(db.sql("select city, sum(cents) as total from sale group by city order by total desc").query(CityTotal.class).list());
    // prints [CityTotal[city=Pune, total=11], CityTotal[city=Delhi, total=9]]
}
```
A report has no objects to track, so plain SQL into a record is shorter and faster. A good rule: Hibernate for loading, changing and saving business objects; SQL for reading many rows. Both can work in the same transaction. If you mix them, `flush()` first, so the SQL sees what Hibernate has not yet written.

### Which annotations do you use most?
```java
@Entity(name = "Emp") @Table(name = "employees", indexes = @Index(name = "ix_email", columnList = "email", unique = true))
static class Emp {
    @Id @GeneratedValue Long id;
    @Column(nullable = false, length = 100) String email = "a@x.com";
    @Enumerated(EnumType.STRING) Status status = Status.ACTIVE;
    @Transient int score = 7;                                // not in the table
    enum Status { ACTIVE, LEFT }
}
void main() {
    try (var emf = db(Emp.class)) {
        var cols = emf.callInTransaction(em -> em.createNativeQuery("select column_name from information_schema.columns where table_name = 'EMPLOYEES' order by 1", String.class).getResultList());
        System.out.println(cols); // prints [EMAIL, ID, STATUS]
    }
}
```
`score` has no column. In Spring Boot, `firstName` becomes `first_name` by itself, so `@Column(name = …)` is seldom needed. `nullable` and `length` affect only the table Hibernate creates. If Flyway makes the tables, use `@NotBlank` and `@Size` for real checks.

### How is the primary key created?
```java
@Entity(name = "Seq") static class Seq { @Id @GeneratedValue(strategy = GenerationType.SEQUENCE) Long id; }
@Entity(name = "Ident") static class Ident { @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id; }
void main() {
    try (var emf = db(Seq.class, Ident.class)) {
        for (Supplier<Object> maker : List.<Supplier<Object>>of(Seq::new, Ident::new)) emf.runInTransaction(em -> {
            sql(); em.persist(maker.get()); System.out.println(sql().stream().map(q -> q.split(" ")[0]).toList());
        });
    }
}
// prints [select]
// prints [insert]
```
After `persist`, the sequence version had only asked for a number; its INSERT can wait and be sent in a batch. With `IDENTITY`, the row had to be written at once to learn the id. For UUIDs, take version 7 (`@UuidGenerator(style = VERSION_7)`): they grow with time, so the index stays compact, while random ones scatter all over it.

### How do you map a key made of several columns?
```java
@Embeddable record SeatId(String hall, int number) { }
@Entity(name = "Seat") static class Seat { @EmbeddedId SeatId id; String guest; Seat() { } Seat(SeatId i, String g) { id = i; guest = g; } }
void main() {
    try (var emf = db(Seat.class)) {
        emf.runInTransaction(em -> em.persist(new Seat(new SeatId("A", 7), "Asha")));
        System.out.println(emf.callInTransaction(em -> em.find(Seat.class, new SeatId("A", 7))).guest); // prints Asha
    }
}
```
A record fits well: it cannot change and has `equals` and `hashCode`. With `@IdClass`, the fields stand in the entity itself, so queries are a little shorter (`s.hall` in place of `s.id.hall`). For a new table, a generated id plus a unique constraint on `(hall, number)` is simpler, above all when other tables refer to it.

### How do you store an enum?
```java
enum Level { LOW, HIGH }
@Entity(name = "Task") static class Task { @Id @GeneratedValue Long id; Level byNumber = Level.HIGH; @Enumerated(EnumType.STRING) Level byName = Level.HIGH; }
void main() {
    try (var emf = db(Task.class)) {
        emf.runInTransaction(em -> em.persist(new Task()));
        var row = (Object[]) emf.callInTransaction(em -> em.createNativeQuery("select cast(byNumber as varchar), cast(byName as varchar) from Task").getSingleResult());
        System.out.println(Arrays.toString(row)); // prints [1, HIGH]
    }
}
```
If somebody adds `MEDIUM` between the two, the 1 in the database means `MEDIUM` from then on, and nobody gets an error. The name is safe against that, but not against renaming the constant. If the database already uses its own codes, such as `H` and `L`, write an `AttributeConverter`.

### `@Embeddable` vs `@Entity`?
```java
@Embeddable record Address(String street, String city) { }
@Entity(name = "Customer") static class Customer {
    @Id @GeneratedValue Long id;
    @Embedded Address home = new Address("Main St", "Pune");
    @Embedded @AttributeOverride(name = "street", column = @Column(name = "bill_street")) @AttributeOverride(name = "city", column = @Column(name = "bill_city")) Address billing = home;
}
void main() {
    try (var emf = db(Customer.class)) {
        emf.runInTransaction(em -> em.persist(new Customer()));
        System.out.println(emf.callInTransaction(em -> em.createQuery("select c from Customer c where home.city = 'Pune'", Customer.class).getSingleResult()).billing); // prints Address[street=Main St, city=Pune]
    }
}
```
One table, no join, and the code still has a proper `Address` type. Ask: would you ever look up an address by itself, or share it between customers? If not, it is a value and should be embedded. If all its columns are null, Hibernate gives you `null` in place of the object.

### What is a derived property?
```java
@Entity(name = "Line") static class Line { @Id @GeneratedValue Long id; int price = 20; int quantity = 3; @Formula("price * quantity") int total; }
void main() {
    try (var emf = db(Line.class)) {
        var line = new Line();
        emf.runInTransaction(em -> { em.persist(line); em.flush(); System.out.println(line.total); });                                           // prints 0
        System.out.println(emf.callInTransaction(em -> em.createQuery("select l from Line l where total > 50", Line.class).getSingleResult()).total);        // prints 60
    }
}
```
You can filter and sort by it, because it becomes part of the SQL. It is filled only on loading, so directly after `persist` it was 0. The text is SQL with column names, not HQL. If you do not need it in queries, a simple method `int total() { return price * quantity; }` is better and always current.

### How do you call a stored procedure?
```java
@Entity(name = "Dummy") static class Dummy { @Id Long id; }
void main() {
    try (var emf = db(Dummy.class)) {
        var result = emf.callInTransaction(em -> {
            em.createNativeQuery("create alias add_tax as 'int addTax(int c) { return c * 119 / 100; }'").executeUpdate();
            return em.createNativeQuery("select add_tax(1000)", Integer.class).getSingleResult();
        });
        System.out.println(result); // prints 1190
    }
}
// A procedure with an OUT parameter on Oracle:
//   var q = em.createStoredProcedureQuery("raise_salary")
//           .registerStoredProcedureParameter("p_id", Long.class, ParameterMode.IN)
//           .registerStoredProcedureParameter("p_new", BigDecimal.class, ParameterMode.OUT).setParameter("p_id", 7L);
//   q.execute();  var pay = (BigDecimal) q.getOutputParameterValue("p_new");
```
The runnable part uses a **function**, which you can call inside a SELECT; a **procedure** has OUT parameters and needs the second form. Entities already loaded do not notice what the procedure changed, so `refresh` them. In Spring, `SimpleJdbcCall` is a comfortable alternative.

### How do you store a value in a special format?
```java
@Converter static class ListConverter implements AttributeConverter<List<String>, String> {
    public String convertToDatabaseColumn(List<String> l) { return l == null ? null : String.join(",", l); }
    public List<String> convertToEntityAttribute(String s) { return s == null ? List.of() : List.of(s.split(",")); }
}
@Entity(name = "Post") static class Post { @Id @GeneratedValue Long id; @Convert(converter = ListConverter.class) List<String> tags = List.of("java", "sql"); }
void main() {
    try (var emf = db(Post.class)) {
        emf.runInTransaction(em -> em.persist(new Post()));
        System.out.println((Object) emf.callInTransaction(em -> em.createNativeQuery("select tags from Post").getSingleResult())); // prints java,sql
        System.out.println(emf.callInTransaction(em -> em.createQuery("select p from Post p", Post.class).getSingleResult()).tags.size());         // prints 2
    }
}
```
Other good uses: `Y`/`N` for a boolean, a money type, or encrypting a column. Its limits: you cannot search well for a single tag, and a comma inside a tag breaks it. If you need to search, use `@ElementCollection`, which makes a small table.

### What are entity life cycle callbacks?
```java
@Entity(name = "Person") static class Person {
    @Id @GeneratedValue Long id; String email = "ASHA@X.COM"; @Transient String domain;
    @PrePersist @PreUpdate void clean() { email = email.toLowerCase(); }
    @PostLoad void split() { domain = email.substring(email.indexOf('@') + 1); }
}
void main() {
    try (var emf = db(Person.class)) {
        emf.runInTransaction(em -> em.persist(new Person()));
        var p = emf.callInTransaction(em -> em.createQuery("select p from Person p", Person.class).getSingleResult());
        System.out.println(p.email + " " + p.domain); // prints asha@x.com x.com
    }
}
```
Do not call the `EntityManager` or another service from here; you are in the middle of a flush, and the result is undefined. For the same behaviour in many entities, put the methods into a listener class and use `@EntityListeners`. They do not run for bulk updates or changes made in SQL.

### What do `lock()`, `evict()` and `clear()` do?
```java
@Entity(name = "Stock") static class Stock { @Id Long id = 1L; int n = 5; }
void main() {
    try (var emf = db(Stock.class)) {
        emf.runInTransaction(em -> em.persist(new Stock())); sql();
        emf.runInTransaction(em -> { var x = em.find(Stock.class, 1L, LockModeType.PESSIMISTIC_WRITE); x.n--; });
        System.out.println(sql().getFirst().contains("for update"));                                // prints true
        emf.runInTransaction(em -> { var x = em.find(Stock.class, 1L); em.detach(x); x.n = 100; });
        System.out.println(emf.callInTransaction(em -> em.find(Stock.class, 1L)).n);                         // prints 4
    }
}
```
`for update` makes the next transaction wait until this one ends, so two buyers cannot both take the last item. Add a limit, `jakarta.persistence.lock.timeout`, or they may wait for a long time. `clear()` without a `flush()` before it throws away changes that were not yet written.

### Bag vs List vs Set?
```java
@Entity(name = "Quiz") static class Quiz {
    @Id Long id = 1L;
    @ElementCollection @OrderColumn List<String> questions = new ArrayList<>(List.of("first", "second"));
    @ElementCollection @OrderBy List<Integer> scores = new ArrayList<>(List.of(30, 10, 20));
}
void main() {
    try (var emf = db(Quiz.class)) {
        emf.runInTransaction(em -> em.persist(new Quiz()));
        emf.runInTransaction(em -> em.find(Quiz.class, 1L).questions.addFirst("zero"));
        emf.runInTransaction(em -> { var q = em.find(Quiz.class, 1L); System.out.println(q.questions + " " + new ArrayList<>(q.scores)); }); // prints [zero, first, second] [10, 20, 30]
    }
}
```
With `@OrderColumn`, the position is stored in its own column, so your order survives, but inserting at the front renumbers every row. `@OrderBy` stores nothing and sorts on loading. Without either, the database may return the rows in any order, even if it "always worked". Two bags fetched in one query give `MultipleBagFetchException`; use sets or two queries.

### Can you update an entity after the session closes?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name = "Asha"; String phone = "123"; }
record Form(String name) { }                                       // what the browser sent: no phone
void main() {
    try (var emf = db(Person.class)) {
        Long id = emf.callInTransaction(em -> { var p = new Person(); em.persist(p); return p.id; });
        var form = new Form("Ravi");
        emf.runInTransaction(em -> em.find(Person.class, id).name = form.name());     // load again and copy
        var p = emf.callInTransaction(em -> em.find(Person.class, id));
        System.out.println(p.name + " " + p.phone);                             // prints Ravi 123
    }
}
```
If the browser had sent a whole `Person` without a phone and you had merged it, the phone number would now be null. Loading again costs one query by primary key, which is almost nothing, and it decides in one place which fields may change.

### How do you get usage statistics?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; }
void main() {
    try (var emf = db(Person.class)) {
        var stats = emf.unwrap(org.hibernate.SessionFactory.class).getStatistics(); stats.clear();
        emf.runInTransaction(em -> { em.persist(new Person()); em.persist(new Person()); });
        emf.runInTransaction(em -> em.createQuery("select p from Person p", Person.class).getResultList());
        System.out.println(stats.getEntityInsertCount() + " " + stats.getEntityLoadCount() + " " + stats.getQueryExecutionCount() + " " + stats.getTransactionCount()); // prints 2 2 1 2
    }
}
```
The most useful check in a test: `assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3)`. It fails on the day somebody adds an N+1. In production, Micrometer can publish some of these numbers, but watching the database's own list of slow statements is usually enough.

### How do you soft-delete?
```java
@Entity(name = "Person") @SoftDelete static class Person { @Id @GeneratedValue Long id; String name = "Asha"; }
void main() {
    try (var emf = db(Person.class)) {
        emf.runInTransaction(em -> em.persist(new Person())); sql();
        emf.runInTransaction(em -> em.remove(em.createQuery("select p from Person p", Person.class).getSingleResult()));
        System.out.println(sql().getLast().startsWith("update"));                                                       // prints true
        System.out.println(emf.callInTransaction(em -> em.createQuery("select p from Person p", Person.class).getResultList()).size());              // prints 0
        var rows = emf.callInTransaction(em -> em.createNativeQuery("select count(*) from Person").getSingleResult());
        System.out.println(rows);                                                                                       // prints 1
    }
}
```
`remove` became an UPDATE, and every query leaves the row out by itself. Think about three things: a new user with the same email hits the unique constraint, native SQL still sees the row, and the law may demand that personal data really be deleted. An archive table is sometimes the better design.

### How do you map an employee whose manager is also an employee?
```java
@Entity(name = "Emp") static class Emp { @Id Long id; String name; @ManyToOne(fetch = FetchType.LAZY) Emp manager; Emp() { } Emp(long i, String n, Emp m) { id = i; name = n; manager = m; } }
void main() {
    try (var emf = db(Emp.class)) {
        emf.runInTransaction(em -> { var a = new Emp(1, "Asha", null); var b = new Emp(2, "Ravi", a); em.persist(a); em.persist(b); em.persist(new Emp(3, "Li", b)); });
        var tree = emf.callInTransaction(em -> em.createNativeQuery("""
                with recursive t(id, name, level) as (
                    select id, name, 1 from Emp where manager_id is null
                    union all select e.id, e.name, t.level + 1 from Emp e join t on e.manager_id = t.id)
                select name || ' ' || level from t order by level""", String.class).getResultList());
        System.out.println(tree); // prints [Asha 1, Ravi 2, Li 3]
    }
}
```
Walking up through `getManager()` in Java would be one query for each level. The recursive query gets the whole tree at once; Oracle also has `CONNECT BY PRIOR`. In a plain query, use a **left** join from employee to manager, or the boss, who has no manager, is missing from the list.

### What do you need for the second-level cache?
```yaml
# dependencies: org.hibernate.orm:hibernate-jcache and org.ehcache:ehcache (classifier jakarta)
spring.jpa.properties:
  hibernate.cache.use_second_level_cache: true
  hibernate.cache.region.factory_class: jcache
  hibernate.javax.cache.missing_cache_strategy: create
  jakarta.persistence.sharedCache.mode: ENABLE_SELECTIVE    # only entities marked @Cacheable
```
Then check that it works: the second `find` in a **new** session must raise `getSecondLevelCacheHitCount()`. Give each region a size and an expiry time. Good candidates are countries, product categories and settings. Bad ones are stock and account balances. With several servers, use a shared cache such as Redis or Infinispan, or accept that values are old for a while.

### Why code against JPA rather than Hibernate?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; }
void main() {
    try (var emf = db(Person.class); EntityManager em = emf.createEntityManager()) {     // standard type
        em.getTransaction().begin(); em.persist(new Person()); em.getTransaction().commit();
        var session = em.unwrap(org.hibernate.Session.class);                          // the door to the extras
        System.out.println(session.getStatistics().getEntityCount());                  // prints 1
    }
}
```
Be honest about the usual argument: hardly anyone changes the provider. The better reasons are that every Java developer knows the standard and that Spring Data builds on it. `@Formula`, `@BatchSize`, `@SoftDelete` and `StatelessSession` exist only in Hibernate, and using them is fine.

### How do you migrate old Hibernate code to Jakarta Persistence?
```java
@Entity(name = "Person") static class Person { @Id @GeneratedValue Long id; String name; Person() { } Person(String n) { name = n; } }
void main() {
    try (var emf = db(Person.class)) {
        // old:  Session s = sessionFactory.openSession(); Transaction tx = s.beginTransaction();
        //       try { Long id = (Long) s.save(p); tx.commit(); } catch (…) { tx.rollback(); } finally { s.close(); }
        Long id = emf.callInTransaction(em -> { var p = new Person("Asha"); em.persist(p); return p.id; });

        // old:  s.createCriteria(Person.class).add(Restrictions.eq("name", "Asha")).uniqueResult();
        var found = emf.callInTransaction(em -> em.createQuery("select p from Person p where p.name = :n", Person.class)
                .setParameter("n", "Asha").getSingleResultOrNull());
        System.out.println(found.id.equals(id));                                            // prints true

        // old:  s.createSQLQuery("…");  s.update(p);  s.load(Person.class, id);
        emf.runInTransaction(em -> { found.name = "Ravi"; em.merge(found); });
        System.out.println(emf.callInTransaction(em -> em.find(Person.class, id)).name);    // prints Ravi
    }
}
```
The order that works in a real project:

1. Get the tests green on the last version of the old line (Spring Boot 2.7, Hibernate 5.6) and remove everything marked deprecated there.
2. Move to Java 17 or later. Then change the packages in one step: `javax.persistence`, `javax.validation`, `javax.servlet` and `javax.annotation` become `jakarta.*`. The OpenRewrite recipes for Spring Boot do this for you. `javax.sql` stays, because it belongs to the JDK.
3. Change the dependency from `org.hibernate:hibernate-core` to `org.hibernate.orm:hibernate-core`, and replace every library that still uses `javax`. Mixing the two fails, often as "Not a managed type".
4. Replace the removed methods as shown above, and turn on `hibernate.jpa.compliance.query=true` in the tests to find queries that are not standard.
5. Compare the generated SQL and the schema: the names of sequences and the types of enum, `Instant` and `UUID` columns changed in Hibernate 6.
6. Go up one major version at a time, reading each migration guide.

`getSingleResultOrNull`, `runInTransaction`, `callInTransaction` and `PersistenceConfiguration` need Jakarta Persistence 3.2, that is Hibernate 7.
