# JPA, Hibernate and transactions

More on Hibernate itself is in [Hibernate in depth](hibernate.md).

The examples run on Java 25, Spring Boot 4.2 (Spring 7.1), Jakarta Persistence 3.2 and Hibernate 7.4 with an H2 database, unless they start with "not run". Common imports are left out. `mvc(…)`, `call(…)`, `db(…)`, `statements(…)`, `sql()`, `repo(…)`, `connect(…)` and `url()` are short set-up methods from [Helper.java](https://github.com/khiruashish/java-interview-playbook/blob/main/tools/libs/helper/playbook/Helper.java).

### JPA vs Hibernate vs Spring Data JPA?

JPA is the specification, Hibernate implements it, and Spring Data JPA generates repositories on top.

### CrudRepository vs JpaRepository?

`JpaRepository` adds JPA-specific methods (`flush`, `saveAndFlush`, batch deletes), returns `List`, and includes paging and sorting.

### Entity states?

Transient (new), managed (tracked: changes are saved at flush with no `save` call), detached (session closed), removed. Bring a detached one back with `merge`.

!!! warning "Trap"

    `merge` returns the managed copy; the object you passed in stays detached.

### What is the N+1 problem?

One query loads N parents, then each parent's lazy collection runs another query. Find it by logging SQL or counting statements in a test. Fix it with `JOIN FETCH`, `@EntityGraph`, `@BatchSize` or a DTO query.

!!! warning "Trap"

    Switching to EAGER does not fix it. Before Hibernate 7.4, `JOIN FETCH` on a collection plus pagination was done in memory; page the ids first.

### LAZY vs EAGER?

`@OneToMany` and `@ManyToMany` default to LAZY; `@ManyToOne` and `@OneToOne` default to EAGER. Set everything to LAZY and fetch what each use case needs. Touching a lazy field after the session closes throws `LazyInitializationException`.

### `JOIN` vs `JOIN FETCH`?

`JOIN` only lets you filter on the related entity. `JOIN FETCH` also loads it.

### What does `mappedBy` mean?

"The other side owns the foreign key." In `Order.lines` with `mappedBy = "order"`, only changes to `OrderLine.order` are written, so keep both sides in step with a helper method.

### Cascade vs orphanRemoval?

Cascade passes operations from parent to child. `orphanRemoval` deletes a child removed from the collection. Never cascade REMOVE on `@ManyToMany`: it can delete shared rows.

### First- vs second-level cache?

First: per session, always on. Second: shared by all sessions, opt-in, needs a provider such as Ehcache; good for data that is read often and rarely changes. `@Cacheable` is Spring's own method cache and is separate.

### Pagination?

`findByStatus(status, PageRequest.of(page, size, Sort.by("id")))`. `Page` runs an extra count query; `Slice` does not. For deep pages use keyset pagination (`WHERE id > :last`).

### Latest 5 comments for a user?

`List<Comment> findTop5ByUserIdOrderByCreatedDateDesc(Long userId);` with an index on `(user_id, created_date)`.

### `@Entity` on a plain class: does it fail?

Yes: without an `@Id`, start-up fails. It also needs a no-args constructor. If you add a field but no column exists, statements fail; manage schema changes with Flyway or Liquibase and use `ddl-auto=validate`, not `update`, in production.

## Transactions

### What does ACID mean?

Atomicity (all or nothing), Consistency (rules hold before and after), Isolation (concurrent transactions do not see each other's unfinished work), Durability (committed data survives a crash).

### How does `@Transactional` work?

A proxy opens a transaction before the method, commits after, and rolls back on an exception. Put it on the service layer. A method-level annotation overrides the class-level one.

### When does it NOT do what you expect?

1. Called from the same class: the proxy is bypassed.
2. **Checked exceptions commit by default.** Add `rollbackFor = Exception.class`.
3. The exception is caught and swallowed inside the method.
4. The method is private.
5. Work moves to another thread: the transaction does not follow.

### Propagation types?

`REQUIRED` (default: join or create), `REQUIRES_NEW` (suspend the outer one, run separately), `NESTED` (savepoint), `SUPPORTS`, `NOT_SUPPORTED`, `MANDATORY`, `NEVER`.

### Method A calls B. How do you keep A safe if B fails?

Give B `REQUIRES_NEW`, put it in a **different bean**, and catch its exception in A. With plain `REQUIRED`, B marks the shared transaction rollback-only, so A fails with `UnexpectedRollbackException` even though it caught the error. `REQUIRES_NEW` takes a second connection while the first is held, so watch the pool size.

### Isolation levels?

| Level | Dirty read | Non-repeatable read | Phantom |
|---|---|---|---|
| READ UNCOMMITTED | possible | possible | possible |
| READ COMMITTED | no | possible | possible |
| REPEATABLE READ | no | no | possible |
| SERIALIZABLE | no | no | no |

Oracle offers only READ COMMITTED (default) and SERIALIZABLE, and never allows dirty reads. MySQL InnoDB defaults to REPEATABLE READ.

### Two users update the same row. What do you do?

- **Optimistic** (`@Version`): no lock; the second save fails and you retry or show the conflict. Best when conflicts are rare.
- **Pessimistic** (`@Lock(PESSIMISTIC_WRITE)`, that is `SELECT ... FOR UPDATE`): others wait. Best when conflicts are common. Keep it short and set a timeout.
- **Atomic update**: `UPDATE account SET balance = balance - :x WHERE id = :id AND balance >= :x`, then check the row count.

All three work across several application instances, because the database does the coordination. `synchronized` does not.

### One transaction over two databases?

XA/two-phase commit (JTA) is possible but slow and fragile. Usually better: one local transaction each, plus an outbox or saga. See [microservices](microservices-kafka.md).

### A query is slow. What do you do?

Get the SQL and its real execution plan; check N+1; select only the columns needed; index the filter and join columns; paginate; refresh statistics; then consider caching.

## Spring Data JPA

### How do derived query methods work?

Spring builds the query from the name: `findByStatusAndCreatedAfter(…)`. The names are checked at start-up. When a name gets long, use `@Query`.

### `@Query` with JPQL or native SQL?

JPQL uses entity names and works on any database. Add `nativeQuery = true` for database features such as window functions.

### Interface projection vs DTO projection?

Both load only the columns you need. An interface with getters is quick to write. A record in the query (`select new …`) is explicit and faster to process than whole entities.

### How do you build a search with optional filters?

`Specification` objects combined with `and`, Querydsl, or a query with `(:name is null or e.name = :name)` for one or two filters.

### What does `save()` do?

It calls `persist` for a new entity and `merge` for one with an id. For a loaded entity inside a transaction, you do not need `save` at all.

!!! warning "Trap"

    If you set the id yourself, Spring Data thinks the entity exists and runs a SELECT first. Implement `Persistable` or add `@Version`.

### How do you fill in "created by" and "created at"?

`@CreatedDate`, `@LastModifiedDate` and `@CreatedBy` with `@EnableJpaAuditing`. For a full history of changes, use Hibernate Envers.

### What does `@Transactional(readOnly = true)` give you?

Hibernate skips dirty checking, so it uses less memory and time, and the call can go to a read replica.

### How do you change the schema safely?

With Flyway or Liquibase scripts in Git. For no downtime: add the new column, write both, move the data, read the new one, and drop the old one in a later release.
