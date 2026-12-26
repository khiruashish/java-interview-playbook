### Order of execution?
```sql
SELECT salary * 12 AS yearly FROM emp WHERE yearly > 250000;       -- prints error
SELECT name, salary * 12 AS yearly FROM emp WHERE salary * 12 > 250000 ORDER BY yearly;   -- prints Asha | 288000
SELECT * FROM (SELECT name, salary * 12 AS yearly FROM emp) WHERE yearly > 250000;        -- prints Asha | 288000
```
WHERE runs before SELECT, so in the first query `yearly` does not exist yet. Repeat the expression, or put it into a subquery. The same order explains why a window function cannot stand in WHERE. It is the logical order: the optimiser may do the work in another one, as long as the result is the same.

### WHERE vs HAVING?
```sql
SELECT dept_id, COUNT(*) FROM emp WHERE salary > 15000 GROUP BY dept_id ORDER BY dept_id;
-- prints 10 | 2
-- prints 20 | 1
SELECT dept_id, ROUND(AVG(salary), 0) FROM emp WHERE dept_id IS NOT NULL GROUP BY dept_id HAVING AVG(salary) > 16000;   -- prints 10 | 20500
SELECT dept_id FROM emp WHERE AVG(salary) > 16000 GROUP BY dept_id;                                          -- prints error
```
In the first query, Omar was removed before counting. In the second, the average is known only after grouping, so it must be checked in HAVING. `dept_id IS NOT NULL` would also work in HAVING, but then the database first groups rows it will throw away.

### Nth highest salary?
```sql
SELECT DISTINCT salary FROM (SELECT salary, DENSE_RANK() OVER (ORDER BY salary DESC) AS r FROM emp) WHERE r = 3;   -- prints 14000
SELECT salary FROM (SELECT salary, ROW_NUMBER() OVER (ORDER BY salary DESC) AS r FROM emp) WHERE r = 3;            -- prints 17000
SELECT name, RANK() OVER (ORDER BY salary DESC) AS r, DENSE_RANK() OVER (ORDER BY salary DESC) AS dr FROM emp WHERE salary < 20000 ORDER BY salary DESC, name;
-- prints Li | 1 | 1
-- prints Ravi | 1 | 1
-- prints Omar | 3 | 2
-- prints Eva | 4 | 3
```
The salaries are 24000, 17000, 17000, 14000 and 9000. `ROW_NUMBER` counts the two 17000 as second and third. `RANK` leaves a gap after a tie, `DENSE_RANK` does not. For the highest **in each department**, add `PARTITION BY dept_id`. Ask the interviewer how ties should count; that question alone earns points.

### Find and delete duplicates?
```sql
CREATE TABLE mail(id NUMBER(4) PRIMARY KEY, address VARCHAR2(30));
INSERT INTO mail VALUES (1, 'a@x.com'), (2, 'b@x.com'), (3, 'a@x.com'), (4, 'a@x.com');
SELECT address, COUNT(*) FROM mail GROUP BY address HAVING COUNT(*) > 1;                                      -- prints a@x.com | 3
DELETE FROM mail WHERE id IN (SELECT id FROM (SELECT id, ROW_NUMBER() OVER (PARTITION BY address ORDER BY id) AS n FROM mail) WHERE n > 1);
SELECT id, address FROM mail ORDER BY id;
-- prints 1 | a@x.com
-- prints 2 | b@x.com
```
Each address gets its own numbering, and everything after number 1 goes. Change the `ORDER BY` to keep the newest instead. If the table has no key, use `ROWID` in Oracle. First run the inner SELECT alone and look at it. Then add a unique constraint, or the duplicates come back.

