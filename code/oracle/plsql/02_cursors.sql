-- TOPIC: implicit/explicit cursors, attributes, parameters, FOR UPDATE, REF CURSOR
SET SERVEROUTPUT ON

-- 1. Implicit cursor: SQL%ROWCOUNT describes the last DML statement.
BEGIN
  UPDATE employees_copy SET salary = salary WHERE department_id = 60;
  DBMS_OUTPUT.PUT_LINE('Rows updated: ' || SQL%ROWCOUNT);
  ROLLBACK;
END;
/

-- 2. Explicit cursor: OPEN, FETCH, test %NOTFOUND straight after the fetch, CLOSE.
DECLARE
  CURSOR c_emps IS SELECT first_name, last_name FROM employees WHERE department_id = 30 ORDER BY employee_id;
  r_emp c_emps%ROWTYPE;
BEGIN
  OPEN c_emps;
  LOOP
    FETCH c_emps INTO r_emp;
    EXIT WHEN c_emps%NOTFOUND;             -- before using r_emp, or the last row prints twice
    DBMS_OUTPUT.PUT_LINE(c_emps%ROWCOUNT || ' ' || r_emp.first_name || ' ' || r_emp.last_name);
  END LOOP;
  CLOSE c_emps;
  IF NOT c_emps%ISOPEN THEN DBMS_OUTPUT.PUT_LINE('closed'); END IF;
END;
/

-- 3. Same with WHILE: needs one FETCH before the loop and one inside it.
DECLARE
  CURSOR c_emps IS SELECT first_name FROM employees WHERE department_id = 30 ORDER BY employee_id;
  v_name employees.first_name%TYPE;
BEGIN
  OPEN c_emps;
  FETCH c_emps INTO v_name;
  WHILE c_emps%FOUND LOOP
    DBMS_OUTPUT.PUT_LINE(v_name);
    FETCH c_emps INTO v_name;
  END LOOP;
  CLOSE c_emps;
END;
/

-- 4. Cursor FOR loop: PREFER THIS. Opens, fetches, closes itself, and closes on an exception too.
BEGIN
  FOR r IN (SELECT employee_id, first_name FROM employees WHERE department_id = 30 ORDER BY employee_id) LOOP
    DBMS_OUTPUT.PUT_LINE(r.employee_id || ' ' || r.first_name);
  END LOOP;
END;
/

-- 5. Parameters: one cursor, different inputs.
DECLARE
  CURSOR c_emps (p_dept_id NUMBER, p_job_id VARCHAR2) IS
    SELECT first_name FROM employees
    WHERE  department_id = p_dept_id AND job_id = p_job_id ORDER BY employee_id;
BEGIN
  FOR r IN c_emps(50, 'ST_MAN') LOOP DBMS_OUTPUT.PUT_LINE('ST_MAN ' || r.first_name); END LOOP;
  FOR r IN c_emps(80, 'SA_MAN') LOOP DBMS_OUTPUT.PUT_LINE('SA_MAN ' || r.first_name); END LOOP;
END;
/

-- 6. FOR UPDATE locks the rows at OPEN; WHERE CURRENT OF updates the row just fetched.
DECLARE
  CURSOR c_emps IS SELECT salary FROM employees_copy WHERE department_id = 60 FOR UPDATE OF salary;
BEGIN
  FOR r IN c_emps LOOP
    UPDATE employees_copy SET salary = r.salary * 1.05 WHERE CURRENT OF c_emps;
  END LOOP;
  ROLLBACK;                                -- commit or roll back AFTER the loop, never inside it
END;
/

-- 7. REF CURSOR: a cursor variable. This is how a procedure returns rows to Java (JDBC).
DECLARE
  c_any  SYS_REFCURSOR;
  v_max  departments.department_id%TYPE := 60;
  v_name VARCHAR2(50);
BEGIN
  OPEN c_any FOR SELECT department_name FROM departments WHERE department_id <= v_max ORDER BY department_id;
  LOOP
    FETCH c_any INTO v_name;
    EXIT WHEN c_any%NOTFOUND;
    DBMS_OUTPUT.PUT_LINE(v_name);
  END LOOP;
  CLOSE c_any;
END;
/
