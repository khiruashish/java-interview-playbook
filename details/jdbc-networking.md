### What are the steps of a JDBC call?
```java
void main() throws SQLException {
    try (var con = connect("create table employees(id int primary key, name varchar(50))", "insert into employees values(1, 'Asha')");
         var ps = con.prepareStatement("select name from employees where id = ?")) {
        ps.setInt(1, 1);                                                      // parameters count from 1, not 0
        try (var rs = ps.executeQuery()) {
            while (rs.next()) System.out.println(rs.getString("name"));       // prints Asha
        }
    }
}
```
The cursor starts **before** the first row, so `next()` must come first, even for a single result. Try-with-resources closes the result, then the statement, then the connection. Without it, an exception in the middle leaves the connection open, and after ten of them the pool is empty.

### Statement vs PreparedStatement vs CallableStatement?
```java
void main() throws SQLException {
    try (var con = connect("create table t(name varchar(20))", "insert into t values('O''Hara')")) {
        String name = "O'Hara";
        try (var ps = con.prepareStatement("select count(*) from t where name = ?")) {
            ps.setString(1, name);
            var rs = ps.executeQuery(); rs.next(); System.out.println(rs.getInt(1)); // prints 1
        }
        try (var st = con.createStatement()) { st.executeQuery("select count(*) from t where name = '" + name + "'"); }
        catch (SQLException e) { System.out.println("broken SQL"); }                 // prints broken SQL
    }
}
```
An ordinary Irish name breaks the string version, and an attacker's input would do worse. With the prepared one, the database receives the SQL and the value separately. Oracle also benefits in speed: the same text is parsed once and its plan is reused, while a thousand different texts fill the shared pool.

### `execute` vs `executeQuery` vs `executeUpdate`?
```java
void main() throws SQLException {
    try (var con = connect("create table t(id int, paid boolean)", "insert into t values(1, false), (2, false)"); var st = con.createStatement()) {
        System.out.println(st.executeUpdate("update t set paid = true where id = 1"));   // prints 1
        System.out.println(st.executeUpdate("update t set paid = true where id = 99"));  // prints 0
        System.out.println(st.execute("select * from t"));                               // prints true
    }
}
```
The number from `executeUpdate` is worth checking. Zero can mean that the row does not exist, or that somebody else changed it first; that is precisely how optimistic locking works. Use `execute` only when you do not know what kind of statement it is, as an SQL tool does.

### What are the four driver types?
```java
void main() {
    System.out.println(DriverManager.drivers().anyMatch(d -> d.getClass().getName().equals("org.h2.Driver"))); // prints true
}
```
Nobody called `Class.forName`: the driver's jar contains a file under `META-INF/services` that lists its class, and Java finds it. Oracle's "thin" driver is type 4, and its "OCI" driver is type 2 and needs an Oracle client installed. Interviewers seldom go deeper; "type 4, pure Java" is enough.

### DataSource vs DriverManager?
```java
void main() throws SQLException {
    var pool = new com.zaxxer.hikari.HikariDataSource();
    pool.setJdbcUrl(url()); pool.setMaximumPoolSize(2);
    try (pool) {
        Connection real1, real2;
        try (var a = pool.getConnection()) { real1 = a.unwrap(org.h2.jdbc.JdbcConnection.class); }
        try (var b = pool.getConnection()) { real2 = b.unwrap(org.h2.jdbc.JdbcConnection.class); }
        System.out.println(real1 == real2); // prints true
    }
}
```
Closed and opened again, and still the same physical connection. Your code only sees the `DataSource` interface, so a test can pass a different one. `DriverManager` would have made a new connection each time, which costs tens of milliseconds with a real database.

### Why use a connection pool?
```java
void main() throws SQLException {
    var pool = new com.zaxxer.hikari.HikariDataSource();
    pool.setJdbcUrl(url()); pool.setMaximumPoolSize(1); pool.setConnectionTimeout(300);
    try (pool) {
        var forgotten = pool.getConnection();                         // never closed
        try { pool.getConnection(); }
        catch (SQLTransientConnectionException e) { System.out.println("pool is empty"); } // prints pool is empty
        forgotten.close();
        pool.getConnection().close();
        System.out.println("works again");                            // prints works again
    }
}
```
This error, "Connection is not available, request timed out", is among the most frequent in production. Look for: a connection that is not closed, a slow query, or a call to another system inside a transaction. `leakDetectionThreshold` logs where it was taken. Raising the pool size usually only hides the cause. A small pool is often faster: 10 to 20 for a server is a good start.