### Rows 21 to 50 of 10,000?
```sql
SELECT name FROM emp ORDER BY salary DESC, id OFFSET 1 ROWS FETCH NEXT 2 ROWS ONLY;
-- prints Ravi
-- prints Li
SELECT name FROM emp WHERE (salary < 17000 OR (salary = 17000 AND id > 3)) ORDER BY salary DESC, id FETCH FIRST 2 ROWS ONLY;
-- prints Omar
-- prints Eva
```
Always add a unique column to the sort. Ravi and Li earn the same, and without `id` one of them might appear on two pages. The second query is **keyset pagination**: it continues after the last row seen. `OFFSET 100000` must read and skip 100,000 rows, while keyset goes straight to the place through an index, but it cannot jump to page 57.

### UNION vs UNION ALL vs JOIN?
```sql
SELECT COUNT(*) FROM (SELECT dept_id FROM emp WHERE dept_id IS NOT NULL UNION ALL SELECT id FROM dept);   -- prints 7
SELECT COUNT(*) FROM (SELECT dept_id FROM emp WHERE dept_id IS NOT NULL UNION SELECT id FROM dept);       -- prints 3
SELECT e.name, d.name FROM emp e LEFT JOIN dept d ON d.id = e.dept_id WHERE e.id IN (4, 5) ORDER BY e.id;
-- prints Omar | IT
-- prints Eva | null
```
UNION removed duplicates **within** each part as well: 10 and 20 appear twice in `emp` alone. If you know there are none, write UNION ALL and save the work. The left join kept Eva, who has no department; an inner join would drop her without a word. That is the usual reason for "some rows are missing from the report".

### `IN` vs `EXISTS`, and `NOT IN` with NULL?
```sql
SELECT COUNT(*) FROM dept WHERE id NOT IN (SELECT dept_id FROM emp);                                       -- prints 0
SELECT name FROM dept d WHERE NOT EXISTS (SELECT 1 FROM emp e WHERE e.dept_id = d.id);                     -- prints HR
SELECT name FROM dept WHERE id NOT IN (SELECT dept_id FROM emp WHERE dept_id IS NOT NULL);                 -- prints HR
```
HR has no employees, yet the first query finds nothing. The cause is Eva, whose `dept_id` is NULL. `30 NOT IN (10, 20, NULL)` means `30 <> 10 AND 30 <> 20 AND 30 <> NULL`, and the last part is "unknown", so the whole is never true. No error appears, just a wrong result. `NOT EXISTS` does not have this problem.

### DELETE vs TRUNCATE vs DROP?
```sql
-- not run: Oracle
DELETE FROM log_entries WHERE created < SYSDATE - 90;   -- some rows; ROLLBACK brings them back
TRUNCATE TABLE log_entries;                             -- all rows, at once; no way back with ROLLBACK
DROP TABLE log_entries;                                 -- the table itself; FLASHBACK TABLE … TO BEFORE DROP may help
```
The trap: TRUNCATE also commits what you did **before** it in the same session, since every DDL statement does. A DELETE of 50 million rows writes a lot of undo and redo and leaves the table just as large. If old data goes regularly, partition by month and drop a partition; it takes a second. In PostgreSQL and SQL Server, TRUNCATE can be rolled back.

### Primary vs unique vs foreign key?
```sql
CREATE TABLE users(id NUMBER(4) PRIMARY KEY, email VARCHAR2(30) UNIQUE, dept_id NUMBER(4) REFERENCES dept(id));
INSERT INTO users VALUES (1, NULL, 10);
INSERT INTO users VALUES (2, NULL, 10);
SELECT COUNT(*) FROM users;                          -- prints 2
INSERT INTO users VALUES (3, 'a@x.com', 99);         -- prints error
DELETE FROM dept WHERE id = 10;                      -- prints error
CREATE INDEX ix_users_dept ON users(dept_id);
```
Two empty emails are allowed, because NULL is not equal to NULL. (SQL Server allows only one.) The last two errors come from the foreign key: no user without a department, and no department deleted while users belong to it. The final line is the index you must add yourself.

