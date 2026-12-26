# SQL and Oracle

Runnable scripts for all of this are in [`../oracle`](../oracle/index.md).

## Queries

### Order of execution?

FROM/JOIN, WHERE, GROUP BY, HAVING, SELECT, ORDER BY, FETCH. That is why a SELECT alias works in ORDER BY but not in WHERE. (Oracle 23ai also accepts aliases in GROUP BY and HAVING.)

### WHERE vs HAVING?

WHERE filters rows before grouping; HAVING filters groups after. Put a condition in WHERE whenever you can: less to group.

### Nth highest salary?

`DENSE_RANK() OVER (ORDER BY salary DESC)` and filter on N.

!!! warning "Trap"

    Your 2025 notes use `ROW_NUMBER`. With 24000, 17000, 17000, 14000 it returns 17000 as "third highest"; the right answer is 14000.

### Find and delete duplicates?

Find: `GROUP BY ... HAVING COUNT(*) > 1`. Delete: keep `MIN(ROWID)` per group, or `ROW_NUMBER` when you want to choose which copy stays.

### Rows 21 to 50 of 10,000?

`ORDER BY id OFFSET 20 ROWS FETCH NEXT 30 ROWS ONLY`. Before 12c, use a nested ROWNUM query.

!!! warning "Trap"

    `WHERE ROWNUM > 20` returns nothing, because ROWNUM only advances when a row is accepted.

### UNION vs UNION ALL vs JOIN?

UNION ALL stacks rows; UNION also removes duplicates, which costs a sort or hash. A join puts tables side by side.

### `IN` vs `EXISTS`, and `NOT IN` with NULL?

Oracle usually optimises IN and EXISTS to the same semi-join. `NOT IN` returns no rows at all if the subquery contains one NULL, so prefer `NOT EXISTS`.

### DELETE vs TRUNCATE vs DROP?

DELETE: chosen rows, undoable, fires triggers. TRUNCATE: DDL, all rows, commits implicitly. DROP: removes the table.

### Primary vs unique vs foreign key?

Primary: unique and not null, one per table. Unique: allows NULLs. Foreign: the value must exist in the parent. Oracle does **not** index foreign keys for you; without an index, deleting a parent can lock the child table and block writers.

### View vs materialized view?

A view stores the query. A materialized view stores the result and must be refreshed.

### Star vs snowflake schema?

Star: a fact table with flat dimension tables; simple and fast to query. Snowflake: dimensions split into more tables; less repetition, more joins.

## Performance

### How do you tune a slow query?

1. Get the **actual** plan: `DBMS_XPLAN.DISPLAY_CURSOR(format => 'ALLSTATS LAST')`. `EXPLAIN PLAN` only predicts.
2. Compare estimated with actual rows. A big gap means stale statistics, skew or correlated columns.
3. Fix the cause: index, rewrite, statistics, partitioning. Hints come last.

### When is an index not used?

A function or implicit conversion on the column, a leading wildcard (`LIKE '%x'`), a query that returns much of the table, a composite index without its leading column (unless a skip scan helps), or stale statistics.

### What do indexes cost?

Slower writes, more redo and more space. Remove unused ones, making them INVISIBLE first.

### Clustered vs non-clustered index?

SQL Server terms. Clustered means the table itself is stored in key order, so there is only one. The closest thing in Oracle is an index-organized table; ordinary Oracle tables are heaps.

### Bind variables?

`:id` lets Oracle reuse the parsed statement and also prevents SQL injection.

### Join methods?

Nested loops: a small outer set with an indexed inner table. Hash join: large sets joined on equality. Sort-merge: useful for range joins or already sorted input.

## PL/SQL

### Procedure vs function?

A function returns a value and can be used in SQL. A procedure performs an action and returns data through OUT parameters.

### Why use a package?

Groups related code, hides private helpers, allows overloading and session state, and lets you recompile the body without invalidating callers.

### BULK COLLECT and FORALL?

They move many rows per switch between PL/SQL and SQL. Use `LIMIT` to protect memory, and leave the loop when the collection is empty, **not** on `%NOTFOUND`, which drops the last partial batch.

### Mutating table error (ORA-04091)?

A row trigger queried or changed the table it fires on. Use a compound trigger, or move the rule into a procedure.

### Is `WHEN OTHERS THEN NULL` ever right?

Almost never: it hides failures. Log with `DBMS_UTILITY.FORMAT_ERROR_BACKTRACE`, then `RAISE`.

### Read consistency and ORA-01555?

A query sees data as of its start, rebuilt from undo. "Snapshot too old" means that undo was overwritten: shorten the query, avoid committing inside the loop that is fetching, or enlarge undo.

### Blocking vs deadlock?

Blocking: one session waits for another and continues when it commits. Deadlock: they wait for each other. Oracle raises ORA-00060 and rolls back the *statement* of one session, **not its whole transaction** (some guides say "one transaction"). That session should then roll back and retry.

### What is a checkpoint?

The point up to which changed blocks have been written to data files. It limits how much redo must be replayed after a crash. More frequent checkpoints speed up recovery but add I/O.

### MongoDB vs a relational database?

MongoDB stores flexible documents, suits data read as a whole, and scales out by sharding. Relational suits joins, constraints and reporting. MongoDB has unique indexes and multi-document transactions, but does not enforce foreign keys.
