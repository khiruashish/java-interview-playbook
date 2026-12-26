# Hibernate in depth

Start with [JPA, Hibernate and transactions](jpa-transactions.md): N+1, lazy loading, cascade, transactions. This page covers Hibernate itself. Statements marked *(tested)* were run on Hibernate 7.1 or 7.4 with an H2 database.

The examples run on Java 25, Spring Boot 4.2 (Spring 7.1), Jakarta Persistence 3.2 and Hibernate 7.4 with an H2 database, unless they start with "not run". Common imports are left out. `mvc(…)`, `call(…)`, `db(…)`, `statements(…)`, `sql()`, `repo(…)`, `connect(…)` and `url()` are short set-up methods from [Helper.java](https://github.com/khiruashish/java-interview-playbook/blob/main/tools/libs/helper/playbook/Helper.java).

## Main objects

### `SessionFactory` and `Session` vs `EntityManagerFactory` and `EntityManager`?

They are the same two things under Hibernate's names and the Jakarta standard's names. The factory is created once, is thread-safe, and holds the mappings and second-level cache. The session, or entity manager, is short-lived: one per transaction or request. Write new code against the `jakarta.persistence` types.

### Is `Session` or `EntityManager` thread-safe?

No. Never share one between threads. Some study notes say "not thread-safe" and then explain it as "any number of threads can access it simultaneously", which is the opposite.

### `getCurrentSession()` vs `openSession()`?

`getCurrentSession` returns the session bound to the current transaction and closes it when the transaction ends. With `openSession` you close it yourself. In Spring you rarely call either.

!!! warning "Trap"

    Older notes say the current session closes with the SessionFactory. It closes at the end of the transaction.

## Reading

### `find`/`get` vs `getReference`/`load`?

`find` returns the entity, or null. `getReference` returns a proxy without a query, and throws `EntityNotFoundException` when you first use it if the row is missing *(tested)*. Use it to set a foreign key without loading the parent.

!!! warning "Trap"

    Older notes say `get` hits the database every time. A second call in the same session runs no SQL *(tested)*. `load(Class, id)` was removed in Hibernate 7.

### HQL vs Criteria vs native SQL?

HQL/JPQL for normal queries; it uses class and field names. The JPA Criteria API when filters are optional. Native SQL for database-specific features.

!!! warning "Trap"

    `session.createCriteria()` and `Restrictions`, used throughout older notes, were removed in Hibernate 6. Use `CriteriaBuilder`. `createSQLQuery` is now `createNativeQuery`.

### `setMaxResults` vs `setFetchSize`?

`setMaxResults` limits how many rows you get. `setFetchSize` is a hint for how many rows the driver fetches per network trip. Oracle's default is 10, so raising it helps large reads.

### What is a named query for?

It keeps the query with the entity and is checked at start-up, so a mistake fails early.

### Is Hibernate safe from SQL injection?

Only if you bind parameters. HQL built by joining strings can be injected too.

## Writing

### How does dirty checking work?

Hibernate keeps a copy of each managed entity's loaded values, compares at flush, and writes what changed. No `save` call is needed.

!!! warning "Trap"

    Older notes say only changed columns are updated. By default the UPDATE lists **all** columns; `@DynamicUpdate` limits it to changed ones *(tested)*.

### When does a flush happen?

Before commit, before a query that could be affected, and when you call `flush()`. Flush is not commit: it can still be rolled back.

### `persist` vs `merge`?

`persist` makes a new object managed. `merge` copies a detached object's values into a managed copy and returns that copy; the original stays detached *(tested)*. Persisting a detached object throws an exception *(tested)*.

### What about `save`, `update` and `saveOrUpdate`?

Know them for old code, but they were deprecated in Hibernate 6 and removed in 7. Use `persist` for new objects and `merge` for detached ones.

### Does a bulk HQL update change loaded entities?

No. It goes straight to the database, so objects in memory stay old until you `refresh` or `clear` *(tested)*. In Spring Data, use `@Modifying(clearAutomatically = true)`.

### How do you insert 100,000 rows?

Set `hibernate.jdbc.batch_size` (for example 50), and `flush()` then `clear()` after each batch. Or use a `StatelessSession`.

!!! warning "Trap"

    `GenerationType.IDENTITY` disables insert batching, because Hibernate needs each generated id at once. Use `SEQUENCE`.

## Mapping

### What does an entity class need?

`@Entity`, an `@Id`, and a no-args constructor that is not private. Do not make the class final, or lazy proxies cannot be created. Without the constructor, Hibernate 7.1 started and could insert, but failed on the first load with "No default constructor for entity" *(tested)*.

### Inheritance strategies?

| Strategy | Tables | Good | Bad |
|---|---|---|---|
| `SINGLE_TABLE` (default) | One, with a type column | Fastest, no joins | Subclass columns must be nullable |
| `JOINED` | One per class | Clean, allows NOT NULL | A join per level |
| `TABLE_PER_CLASS` | One per concrete class | Simple tables | Queries on the parent use `UNION ALL` |

`@MappedSuperclass` is not a strategy: it only shares fields, and you cannot query the parent.

!!! warning "Trap"

    Older notes say `TABLE_PER_CLASS` is slow because of joins. It uses `UNION ALL`; `JOINED` is the one that joins *(both tested)*.

### How should you map one-to-many?

Bidirectional, with `@ManyToOne(fetch = LAZY)` on the child as owner and `mappedBy` on the parent. Without `mappedBy` or `@JoinColumn`, Hibernate creates an extra join table.

### How should you map many-to-many?

Use `Set`, not `List`: removing one item from a `List` deletes and reinserts all the link rows. If the link has its own data, such as an enrolment date, make it an entity.

### Why is a `@OneToOne` sometimes loaded anyway?

On the side without the foreign key, Hibernate must query to know whether the value is null. Make the child share the parent's id with `@MapsId`.

### How do you write `equals` and `hashCode` for an entity?

Use a business key such as an ISBN, or compare ids and return a constant hash code. A hash based on a generated id changes when the entity is saved, and a HashSet then loses it.

### How do you make an entity read-only?

`@Immutable`. Changes to it are ignored.

## Performance and caching

### How do you fix N+1?

`JOIN FETCH`, `@EntityGraph`, `@BatchSize`, subselect fetching, or a DTO query.

!!! warning "Trap"

    Older notes suggest turning lazy loading off "as last resort". It does not help: an EAGER `@ManyToOne` queried with JPQL still ran 1 + 3 queries for three rows *(tested)*.

### `JOIN FETCH` with pagination?

It depends on the version. Hibernate 7.1 read every row and paged in memory, with warning `HHH90003004`; 7.4 limits the parents in a subquery *(both tested)*. On older versions, fetch one page of ids first, then the entities. Fetching two `List` collections at once throws `MultipleBagFetchException`.

### What does the query cache store?

Ids, not entities, so use it with the second-level cache. It is cleared for a table whenever that table changes, so it suits data that rarely changes.

### Cache concurrency strategies?

`READ_ONLY` (never changes), `NONSTRICT_READ_WRITE` (short staleness is fine), `READ_WRITE` (soft locks), `TRANSACTIONAL` (JTA).

!!! warning "Trap"

    No cache provider is on by default. Notes that name EHCache as the default, or list OSCache and SwarmCache, are from Hibernate 3. Today you add one through JCache.

### What is `@Version` for?

Optimistic locking. The UPDATE says `where id = ? and version = ?`; if no row matches, someone else saved first and you get `OptimisticLockException` *(tested)*. Reload and retry, or return 409. Older notes mention only its minor use, telling new objects from detached ones.

### How do you see the SQL?

Log `org.hibernate.SQL` at `debug` and `org.hibernate.orm.jdbc.bind` at `trace`. In tests, count statements with `Statistics`.

### What is open-in-view?

Spring Boot keeps the session open while the response is written, which hides N+1 queries and holds connections longer. Set `spring.jpa.open-in-view=false` and load what you need in the service.

## What changed since older notes

| Notes | Now |
|---|---|
| `javax.persistence` | `jakarta.persistence` (Hibernate 6+) |
| `hibernate.cfg.xml`, `.hbm.xml` | Spring Boot properties and annotations |
| `HibernateTemplate` | Spring Data repositories |
| `save`, `update`, `load` | `persist`, `merge`, `getReference` |
| `createCriteria`, `createSQLQuery` | `CriteriaBuilder`, `createNativeQuery` |
| `persistence.xml` only | `PersistenceConfiguration` in Java (Jakarta Persistence 3.2) |
| `begin`, `commit`, `rollback` by hand | `runInTransaction`, `callInTransaction` (3.2), or `@Transactional` |

In December 2026 the stable versions are Jakarta Persistence 3.2 and Hibernate 7.4. Persistence 4.0 and Hibernate 8 are not final yet; [4.0](https://jakarta.ee/specifications/persistence/4.0/) plans a stateless `EntityAgent` beside the `EntityManager`.

Source for removed methods: the [Hibernate 7 migration guide](https://docs.hibernate.org/orm/7.0/migration-guide/).

## More questions

### What is ORM, and what does Hibernate give you over JDBC?

Object-relational mapping links classes to tables. You get less SQL to write, change tracking, caching, lazy loading and support for many databases. The cost is hidden queries: you must still know what SQL runs.

### When would you not use Hibernate?

For heavy reports, bulk changes and queries that depend on database features. Use SQL through `JdbcClient` or jOOQ there. Many projects mix both.

### Which annotations do you use most?

`@Entity`, `@Table`, `@Id`, `@GeneratedValue`, `@Column`, `@Enumerated`, `@ManyToOne`, `@OneToMany`, `@JoinColumn`, `@Version` and `@Embedded`.

### How is the primary key created?

`IDENTITY`: the database counts up. `SEQUENCE`: Hibernate takes numbers in blocks, the best choice on Oracle and PostgreSQL. `UUID`: created in Java. `AUTO` lets Hibernate decide.

!!! warning "Trap"

    `allocationSize` (50 by default) must match the sequence's increment, or you get errors about duplicate keys or a failed start-up check.

### How do you map a key made of several columns?

`@EmbeddedId` with an `@Embeddable` class, or `@IdClass`. The key class needs `equals` and `hashCode`. A single generated id is easier to live with.

### How do you store an enum?

`@Enumerated(EnumType.STRING)`. The default stores the position number, which breaks when someone reorders the enum.

### `@Embeddable` vs `@Entity`?

An embeddable, such as an Address, has no id and lives in its owner's table. An entity has its own id and life.

### What is a derived property?

A field calculated by SQL: `@Formula("price * quantity")`. It is read-only.

### How do you call a stored procedure?

`entityManager.createStoredProcedureQuery("raise_salary")`, or `@Procedure` in a Spring Data repository.

### How do you store a value in a special format?

An `AttributeConverter` turns it both ways, for example a list to a comma-separated text. For JSON columns use `@JdbcTypeCode(SqlTypes.JSON)`.

### What are entity life cycle callbacks?

Methods marked `@PrePersist`, `@PreUpdate`, `@PostLoad` and similar. Good for timestamps; keep business logic out of them.

### What do `lock()`, `evict()` and `clear()` do?

`lock` takes a database lock on an entity, for example `PESSIMISTIC_WRITE`, which becomes `SELECT … FOR UPDATE`. `evict` (JPA: `detach`) stops tracking one entity, and `clear` stops tracking all.

### Bag vs List vs Set?

A `List` without an order column is a "bag": duplicates allowed, no order. A `Set` has no duplicates and works best for many-to-many. `@OrderBy` sorts with SQL; `@OrderColumn` stores the position.

### Can you update an entity after the session closes?

You can change the object, but nothing is saved. Merge it in a new session, or better: load it again and copy the new values.

### How do you get usage statistics?

Set `hibernate.generate_statistics=true` and read `SessionFactory.getStatistics()`: query counts, cache hits, slowest query. Use it in tests, not always in production.

### How do you soft-delete?

`@SoftDelete` (Hibernate 6.4) or a `deleted` column with `@SQLRestriction`. Remember that unique constraints still see deleted rows.

### How do you map an employee whose manager is also an employee?

A self-association: `@ManyToOne(fetch = LAZY) Employee manager` and `@OneToMany(mappedBy = "manager") List<Employee> reports`. For the whole tree, use a recursive SQL query rather than walking the objects.

### What do you need for the second-level cache?

Add `hibernate-jcache` and a provider such as Ehcache, switch it on with `hibernate.cache.use_second_level_cache=true` and a region factory, and mark entities with `@Cache`.

### Why code against JPA rather than Hibernate?

JPA is the standard, so you can change the provider and the code is familiar to everyone. Use Hibernate's own features where they really help.

### How do you migrate old Hibernate code to Jakarta Persistence?

First make the old version clean, then change `javax.persistence` to `jakarta.persistence` in one step, with OpenRewrite. Replace `Session` with `EntityManager`, `save` with `persist`, `update` with `merge`, and the old Criteria with JPQL or `CriteriaBuilder`. Then compare the SQL and the schema. Every library must move at the same time.