### View vs materialized view?
```sql
CREATE VIEW dept_pay AS SELECT dept_id, SUM(salary) AS total FROM emp GROUP BY dept_id;
CREATE TABLE dept_pay_copy AS SELECT * FROM dept_pay;                  -- plays the part of a materialized view here
UPDATE emp SET salary = salary + 1000 WHERE id = 4;
SELECT total FROM dept_pay WHERE dept_id = 20;                         -- prints 32000
SELECT total FROM dept_pay_copy WHERE dept_id = 20;                    -- prints 31000
```
The view calculated again and is right; the copy is quick and old. The real statement in Oracle is `CREATE MATERIALIZED VIEW … REFRESH FAST ON DEMAND`, with `DBMS_MVIEW.REFRESH` at night. A fast refresh applies only the changes and needs a materialized view log. A normal view gives no speed at all; it saves typing and can hide columns.

### Star vs snowflake schema?
```sql
CREATE TABLE dim_product(id NUMBER(4) PRIMARY KEY, name VARCHAR2(20), category VARCHAR2(20));   -- star: the category is right here
CREATE TABLE fact_sales(product_id NUMBER(4), sold DATE, amount NUMBER(8));
INSERT INTO dim_product VALUES (1, 'pen', 'office'), (2, 'mug', 'kitchen'), (3, 'desk', 'office');
INSERT INTO fact_sales VALUES (1, DATE '2026-01-05', 10), (3, DATE '2026-01-06', 200), (2, DATE '2026-01-06', 8);
SELECT p.category, SUM(f.amount) FROM fact_sales f JOIN dim_product p ON p.id = f.product_id GROUP BY p.category ORDER BY 1;
-- prints kitchen | 8
-- prints office | 210
```
In a snowflake, `category` would be a table of its own, and the query would need one more join. "office" is stored twice here, but a dimension table is small compared with a billion sales, so nobody minds. These schemas are for reports; the shop itself uses normalised tables.

### How do you tune a slow query?
```sql
-- not run: Oracle
SELECT /*+ GATHER_PLAN_STATISTICS */ * FROM orders WHERE status = 'OPEN' AND customer_id = 42;
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY_CURSOR(format => 'ALLSTATS LAST'));
-- | Id | Operation          | Name   | Starts | E-Rows | A-Rows | Buffers |
-- |  1 | TABLE ACCESS FULL  | ORDERS |      1 |    250 |      3 |   91000 |
CREATE INDEX ix_orders_cust ON orders(customer_id, status);
```
Read it like this: the database looked at 91,000 blocks to find 3 rows, so an index is missing. `E-Rows` is the guess and `A-Rows` the truth. If the guess is 1 and the truth 500,000, Oracle chose nested loops for far too many rows, and better statistics help more than an index. Measure again after each change, and change one thing at a time.

### When is an index not used?
```sql
-- not run: Oracle
SELECT * FROM emp WHERE UPPER(name) = 'ASHA';          -- function on the column
CREATE INDEX ix_emp_uname ON emp(UPPER(name));         -- the cure: index the expression

SELECT * FROM orders WHERE TRUNC(created) = DATE '2026-12-01';                                      -- index on created not used
SELECT * FROM orders WHERE created >= DATE '2026-12-01' AND created < DATE '2026-12-02';            -- used

SELECT * FROM users WHERE phone = 4912345;             -- phone is text: Oracle reads it as TO_NUMBER(phone) = …
```
The index is sorted by `name`, not by `UPPER(name)`, just as a phone book sorted by surname does not help you search by first name. The third case is hard to see, because nothing in the query looks wrong; the plan shows `TO_NUMBER` in the filter. Not using an index can also be right: for 40% of a table, a full scan is faster.

### What do indexes cost?
```sql
-- not run: Oracle
ALTER INDEX ix_emp_old INVISIBLE;       -- still maintained, but no query uses it
-- wait a few weeks, through a month's end; if nothing got slower:
DROP INDEX ix_emp_old;
```
Each INSERT must also write into every index, so a table with ten indexes does about eleven writes. An index on `(a)` is often superfluous if there is one on `(a, b)`. "Invisible" gives you a quick way back, since building a large index again can take hours. Do not drop an index only because it is unused: it may enforce a unique rule or support a foreign key.

