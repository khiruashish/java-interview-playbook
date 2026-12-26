-- TOPIC: BULK COLLECT, FORALL, batch commit, SAVE EXCEPTIONS
-- Why: each SQL call from PL/SQL is a context switch. Bulk operations send many rows per switch.
-- First choice is still a single SQL statement; use bulk PL/SQL when the logic will not fit in one.
SET SERVEROUTPUT ON

CREATE TABLE salary_history (employee_id NUMBER PRIMARY KEY, salary NUMBER CHECK (salary < 20000), insert_date DATE);

-- 1. Best when it fits: one statement.
INSERT INTO salary_history (employee_id, salary, insert_date)
SELECT employee_id, salary * 1.2, SYSDATE FROM employees WHERE department_id = 60;
ROLLBACK;

-- 2. "Insert in blocks and commit every N rows": LIMIT caps memory, FORALL inserts the batch.
DECLARE
  c_batch CONSTANT PLS_INTEGER := 5;       -- 100 to 1000 in real jobs
  CURSOR c_emps IS SELECT employee_id, salary FROM employees WHERE salary < 16000 ORDER BY employee_id;
  TYPE t_rows IS TABLE OF c_emps%ROWTYPE;
  l_rows t_rows;
BEGIN
  OPEN c_emps;
  LOOP
    FETCH c_emps BULK COLLECT INTO l_rows LIMIT c_batch;
    EXIT WHEN l_rows.COUNT = 0;            -- NOT %NOTFOUND: that skips the last, partly filled batch
    FORALL i IN 1 .. l_rows.COUNT
      INSERT INTO salary_history VALUES (l_rows(i).employee_id, l_rows(i).salary * 1.2, SYSDATE);
    DBMS_OUTPUT.PUT_LINE('batch of ' || SQL%ROWCOUNT);
    COMMIT;                                -- a restart must then be able to skip finished rows
  END LOOP;
  CLOSE c_emps;
END;
/
SELECT COUNT(*) AS loaded FROM salary_history;
TRUNCATE TABLE salary_history;

-- 3. SAVE EXCEPTIONS: load the good rows, report the bad ones. King (24000) breaks the CHECK.
DECLARE
  TYPE t_rows IS TABLE OF employees%ROWTYPE;
  l_rows      t_rows;
  bulk_errors EXCEPTION;
  PRAGMA EXCEPTION_INIT(bulk_errors, -24381);
BEGIN
  SELECT * BULK COLLECT INTO l_rows FROM employees WHERE department_id = 90 ORDER BY employee_id;
  BEGIN
    FORALL i IN 1 .. l_rows.COUNT SAVE EXCEPTIONS
      INSERT INTO salary_history VALUES (l_rows(i).employee_id, l_rows(i).salary, SYSDATE);
  EXCEPTION
    WHEN bulk_errors THEN
      FOR j IN 1 .. SQL%BULK_EXCEPTIONS.COUNT LOOP
        DBMS_OUTPUT.PUT_LINE('employee ' || l_rows(SQL%BULK_EXCEPTIONS(j).ERROR_INDEX).employee_id ||
                             ' failed: ' || SQLERRM(-SQL%BULK_EXCEPTIONS(j).ERROR_CODE));
      END LOOP;
  END;
END;
/
SELECT employee_id, salary FROM salary_history ORDER BY employee_id;

DROP TABLE salary_history PURGE;
