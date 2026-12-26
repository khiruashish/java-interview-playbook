-- TOPIC: INSERT/UPDATE/DELETE, MERGE, savepoints, locking
-- Every section rolls back.

-- 1. Raise department 30 by 1000. Always run the SELECT with the same WHERE first.
SELECT employee_id, salary FROM employees_copy WHERE department_id = 30 ORDER BY employee_id;
UPDATE employees_copy SET salary = salary + 1000 WHERE department_id = 30;

-- 2. SAVEPOINT undoes part of a transaction.
SAVEPOINT after_raise;
DELETE FROM employees_copy WHERE department_id = 30;
-- The delete is undone, the raise is still there
ROLLBACK TO after_raise;
SELECT employee_id, salary FROM employees_copy WHERE department_id = 30 ORDER BY employee_id;
ROLLBACK;

-- 3. MERGE = update if present, insert if not, in one statement.
DELETE FROM employees_copy WHERE employee_id = 110;
UPDATE employees_copy SET salary = 1 WHERE employee_id = 109;

MERGE INTO employees_copy t
USING (SELECT * FROM employees WHERE department_id = 100) s
ON    (t.employee_id = s.employee_id)
WHEN MATCHED THEN
  UPDATE SET t.salary = s.salary WHERE t.salary <> s.salary
WHEN NOT MATCHED THEN
  INSERT (employee_id, first_name, last_name, email, hire_date, job_id, salary, manager_id, department_id)
  VALUES (s.employee_id, s.first_name, s.last_name, s.email, s.hire_date, s.job_id, s.salary, s.manager_id, s.department_id);

-- Expected: 108 = 12000, 109 = 9000, 110 = 8200
SELECT employee_id, salary FROM employees_copy WHERE department_id = 100 ORDER BY employee_id;
ROLLBACK;

-- 4. Pessimistic lock: other writers wait. NOWAIT fails at once instead of hanging.
SELECT salary FROM employees_copy WHERE employee_id = 100 FOR UPDATE NOWAIT;
ROLLBACK;

-- 5. Optimistic lock: no lock while the user thinks. 0 rows updated = someone changed it first.
UPDATE employees_copy SET salary = 25000 WHERE employee_id = 100 AND salary = 24000;
ROLLBACK;

-- DELETE  : removes chosen rows, fires row triggers, can be rolled back.
-- TRUNCATE: DDL, empties the table, COMMITS IMPLICITLY, no row triggers.
-- DROP    : removes the table itself (recoverable from the recycle bin unless PURGE).