### Clustered vs non-clustered index?
```sql
-- not run: Oracle
CREATE TABLE country (code CHAR(2), name VARCHAR2(50), CONSTRAINT pk_country PRIMARY KEY (code)) ORGANIZATION INDEX;
```
A dictionary is clustered: the words *are* in order, and the text stands beside them. The index at the back of a textbook is non-clustered: it names a page, and you still have to turn to it. That second step, "table access by rowid", is what makes an index slow for many rows. In MySQL's InnoDB, every table is clustered by its primary key, so a random UUID as key makes inserts slow there.

### Bind variables?
```java
try (var con = connect("create table users(name varchar(50), pin int)", "insert into users values('asha', 1), ('ravi', 2)")) {
    String input = "nobody' or '1'='1";
    try (var st = con.createStatement(); var rs = st.executeQuery("select count(*) from users where name = '" + input + "'")) { rs.next(); System.out.println(rs.getInt(1)); }  // prints 2
    try (var ps = con.prepareStatement("select count(*) from users where name = ?")) { ps.setString(1, input); try (var rs = ps.executeQuery()) { rs.next(); System.out.println(rs.getInt(1)); } }  // prints 0
}
```
With the text glued together, the input became part of the SQL. With `?`, it stayed a value. The second gain is speed: a thousand different texts mean a thousand parses and a full shared pool; one text with a variable is parsed once. In PL/SQL, variables are bound for you; only `EXECUTE IMMEDIATE` needs `USING`.

### Join methods?
```sql
-- not run: Oracle
SELECT /*+ USE_NL(o) */   … FROM customers c JOIN orders o ON o.customer_id = c.id WHERE c.id = 42;   -- 1 customer, index on orders
SELECT /*+ USE_HASH(o) */ … FROM customers c JOIN orders o ON o.customer_id = c.id;                   -- everything with everything
```
Nested loops is a `for` inside a `for`: perfect for one customer with 20 orders, terrible for a million customers. A hash join puts the smaller table into a hash map in memory and runs once through the larger one. The hints are here only to show the two; normally the optimiser chooses, and if it chooses badly, look at its row estimates first.

### Procedure vs function?
```sql
-- not run: PL/SQL
CREATE OR REPLACE FUNCTION yearly(p_salary NUMBER) RETURN NUMBER DETERMINISTIC IS
BEGIN
  RETURN p_salary * 12;
END;
/
CREATE OR REPLACE PROCEDURE raise_salary(p_id IN NUMBER, p_percent IN NUMBER, p_new OUT NUMBER) IS
BEGIN
  UPDATE emp SET salary = salary * (1 + p_percent / 100) WHERE id = p_id RETURNING salary INTO p_new;
  IF SQL%ROWCOUNT = 0 THEN RAISE_APPLICATION_ERROR(-20001, 'No employee ' || p_id); END IF;
END;
/
SELECT name, yearly(salary) FROM emp;
```
A function used in a query may not change data (ORA-14551). It also runs once for each row, and each call switches from SQL to PL/SQL, which is slow for a million rows; simple arithmetic belongs directly in the SQL. The procedure does not commit: the caller should decide that.

### Why use a package?
```sql
-- not run: PL/SQL
CREATE OR REPLACE PACKAGE pay AS                       -- what others see
  c_max_percent CONSTANT NUMBER := 20;
  PROCEDURE raise_salary(p_id NUMBER, p_percent NUMBER);
END pay;
/
CREATE OR REPLACE PACKAGE BODY pay AS
  PROCEDURE check_percent(p NUMBER) IS                 -- private: not in the specification
  BEGIN IF p > c_max_percent THEN RAISE_APPLICATION_ERROR(-20002, 'Too much'); END IF; END;
  PROCEDURE raise_salary(p_id NUMBER, p_percent NUMBER) IS
  BEGIN check_percent(p_percent); UPDATE emp SET salary = salary * (1 + p_percent / 100) WHERE id = p_id; END;
END pay;
/
```
A Java developer can think of an interface and its implementation. Careful with variables in a package: they live as long as the **session**, and a connection pool hands the same session to different users. After the body is compiled again, open sessions with such state get ORA-04068 once.

