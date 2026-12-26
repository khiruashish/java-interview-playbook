-- TOPIC: sequences, identity columns, DML with records
SET SERVEROUTPUT ON

CREATE SEQUENCE employee_id_seq START WITH 207 INCREMENT BY 1 CACHE 20;

-- 1. NEXTVAL written twice in ONE SQL statement returns the SAME number for that row.
--    (The old Sequences.md said the id and the name would not match. They do.)
INSERT INTO employees_copy (employee_id, first_name, last_name, email, hire_date, job_id, salary)
VALUES (employee_id_seq.NEXTVAL, 'employee#' || employee_id_seq.NEXTVAL, 'temp', 'T1', SYSDATE, 'IT_PROG', 1000);
SELECT employee_id, first_name FROM employees_copy WHERE last_name = 'temp';

-- 2. RETURNING gives you the generated key without a second query.
DECLARE
  v_id employees_copy.employee_id%TYPE;
BEGIN
  INSERT INTO employees_copy (employee_id, last_name, email, hire_date, job_id, salary)
  VALUES (employee_id_seq.NEXTVAL, 'temp', 'T2', SYSDATE, 'IT_PROG', 1000)
  RETURNING employee_id INTO v_id;
  DBMS_OUTPUT.PUT_LINE('new id ' || v_id);
  ROLLBACK;                                -- the rows go; the used numbers do not come back (gaps are normal)
END;
/
DROP SEQUENCE employee_id_seq;

-- 3. Since 12c an identity column manages its own sequence.
CREATE TABLE tickets (id NUMBER GENERATED ALWAYS AS IDENTITY PRIMARY KEY, title VARCHAR2(50));
INSERT INTO tickets (title) VALUES ('first');
SELECT id, title FROM tickets;
DROP TABLE tickets PURGE;

-- 4. Whole-row DML with a record: INSERT ... VALUES r and UPDATE ... SET ROW = r.
-- Structure only
CREATE TABLE retired_employees AS SELECT * FROM employees WHERE 1 = 2;
DECLARE
  r_emp employees%ROWTYPE;
BEGIN
  SELECT * INTO r_emp FROM employees WHERE employee_id = 104;
  INSERT INTO retired_employees VALUES r_emp;
  r_emp.salary         := 10;
  r_emp.commission_pct := 0;
  UPDATE retired_employees SET ROW = r_emp WHERE employee_id = r_emp.employee_id;
  DBMS_OUTPUT.PUT_LINE('rows updated ' || SQL%ROWCOUNT);
END;
/
SELECT employee_id, salary, commission_pct FROM retired_employees;
DROP TABLE retired_employees PURGE;

-- 5. A range needs no loop: one DELETE replaces ten.
DELETE FROM employees_copy WHERE employee_id BETWEEN 207 AND 226;
ROLLBACK;
