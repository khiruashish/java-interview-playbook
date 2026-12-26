-- TOPIC: row triggers, WHEN clause, mutating table (ORA-04091), compound triggers, INSTEAD OF
--
-- Common bugs this avoids:
--   * Selecting the average into the wrong variable: the other stays NULL and the check never fires.
--   * Running on DELETE, where every :NEW value is NULL.
--   * Firing on INSERT but not on UPDATE, which is when raises actually happen.
SET SERVEROUTPUT ON

-- 1. Simple row trigger with a WHEN clause (no colon before NEW inside WHEN).
CREATE OR REPLACE TRIGGER ec_max_salary_trg
  BEFORE INSERT OR UPDATE OF salary ON employees_copy
  FOR EACH ROW WHEN (NEW.salary > 50000)
BEGIN
  RAISE_APPLICATION_ERROR(-20006, 'A salary cannot be higher than 50000');
END;
/
BEGIN
  UPDATE employees_copy SET salary = 60000 WHERE employee_id = 100;
EXCEPTION
  WHEN OTHERS THEN DBMS_OUTPUT.PUT_LINE(SUBSTR(SQLERRM, 1, 48));
END;
/
DROP TRIGGER ec_max_salary_trg;

-- 2. MUTATING TABLE: a row trigger may not query the table that is being changed.
CREATE OR REPLACE TRIGGER ec_mutating_trg
  BEFORE UPDATE OF salary ON employees_copy
  FOR EACH ROW
DECLARE
  v_avg NUMBER;
BEGIN
  SELECT AVG(salary) INTO v_avg FROM employees_copy WHERE department_id = :NEW.department_id;
END;
/
BEGIN
  UPDATE employees_copy SET salary = salary + 1 WHERE employee_id = 103;
EXCEPTION
  WHEN OTHERS THEN DBMS_OUTPUT.PUT_LINE('ORA' || SQLCODE || ' mutating table');
END;
/
DROP TRIGGER ec_mutating_trg;

-- 3. FIX: a compound trigger reads the averages once BEFORE the statement, then checks each row.
CREATE OR REPLACE TRIGGER ec_raise_limit_trg
  FOR INSERT OR UPDATE OF salary ON employees_copy
  COMPOUND TRIGGER
  c_limit_pct CONSTANT NUMBER := 60;       -- at most 60% above the department average
  TYPE t_avg IS TABLE OF NUMBER INDEX BY PLS_INTEGER;
  l_avg t_avg;

  BEFORE STATEMENT IS
  BEGIN
    FOR r IN (SELECT department_id, AVG(salary) AS avg_sal FROM employees_copy
              WHERE department_id IS NOT NULL GROUP BY department_id) LOOP
      l_avg(r.department_id) := r.avg_sal;
    END LOOP;
  END BEFORE STATEMENT;

  BEFORE EACH ROW IS
  BEGIN
    IF :NEW.department_id IS NOT NULL AND l_avg.EXISTS(:NEW.department_id)
       AND :NEW.salary > l_avg(:NEW.department_id) * (1 + c_limit_pct / 100) THEN
      RAISE_APPLICATION_ERROR(-20005, 'Salary is more than ' || c_limit_pct || '% above the department average');
    END IF;
  END BEFORE EACH ROW;
END ec_raise_limit_trg;
/
BEGIN
  UPDATE employees_copy SET salary = 6500 WHERE employee_id = 104;     -- limit is 5760 * 1.6 = 9216
  DBMS_OUTPUT.PUT_LINE('6500 accepted');
  UPDATE employees_copy SET salary = 9500 WHERE employee_id = 104;
EXCEPTION
  WHEN OTHERS THEN DBMS_OUTPUT.PUT_LINE('9500 rejected');
END;
/
ROLLBACK;
DROP TRIGGER ec_raise_limit_trg;

-- 4. INSTEAD OF: makes a join view writable.
CREATE OR REPLACE VIEW emp_dept_v AS
SELECT e.employee_id, e.first_name, d.department_name
FROM   employees_copy e JOIN departments d ON d.department_id = e.department_id;

CREATE OR REPLACE TRIGGER emp_dept_v_trg
  INSTEAD OF UPDATE ON emp_dept_v FOR EACH ROW
BEGIN
  UPDATE employees_copy
  SET    first_name    = :NEW.first_name,
         department_id = (SELECT department_id FROM departments WHERE department_name = :NEW.department_name)
  WHERE  employee_id   = :OLD.employee_id;
END;
/
UPDATE emp_dept_v SET department_name = 'Finance' WHERE employee_id = 107;
SELECT employee_id, department_name FROM emp_dept_v WHERE employee_id = 107;
ROLLBACK;
-- Also drops its trigger
DROP VIEW emp_dept_v;