### BULK COLLECT and FORALL?
```sql
-- not run: PL/SQL
DECLARE
  CURSOR c IS SELECT id FROM emp WHERE salary < 10000;
  TYPE t_ids IS TABLE OF emp.id%TYPE;
  l_ids t_ids;
BEGIN
  OPEN c;
  LOOP
    FETCH c BULK COLLECT INTO l_ids LIMIT 1000;
    EXIT WHEN l_ids.COUNT = 0;                         -- not c%NOTFOUND
    FORALL i IN 1 .. l_ids.COUNT
      UPDATE emp SET salary = salary * 1.1 WHERE id = l_ids(i);
  END LOOP;
  CLOSE c;
END;
/
```
With 2,500 rows, the third FETCH brings 500 and sets `%NOTFOUND` to true, because it got fewer than 1000. If you left the loop there, those 500 would never be updated. But first ask whether you need a loop at all: `UPDATE emp SET salary = salary * 1.1 WHERE salary < 10000` is one line and faster still.

### Mutating table error (ORA-04091)?
```sql
-- not run: PL/SQL
CREATE OR REPLACE TRIGGER emp_max_five FOR INSERT ON emp COMPOUND TRIGGER
  TYPE t_depts IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  g_depts t_depts;
  AFTER EACH ROW IS BEGIN g_depts(g_depts.COUNT + 1) := :NEW.dept_id; END AFTER EACH ROW;      -- only remember
  AFTER STATEMENT IS                                                                              -- now the table may be read
    n NUMBER;
  BEGIN
    FOR i IN 1 .. g_depts.COUNT LOOP
      SELECT COUNT(*) INTO n FROM emp WHERE dept_id = g_depts(i);
      IF n > 5 THEN RAISE_APPLICATION_ERROR(-20003, 'Department is full'); END IF;
    END LOOP;
  END AFTER STATEMENT;
END;
/
```
During an INSERT of many rows, a row trigger would see a half-finished table, and Oracle forbids that. The compound trigger waits until the statement is done. An `AUTONOMOUS_TRANSACTION`, often given as a trick, makes the error go away and gives a **wrong** answer, since it cannot see the new rows. Even this version is not safe if two sessions insert at the same moment.

### Is `WHEN OTHERS THEN NULL` ever right?
```sql
-- not run: PL/SQL
BEGIN
  pay.raise_salary(7, 5);
EXCEPTION
  WHEN NO_DATA_FOUND THEN
    NULL;                                                          -- one known case, on purpose
  WHEN OTHERS THEN
    log_error(SQLERRM, DBMS_UTILITY.FORMAT_ERROR_BACKTRACE);       -- the text and the line number
    RAISE;                                                         -- pass it on
END;
/
```
With `THEN NULL`, the program says "done" while the salary did not change, and you hear about it from the employee. `log_error` should be an autonomous transaction, so that the log entry survives the rollback. The same rule holds in Java: an empty `catch (Exception e) { }` is the same mistake.

### Read consistency and ORA-01555?
```sql
-- not run: Oracle, two sessions
-- 10:00  session A: SELECT SUM(balance) FROM accounts;     runs for ten minutes
-- 10:05  session B: UPDATE accounts SET balance = 0 WHERE id = 9; COMMIT;
-- 10:10  session A gets the total as it was at 10:00
```
For account 9, A finds a changed block and rebuilds the old one from undo. Readers do not wait for writers, and writers do not wait for readers. If many changes have overwritten that undo in the meantime, A cannot rebuild it, and ORA-01555 follows. The classic cause is a loop that reads from a cursor and commits every hundred rows: it destroys the undo that it needs itself.

