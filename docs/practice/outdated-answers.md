# Outdated answers

Answers that are still common in study notes, and what to say instead.

## Wrong

| You may read | Correct |
|---|---|
| Use `ROW_NUMBER` for the Nth highest salary | It fails when salaries tie. Use `DENSE_RANK` |
| Changing a ConcurrentHashMap while iterating throws `ConcurrentModificationException` | It never does. Its iterators are weakly consistent |
| Fail-safe iterators always work on a copy | Only copy-on-write collections do |
| `notify()` wakes all waiting threads | It wakes one |
| `yield()` gives up the monitor | It does not |
| A broken CyclicBarrier can be reused | Only after `reset()` |
| Any number of threads can use one Hibernate Session | Never share a Session |
| Dirty checking updates only changed columns | All columns, unless you use `@DynamicUpdate` |
| Turn off lazy loading to fix N+1 | EAGER still gives N+1. Use `JOIN FETCH` |
| `TABLE_PER_CLASS` needs joins | It uses `UNION ALL`; `JOINED` needs joins |
| A functional interface cannot extend one with an abstract method | It can, if one abstract method remains in total |
| A JWT is safe for sensitive data | It is signed, not encrypted |
| Passwords are encrypted | They are hashed, with bcrypt or Argon2 |
| A redirect ends the session | Only request attributes are lost |
| An Oracle deadlock rolls back one transaction | It rolls back one statement |
| Two `NEXTVAL`s in one INSERT row differ | They give the same number |

## Out of date

| Topic | Old answer | Now |
|---|---|---|
| ConcurrentHashMap | 16 segments | CAS plus a lock per bucket, since Java 8 |
| Object creation | `Class.newInstance()` | Deprecated since Java 9 |
| Spring | Spring 4, XML first | Spring 6 and 7, `jakarta.*`, Java configuration |
| Bean scopes | `global-session` | Removed in Spring 5 |
| JDBC | `SimpleJdbcTemplate` | `JdbcClient` or `JdbcTemplate` |
| Hibernate | `save`, `update`, `createCriteria` | `persist`, `merge`, `CriteriaBuilder` |
| Kafka | Needs ZooKeeper | Removed in Kafka 4.0 |
| Resilience | Hystrix | Resilience4j |
| Angular | NgModules, `*ngIf`, zone.js, Protractor | Standalone, `@if`, signals, Playwright |
| React | `create-react-app` | Vite |
| AWS | Launch configurations, Spot blocks | Launch templates; Spot blocks are gone |