### How do you manage a transaction in JDBC?
```java
static int total(Connection c) throws SQLException { var rs = c.createStatement().executeQuery("select sum(cents) from account"); rs.next(); return rs.getInt(1); }
void main() throws SQLException {
    try (var con = connect("create table account(id int, cents int check (cents >= 0))", "insert into account values(1, 100), (2, 0)")) {
        con.setAutoCommit(false);
        try (var st = con.createStatement()) {
            st.executeUpdate("update account set cents = cents + 500 where id = 2");
            st.executeUpdate("update account set cents = cents - 500 where id = 1");   // breaks the check
            con.commit();
        } catch (SQLException e) { con.rollback(); System.out.println("rolled back"); } // prints rolled back
        finally { con.setAutoCommit(true); }
        System.out.println(total(con));                                                 // prints 100
    }
}
```
With auto-commit on, the first update would have stayed, and 500 cents would have appeared from nowhere. The `finally` matters with a pool: the next user of this connection expects auto-commit. Spring does all of this behind `@Transactional`.

### What is a savepoint?
```java
void main() throws SQLException {
    try (var con = connect("create table log(t varchar(20) primary key)"); var st = con.createStatement()) {
        con.setAutoCommit(false);
        st.executeUpdate("insert into log values('order')");
        var before = con.setSavepoint();
        try { st.executeUpdate("insert into log values('bonus')"); throw new SQLException("bonus failed"); }
        catch (SQLException e) { con.rollback(before); }                  // only the bonus is undone
        con.commit();
        var rs = st.executeQuery("select t from log"); rs.next(); System.out.println(rs.getString(1) + " " + rs.next()); // prints order false
    }
}
```
It fits an optional step, or a bad line in an import, that must not spoil the rest. In Spring, this is `Propagation.NESTED`. It is not a separate transaction: if the outer one is rolled back later, everything is gone.

### How do you insert many rows quickly?
```java
void main() throws SQLException {
    try (var con = connect("create table item(id int)"); var ps = con.prepareStatement("insert into item values(?)")) {
        con.setAutoCommit(false);
        for (int i = 1; i <= 2500; i++) {
            ps.setInt(1, i); ps.addBatch();
            if (i % 1000 == 0) ps.executeBatch();
        }
        System.out.println(ps.executeBatch().length);      // prints 500
        con.commit();
        var rs = con.createStatement().executeQuery("select count(*) from item"); rs.next(); System.out.println(rs.getInt(1)); // prints 2500
    }
}
```
The last `executeBatch` after the loop is easy to forget, and then 500 rows are missing. Over a network with 1 ms delay, 2,500 single inserts wait 2.5 seconds in total, and three batches almost nothing. For MySQL, add `rewriteBatchedStatements=true`. In Hibernate, set `hibernate.jdbc.batch_size`; it does not work with IDENTITY keys.

### What kinds of ResultSet are there?
```java
void main() throws SQLException {
    try (var con = connect("create table t(id int primary key, n int)", "insert into t values(1, 10), (2, 20)");
         var st = con.createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE, ResultSet.CONCUR_UPDATABLE)) {
        var rs = st.executeQuery("select id, n from t order by id");
        rs.last(); System.out.println(rs.getInt("n"));                              // prints 20
        rs.absolute(1); rs.updateInt("n", 99); rs.updateRow();
        var check = con.createStatement().executeQuery("select n from t where id = 1"); check.next();
        System.out.println(check.getInt(1));                                        // prints 99
    }
}
```
With the default kind, `last()` would throw. A scrollable result may be kept in memory on the client, so it is a bad idea for many rows. In practice, nearly everybody reads forward once and changes data with an `UPDATE`.