### Blocking vs deadlock?
```sql
-- not run: Oracle, two sessions
-- A: UPDATE acc SET b = b - 1 WHERE id = 1;
-- B: UPDATE acc SET b = b - 1 WHERE id = 2;
-- A: UPDATE acc SET b = b + 1 WHERE id = 2;     waits for B  (blocking)
-- B: UPDATE acc SET b = b + 1 WHERE id = 1;     waits for A  (deadlock: one of them gets ORA-00060)

SELECT id FROM acc WHERE id IN (1, 2) ORDER BY id FOR UPDATE;    -- the cure: everyone locks in the same order
```
After ORA-00060, the first update of that session still stands and still holds its lock. If the program ignores the error and commits, money has left one account and reached none. So: ROLLBACK, wait briefly, try again. Deadlocks that come regularly often have a simple cause, a foreign key without an index.

### What is a checkpoint?
```sql
-- not run: Oracle
SHOW PARAMETER fast_start_mttr_target      -- wanted recovery time in seconds
SELECT recovery_estimated_ios, estimated_mttr FROM v$instance_recovery;
```
At COMMIT, Oracle writes only the short redo entry to disk; the changed blocks stay in memory for now. That is why a commit is fast and still safe. The checkpoint says: "everything up to here is in the data files". After a crash, only the redo after that point is replayed, and then what was not committed is undone. A developer needs to know the idea, not the parameters.

### MongoDB vs a relational database?
```javascript
// MongoDB: one document, read in one go
db.orders.insertOne({ _id: 7, customer: { name: "Asha", city: "Pune" }, lines: [{ sku: "pen", qty: 2 }, { sku: "mug", qty: 1 }] })
db.orders.find({ "lines.sku": "pen" })
```
In SQL, these are three tables and two joins. If the screen always shows the whole order, the document suits it well. If someone asks "how many pens were sold per city?", or if Asha moves and her name sits in 500 documents, SQL is better. Oracle and PostgreSQL also store JSON, so you often need only one database. Choose by how the data is **read**, not by fashion.

### What is normalisation?
```sql
CREATE TABLE bad(order_id NUMBER(4), customer VARCHAR2(20), city VARCHAR2(20), items VARCHAR2(50));
INSERT INTO bad VALUES (1, 'Asha', 'Pune', 'pen,mug'), (2, 'Asha', 'Pune', 'pen');
UPDATE bad SET city = 'Goa' WHERE order_id = 1;
SELECT COUNT(DISTINCT city) FROM bad WHERE customer = 'Asha';     -- prints 2
```
Where does Asha live now? The table says two things at once. `items` breaks the first normal form (several values in a cell). `city` depends on the customer and not on the order, which breaks the third. The cure is three tables: `customers(id, name, city)`, `orders(id, customer_id)` and `order_items(order_id, product_id, qty)`. The price at the time of the order is copied into the order line on purpose, for that is a different fact from today's price.

### Dirty read, non-repeatable read, phantom read?
```java
String url = url();
try (var a = DriverManager.getConnection(url); var b = DriverManager.getConnection(url); var sa = a.createStatement(); var sb = b.createStatement()) {
    sa.execute("create table acc(id int primary key, bal int)"); sa.execute("insert into acc values(1, 100)");
    a.setAutoCommit(false); a.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED); b.setAutoCommit(false);
    sb.execute("update acc set bal = 50 where id = 1");
    try (var rs = sa.executeQuery("select bal from acc")) { rs.next(); System.out.println("not committed yet: " + rs.getInt(1)); }   // prints not committed yet: 100
    b.commit();
    try (var rs = sa.executeQuery("select bal from acc")) { rs.next(); System.out.println("committed: " + rs.getInt(1)); }           // prints committed: 50
}
```
The first line shows that there is no dirty read. The second is a **non-repeatable read**: the same query in the same transaction gave 100 and then 50. This is normal for READ COMMITTED, the default in Oracle and PostgreSQL. If a report must see one fixed state, use SERIALIZABLE or a read-only transaction in Oracle (`SET TRANSACTION READ ONLY`). For a single row you want to change, `FOR UPDATE` or a version column is enough.

