# Oracle SQL and PL/SQL

Sixteen topic scripts that run from start to finish on Oracle Free 23ai. New to PL/SQL, or short of time? Read [PL/SQL in two minutes](plsql-summary.md) first.

## SQL

| Topic | Covers |
|---|---|
| [Filter, group, HAVING](sql-filter-group-having.md) | WHERE, GROUP BY, HAVING, DISTINCT, NULL handling |
| [Joins and sets](sql-joins-and-sets.md) | joins, anti/semi joins, UNION vs UNION ALL |
| [Subqueries and CTEs](sql-subqueries-cte.md) | scalar, correlated and inline-view subqueries, CTEs, hierarchies |
| [Ranking, duplicates, pagination](sql-ranking-duplicates-pagination.md) | the most-asked query problems |
| [DML, MERGE, transactions](sql-dml-merge-transactions.md) | INSERT/UPDATE/DELETE, MERGE, savepoints, locking |
| [Indexes and plans](sql-indexes-and-plans.md) | indexes, execution plans, views |

## PL/SQL

| Topic | Covers |
|---|---|
| [Records](plsql-records.md) | %TYPE, %ROWTYPE, RECORD, nested records |
| [Cursors](plsql-cursors.md) | implicit/explicit cursors, attributes, parameters, FOR UPDATE, REF CURSOR |
| [Associative arrays](plsql-associative-arrays.md) | associative arrays (index-by tables): in-memory key/value lookups, like a Java Map |
| [Nested tables and varrays](plsql-nested-tables-and-varrays.md) | nested tables and varrays inside PL/SQL |
| [Collections in tables](plsql-collections-in-tables.md) | object types, and varrays / nested tables stored in columns |
| [Bulk processing](plsql-bulk-processing.md) | BULK COLLECT, FORALL, batch commit, SAVE EXCEPTIONS |
| [Exceptions](plsql-exceptions.md) | predefined, named (EXCEPTION_INIT) and user-defined exceptions, logging, re-raising |
| [Procedures, functions, packages](plsql-procedures-functions-packages.md) | procedures (IN / OUT / IN OUT), functions, packages, dynamic SQL |
| [Triggers](plsql-triggers.md) | row triggers, WHEN clause, mutating table (ORA-04091), compound triggers, INSTEAD OF |
| [Sequences and record DML](plsql-sequences-and-dml-records.md) | sequences, identity columns, DML with records |

## Run it

You need a local Oracle database. With Docker:

```bash
docker run -d --name oracle -p 1521:1521 -e ORACLE_PASSWORD=<admin-password> gvenzl/oracle-free:23-slim-faststart
```

Then, from `code/oracle` in the repository:

```bash
sqlplus system/<admin-password>@//localhost:1521/FREEPDB1 @setup/00_create_user.sql   # once
sqlplus interview/Interview_1@//localhost:1521/FREEPDB1 @run_all.sql                  # everything
```

To study one topic, run `setup/01_schema_and_data.sql` and then that file. In SQL Developer, use **Run Script (F5)**. Everything lives in its own `INTERVIEW` schema, so your HR schema is never touched. `99_cleanup.sql` drops that whole user.

A few error messages in the output are deliberate, for example ORA-04091 in the trigger file.

