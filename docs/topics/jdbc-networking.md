# JDBC and networking

JDBC sits under Hibernate and Spring Data, so interviewers still ask how it works.

The examples run on Java 25, Spring Boot 4.2 (Spring 7.1), Jakarta Persistence 3.2 and Hibernate 7.4 with an H2 database, unless they start with "not run". Common imports are left out. `mvc(…)`, `call(…)`, `db(…)`, `statements(…)`, `connect(…)` and `url()` are short set-up methods from [Helper.java](https://github.com/khiruashish/java-interview-playbook/blob/main/tools/libs/helper/playbook/Helper.java).

## JDBC

### What are the steps of a JDBC call?

Get a connection, prepare the statement, set the parameters, run it, read the result, close everything.

```java
try (Connection con = dataSource.getConnection();
     PreparedStatement ps = con.prepareStatement("SELECT name FROM employees WHERE id = ?")) {
    ps.setLong(1, id);
    try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? Optional.of(rs.getString("name")) : Optional.empty();
    }
}
```

`Class.forName` is not needed: drivers have registered themselves since JDBC 4.

### Statement vs PreparedStatement vs CallableStatement?

`Statement` runs fixed text. `PreparedStatement` takes parameters, prevents SQL injection, and lets the database reuse the plan. `CallableStatement` calls stored procedures: `{call raise_salary(?, ?)}`.

!!! warning "Trap"

    A PreparedStatement protects only what you bind. Table and column names cannot be bound, so check them against a fixed list.

### `execute` vs `executeQuery` vs `executeUpdate`?

`executeQuery` returns a ResultSet, `executeUpdate` the number of rows changed, and `execute` a boolean that says whether there is a ResultSet.

### What are the four driver types?

Type 1 is the ODBC bridge (removed in Java 8), 2 uses native code, 3 goes through a middle server, and 4 is pure Java and talks to the database directly. Everyone uses type 4.

### DataSource vs DriverManager?

`DriverManager` opens a new connection each time. A `DataSource` usually hands out connections from a pool and is configured outside the code.

### Why use a connection pool?

Opening a connection is slow: network, login, session set-up. A pool keeps some open. Spring Boot uses HikariCP, with 10 connections by default.

!!! warning "Trap"

    `close()` returns the connection to the pool. If you forget it, the pool runs dry and requests wait, then time out.

### How do you manage a transaction in JDBC?

`con.setAutoCommit(false)`, run the statements, then `commit()`, or `rollback()` on an exception. Auto-commit is on by default, so each statement is its own transaction.

### What is a savepoint?

A mark inside a transaction. You can roll back to it without losing the earlier work.

### How do you insert many rows quickly?

`addBatch()` for each row and `executeBatch()` every few hundred, with auto-commit off. This saves network trips.

### What kinds of ResultSet are there?

Forward-only is the default. `SCROLL_INSENSITIVE` moves both ways over a snapshot; `SCROLL_SENSITIVE` may show changes made by others. `CONCUR_UPDATABLE` lets you change rows through it.

### How do you find out about the database or the columns?

`con.getMetaData()` for the database and driver, `rs.getMetaData()` for column names and types.

### How do you read a result with a million rows?

Set a fetch size and process row by row; do not collect them in a list. With PostgreSQL, auto-commit must also be off, or the driver loads everything.

### What does `getInt` return for a NULL column?

Zero. Call `rs.wasNull()`, or use `rs.getObject("age", Integer.class)`.

## Networking

### TCP vs UDP?

TCP makes a connection and delivers in order, resending what is lost. UDP just sends packets: faster, with no guarantee. HTTP/1.1 and HTTP/2 use TCP; video calls, DNS and HTTP/3 (through QUIC) use UDP.

### What is a socket?

One end of a connection, identified by an address and a port. `ServerSocket.accept()` waits for a client and returns a `Socket` for it. Give each client its own thread; virtual threads suit this well.

### What happens when you type a URL?

DNS finds the address, a TCP connection opens, TLS agrees on keys, the browser sends the HTTP request, a load balancer passes it to a server, and the browser draws the reply and fetches the other files.

### HTTP/1.1 vs HTTP/2 vs HTTP/3?

HTTP/2 sends many requests over one connection at the same time and compresses headers. HTTP/3 runs over QUIC, so one lost packet does not hold up the others.

### How does HTTPS work?

The server proves who it is with a certificate signed by a trusted authority. Both sides agree on a secret key, and all traffic is encrypted with it. With mutual TLS the client shows a certificate too, which is common between services.

### Which HTTP client should you use in Java?

`java.net.http.HttpClient` (Java 11) or, in Spring, `RestClient`. Always set a connect and a read timeout.

### 2-tier vs 3-tier architecture?

In 2-tier, the client talks to the database directly. In 3-tier, a server with the business logic sits between them, so you can change, secure and scale each part alone.