### How do you find out about the database or the columns?
```java
void main() throws SQLException {
    try (var con = connect("create table person(id int, first_name varchar(20))")) {
        System.out.println(con.getMetaData().getDatabaseProductName());               // prints H2
        var meta = con.createStatement().executeQuery("select * from person").getMetaData();
        for (int i = 1; i <= meta.getColumnCount(); i++) System.out.println(meta.getColumnLabel(i) + " " + meta.getColumnTypeName(i));
        // prints ID INTEGER
        // prints FIRST_NAME CHARACTER VARYING
    }
}
```
With this you can write any query to a CSV file without knowing its columns. Use `getColumnLabel`, which respects `AS total`, rather than `getColumnName`. Hibernate uses the first call to choose its SQL dialect.

### How do you read a result with a million rows?
```java
void main() throws SQLException {
    try (var con = connect("create table big as select x as id from system_range(1, 100000)")) {
        con.setAutoCommit(false);
        try (var ps = con.prepareStatement("select id from big")) {
            ps.setFetchSize(1000);                                    // rows for each trip to the database
            long sum = 0; var rs = ps.executeQuery();
            while (rs.next()) sum += rs.getLong(1);                   // handle and forget
            System.out.println(sum);                                  // prints 5000050000
        }
    }
}
```
Oracle fetches 10 rows for each trip by default, so 100,000 rows need 10,000 trips; a fetch size of 1,000 makes it 100, often ten times faster. With JPA, use `Stream<T>` in a read-only transaction and clear the persistence context now and then, or it collects every entity.

### What does `getInt` return for a NULL column?
```java
void main() throws SQLException {
    try (var con = connect("create table p(age int)", "insert into p values(null)")) {
        var rs = con.createStatement().executeQuery("select age from p"); rs.next();
        System.out.println(rs.getInt("age") + " " + rs.wasNull());          // prints 0 true
        System.out.println(rs.getObject("age", Integer.class));             // prints null
    }
}
```
"Unknown age" turned into "age 0" without any warning, and it will spoil the average. When writing, use `ps.setObject(1, value)` or `ps.setNull(1, Types.INTEGER)`; `setInt` with a null `Integer` throws a `NullPointerException`.

### TCP vs UDP?
```java
import java.net.*;
void main() throws Exception {
    try (var receiver = new DatagramSocket(0, InetAddress.getLoopbackAddress()); var sender = new DatagramSocket()) {
        byte[] data = "ping".getBytes();
        sender.send(new DatagramPacket(data, data.length, receiver.getLocalSocketAddress()));    // no connection, no answer
        var packet = new DatagramPacket(new byte[100], 100);
        receiver.setSoTimeout(2000); receiver.receive(packet);
        System.out.println(new String(packet.getData(), 0, packet.getLength()));                 // prints ping
    }
}
```
`send` succeeds even if nobody is listening. With TCP, connecting would fail. In a video call, a lost picture is better forgotten than repeated half a second late, so UDP fits. In a bank transfer, every byte counts, so TCP fits. QUIC, under HTTP/3, builds its own reliability on top of UDP.

### What is a socket?
```java
import java.net.*;
void main() throws Exception {
    try (var server = new ServerSocket(0)) {
        Thread.startVirtualThread(() -> {
            try (var client = server.accept(); var in = new BufferedReader(new InputStreamReader(client.getInputStream()));
                 var out = new PrintWriter(client.getOutputStream(), true)) { out.println("echo " + in.readLine()); }
            catch (IOException e) { }
        });
        try (var s = new Socket("127.0.0.1", server.getLocalPort()); var out = new PrintWriter(s.getOutputStream(), true);
             var in = new BufferedReader(new InputStreamReader(s.getInputStream()))) {
            s.setSoTimeout(2000); out.println("hi");
            System.out.println(in.readLine()); // prints echo hi
        }
    }
}
```
Port 0 means "give me any free one", which is good for tests. A real server calls `accept` in a loop and starts a virtual thread for each client. TCP is a stream of bytes with no idea of messages, so both sides must agree where one ends: here at the line break, in HTTP by `Content-Length`. Without `setSoTimeout`, a silent partner blocks you for ever.

