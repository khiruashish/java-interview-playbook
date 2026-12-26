# PL/SQL in two minutes

A two-minute review of PL/SQL. Runnable code is linked in the last column. The snippets on this page were **not run**.

## Core points

| Topic | Remember | File |
|---|---|---|
| Blocks | `DECLARE`, `BEGIN`, `EXCEPTION`, `END`. Only BEGIN and END are required | all |
| Variables | Use `%TYPE` and `%ROWTYPE`, so code follows the table | [01](plsql-records.md) |
| NULL | `NULL AND FALSE` is false, `NULL OR TRUE` is true, otherwise NULL. An IF on NULL goes to ELSE | – |
| FOR loop | The counter is declared for you, cannot be changed, and ends with the loop | [02](plsql-cursors.md) |
| Cursors | Open, fetch, check, close. A cursor FOR loop does all four | [02](plsql-cursors.md) |
| Collections | Associative array: any key, memory only. Varray: fixed limit. Nested table: no limit | [03](plsql-associative-arrays.md), [04](plsql-nested-tables-and-varrays.md) |
| Exceptions | Named, linked with `EXCEPTION_INIT`, or your own. `RAISE_APPLICATION_ERROR` uses -20000 to -20999 | [07](plsql-exceptions.md) |
| Procedures, functions | IN, OUT, IN OUT. Call with names: `p_id => 10` | [08](plsql-procedures-functions-packages.md) |
| Packages | Spec is public, body is private. Variables last for the session | [08](plsql-procedures-functions-packages.md) |
| Triggers | `:OLD` is null on insert, `:NEW` on delete. No colon inside `WHEN (...)` | [09](plsql-triggers.md) |

## Questions

### Can you overload a procedure?

Yes, inside a package or block, but not standalone ones. Parameters must differ in number, order or type family. A different return type is not enough.

### Table function vs pipelined function?

Both are queried like a table. A normal one builds the whole collection first; a pipelined one returns rows as they are ready with `PIPE ROW`, which uses less memory.

### What can stop a function being used in SQL?

OUT parameters, a commit, or DML when it is called from a query.

### What is dynamic SQL, and when do you use it?

SQL built as text at run time, for DDL in a block or when a table name is not known earlier.

```sql
EXECUTE IMMEDIATE 'SELECT salary FROM employees WHERE employee_id = :id' INTO v_sal USING v_id;
```

Bind values with `USING`. Names cannot be bound, so check them with `DBMS_ASSERT`. Use `DBMS_SQL` only when the number of columns or binds is unknown.

### `FOR UPDATE NOWAIT` vs `WAIT n` vs `SKIP LOCKED`?

Fail at once, wait n seconds, or skip rows others hold. `SKIP LOCKED` is good for work queues.

### What does `INSTEAD OF` do?

It handles DML on a view that cannot be updated directly. It works only on views.

### What does `SERIALLY_REUSABLE` do?

Package variables last for one call, not the whole session, which saves memory.

### BLOB, CLOB, NCLOB, BFILE?

Binary, text, national-character text, and a read-only pointer to a file on the database server. BFILE data is not part of a transaction. LOB columns cannot be used in ORDER BY, GROUP BY, DISTINCT or a primary key.

## Corrections

| Older material says | Now |
|---|---|
| Names have at most 30 characters | 128 bytes since Oracle 12.2 |
| `UTL_FILE_DIR` parameter | No longer supported since 18c. Use `CREATE DIRECTORY` |
| `DBMS_NETWORK_ACL_ADMIN.CREATE_ACL` | Deprecated since 12c. Use `APPEND_HOST_ACE` |
| `LONG`, `LONG RAW` | Use `CLOB`, `BLOB` |
| `(+)` joins | Use `LEFT JOIN` |
| `BOOLEAN` only in PL/SQL | Also a column type since 23ai |