### What kinds of trigger are there?
```sql
-- not run: PL/SQL
CREATE OR REPLACE TRIGGER emp_audit AFTER UPDATE OF salary ON emp FOR EACH ROW
WHEN (NEW.salary <> OLD.salary)
BEGIN
  INSERT INTO emp_history(emp_id, old_salary, new_salary, changed_by, changed_at)
  VALUES (:OLD.id, :OLD.salary, :NEW.salary, USER, SYSTIMESTAMP);
END;
/
```
This is a good use: it also catches changes that somebody makes by hand in SQL Developer. Bad uses are business rules and sending mail: nobody finds them, and the mail goes out even if the transaction is rolled back. Note the colon: `:NEW` in the body, `NEW` in the WHEN line. With a pool, `USER` is always the application; pass the real user through `DBMS_SESSION.SET_IDENTIFIER`.

### How do you see whether an index is used?
```sql
-- not run: Oracle
EXPLAIN PLAN FOR SELECT * FROM emp WHERE id = 7;
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY);
-- INDEX UNIQUE SCAN  exactly one entry
-- INDEX RANGE SCAN   a part of the index
-- INDEX FULL SCAN    the whole index, in order
-- TABLE ACCESS FULL  no index
SELECT name, total_access_count, last_used FROM dba_index_usage WHERE owner = 'HR';
```
"The index is used" does not mean "the query is fast". Look at the line `Predicate Information`: `access` means the index went straight to the rows, `filter` means rows were read and then thrown away. On a small test table, Oracle often reads the whole table, and rightly so. Test with realistic amounts of data.

### In a composite index, does column order matter?
```java
var index = new TreeMap<String, String>();                       // sorted, like an index on (dept_id, salary)
index.put("10|17000", "Ravi"); index.put("10|24000", "Asha"); index.put("20|14000", "Omar"); index.put("20|17000", "Li");
System.out.println(index.subMap("20|", "20|~").values());                                                              // prints [Omar, Li]
System.out.println(index.entrySet().stream().filter(e -> e.getKey().endsWith("|17000")).map(Map.Entry::getValue).toList()); // prints [Ravi, Li]
```
For department 20, the entries stand side by side: jump there and read. For salary 17000 they are scattered, so everything had to be looked at. For `WHERE dept_id = 20 AND salary > 15000`, the order `(dept_id, salary)` is right: first the exact value, then the range. If the index holds every column the query needs, the table is not touched at all, a "covering" index.

### What is the fill factor?
```sql
-- not run
CREATE INDEX ix_orders ON orders(created) WITH (FILLFACTOR = 90);    -- SQL Server and PostgreSQL
CREATE TABLE notes (id NUMBER, text VARCHAR2(4000)) PCTFREE 30;      -- Oracle: 30% of each block kept free for growing rows
```
Think of a full bookshelf: a new book in the middle means moving half of the books to another shelf (a "page split"). A little free space avoids it, but then there are more pages to read. If keys only grow, as with a sequence, new entries always go to the end, and 100% is fine. In Oracle, too little free space leads to *row migration*: the row moves away and leaves only a pointer.