### What happens when you type a URL?
```java
import java.net.*;
void main() throws Exception {
    var u = URI.create("https://shop.example.com:8443/orders?page=2#top");
    System.out.println(u.getScheme() + " | " + u.getHost() + " | " + u.getPort() + " | " + u.getPath() + " | " + u.getQuery()); // prints https | shop.example.com | 8443 | /orders | page=2
    System.out.println(InetAddress.getByName("127.0.0.1").isLoopbackAddress()); // prints true
}
```
The part after `#` is never sent to the server. For a good answer, name where time is lost and what helps: DNS (cached), the TCP and TLS handshakes (reused connections), the distance (CDN), the server (cache, index), and many small files (HTTP/2). The steps also give you a plan for "the site is down": check DNS, then the port, the certificate, the load balancer, the application, the database.

### HTTP/1.1 vs HTTP/2 vs HTTP/3?
```java
import java.net.http.*;
void main() {
    System.out.println(HttpClient.newHttpClient().version()); // prints HTTP_2
}
```
Picture a page with 60 small pictures. HTTP/1.1 opens about six connections and fetches ten pictures on each, one after another. HTTP/2 asks for all 60 at once on a single connection. But if one TCP packet is lost there, all 60 wait; in HTTP/3 only the picture concerned waits. Methods, headers and status codes are the same in all three, so your controllers do not change. The Java client asks for version 2 and falls back to 1.1.

### How does HTTPS work?
```java
void main() throws Exception {
    var maker = java.security.KeyPairGenerator.getInstance("X25519");
    var server = maker.generateKeyPair(); var browser = maker.generateKeyPair();
    byte[][] secrets = new byte[2][];
    for (int i = 0; i < 2; i++) {
        var a = javax.crypto.KeyAgreement.getInstance("X25519");
        a.init(i == 0 ? server.getPrivate() : browser.getPrivate()); a.doPhase(i == 0 ? browser.getPublic() : server.getPublic(), true);
        secrets[i] = a.generateSecret();
    }
    System.out.println(Arrays.equals(secrets[0], secrets[1])); // prints true
}
```
Each side sent only its public key, and both reached the same secret. Somebody listening has both public keys and still cannot calculate it. This key then encrypts the traffic with fast AES. What is missing here is proof of identity, and that is the job of the certificate: without it, an attacker in the middle could do the exchange with both sides. "PKIX path building failed" in Java means that the certificate's issuer is not in the trust store. Import it; never switch the check off.

### Which HTTP client should you use in Java?
```java
import java.net.http.*;
import java.net.http.HttpRequest;
void main() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", x -> { x.sendResponseHeaders(503, 4); x.getResponseBody().write("busy".getBytes()); x.close(); }); server.start();
    var client = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(2)).build();       // one for the whole application
    var request = HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort())).timeout(java.time.Duration.ofSeconds(5)).build();
    var response = client.send(request, HttpResponse.BodyHandlers.ofString());
    System.out.println(response.statusCode() + " " + response.body()); // prints 503 busy
    server.stop(0);
}
```
Notice that a 503 does not throw: you must look at the status yourself, unlike with `RestClient`. Create the client once, since it keeps connections open for reuse. `sendAsync` returns a `CompletableFuture`. In old code you still meet `HttpURLConnection`, whose timeouts are endless by default.

### 2-tier vs 3-tier architecture?
```java
interface OrderStore { void save(String order); }                                      // tier 3: data
static class OrderService {                                                            // tier 2: rules
    private final OrderStore store; OrderService(OrderStore s) { store = s; }
    String place(int amount) { if (amount <= 0) throw new IllegalArgumentException("amount"); store.save("order " + amount); return "ok"; }
}
void main() {                                                                          // tier 1: presentation
    var saved = new ArrayList<String>();
    System.out.println(new OrderService(saved::add).place(5) + " " + saved); // prints ok [order 5]
}
```
In a 2-tier program, each desktop holds the rules and the database password, so one change means updating every machine. With a middle tier, a web page, a phone app and a partner all use the same rules. **Tiers** are separate machines or processes; **layers** (controller, service, repository) are parts of the code inside one of them.