### How do you design a schema?
```sql
CREATE TABLE customers(id NUMBER(9) PRIMARY KEY, email VARCHAR2(200) NOT NULL UNIQUE);
CREATE TABLE orders(id NUMBER(9) PRIMARY KEY, customer_id NUMBER(9) NOT NULL REFERENCES customers(id), status VARCHAR2(10) NOT NULL CHECK (status IN ('OPEN', 'PAID')));
CREATE TABLE order_lines(order_id NUMBER(9) REFERENCES orders(id), line_no NUMBER(3), sku VARCHAR2(20) NOT NULL, qty NUMBER(5) CHECK (qty > 0), cents NUMBER(12) NOT NULL, PRIMARY KEY (order_id, line_no));
INSERT INTO customers VALUES (1, 'a@x.com');
INSERT INTO orders VALUES (1, 1, 'OPEN');
INSERT INTO order_lines VALUES (1, 1, 'pen', 0, 150);        -- prints error
INSERT INTO orders VALUES (2, 1, 'PIAD');                    -- prints error
```
The database refused a quantity of 0 and a typing error in the status. The application checks this too, but scripts and other programs write to the same tables, and data lives longer than code. In an interview, say your steps aloud: things, relations, keys, rules, then the three most frequent queries and an index for each.

### `CHAR` vs `VARCHAR2`?
```sql
CREATE TABLE t(a CHAR(5), b VARCHAR2(5));
INSERT INTO t VALUES ('ab', '');
SELECT CASE WHEN b IS NULL THEN 'empty is null' ELSE 'empty is text' END FROM t;    -- prints empty is null
SELECT COUNT(*) FROM t WHERE b = '';                                                -- prints 0
```
We stored an empty string and got NULL back. This surprises everyone who comes from MySQL or PostgreSQL, and in Java it means that `""` comes back as `null`. Another catch: `VARCHAR2(10)` means 10 **bytes** by default, so ten letters with accents may not fit; write `VARCHAR2(10 CHAR)`.

### `NVL` vs `COALESCE`?
```sql
SELECT name, NVL(TO_CHAR(dept_id), 'none') FROM emp WHERE id IN (1, 5) ORDER BY id;
-- prints Asha | 10
-- prints Eva | none
SELECT COALESCE(NULL, NULL, 'third') FROM dual;           -- prints third
SELECT SUM(salary) / NULLIF(COUNT(manager_id) - 4, 0) FROM emp;   -- prints null
```
`NVL(x, slow_function())` calls the function even if `x` has a value; with `COALESCE` it is not called. `COALESCE` is standard SQL and works everywhere. The third line shows the partner `NULLIF`: it turns the 0 into NULL, so there is no "division by zero". Also remember that `AVG` and `COUNT(column)` leave NULLs out.

### What is a correlated subquery?
```sql
SELECT name FROM emp e WHERE salary > (SELECT AVG(salary) FROM emp x WHERE x.dept_id = e.dept_id) ORDER BY name;
-- prints Asha
-- prints Li
SELECT name FROM (SELECT name, salary, AVG(salary) OVER (PARTITION BY dept_id) AS a FROM emp WHERE dept_id IS NOT NULL) WHERE salary > a ORDER BY name;
-- prints Asha
-- prints Li
```
"Who earns more than the average of their own department?" is a classic. In the first version, the inner query uses `e.dept_id` from outside. The second reads the table once, works out the average beside each row, and gives the same answer. Oracle can often rewrite the first by itself, but the window version is easier to extend, for example to show the average too.

### `LAG`, `LEAD` and running totals?
```sql
SELECT name, salary - LAG(salary) OVER (ORDER BY hired) AS diff, SUM(salary) OVER (ORDER BY hired) AS running FROM emp ORDER BY hired;
-- prints Asha | null | 24000
-- prints Ravi | -7000 | 41000
-- prints Li | 0 | 58000
-- prints Omar | -3000 | 72000
-- prints Eva | -5000 | 81000
```
GROUP BY would press the rows together; a window function keeps each row and adds a value. Asha has nobody before her, hence null; `LAG(salary, 1, 0)` gives 0 instead. A detail about the running total: rows with the same date are added together by default. Write `ROWS UNBOUNDED PRECEDING` to go strictly row by row.
