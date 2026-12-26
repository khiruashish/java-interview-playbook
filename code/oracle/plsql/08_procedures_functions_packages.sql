-- TOPIC: procedures (IN / OUT / IN OUT), functions, packages, dynamic SQL
--
-- Common bugs this avoids:
--   * A factor declared as PLS_INTEGER := 1.10 rounds to 1, so nobody gets a raise. Money and rates must be NUMBER.
--   * "salary * factor + salary * commission_pct" silently adds commission to base pay.
--   * A factor of 1.2 printed as "1.2 percent". Here you pass a percentage: 20 means +20%.
--   * An average that divides by zero when a department has no employees.
SET SERVEROUTPUT ON

-- 1. Procedure: does something. One UPDATE replaces the cursor loop, RETURNING reports the result.
CREATE OR REPLACE PROCEDURE increase_salaries (
  p_percent       IN  NUMBER,
  p_department_id IN  employees_copy.department_id%TYPE,
  p_count         OUT PLS_INTEGER,
  p_new_total     OUT NUMBER
) AS
BEGIN
  IF p_percent IS NULL OR p_percent <= 0 THEN
    RAISE_APPLICATION_ERROR(-20001, 'Percent must be greater than 0');
  END IF;
  UPDATE employees_copy
  SET    salary = salary * (1 + p_percent / 100)
  WHERE  department_id = p_department_id
  RETURNING SUM(salary) INTO p_new_total;
  p_count := SQL%ROWCOUNT;                 -- no COMMIT here: the caller owns the transaction
END increase_salaries;
/
DECLARE
  v_count PLS_INTEGER;
  v_total NUMBER;
BEGIN
  increase_salaries(p_percent => 20, p_department_id => 90, p_count => v_count, p_new_total => v_total);
  DBMS_OUTPUT.PUT_LINE(v_count || ' employees, new total ' || v_total);        -- 3, 69600
  increase_salaries(p_percent => 20, p_department_id => 190, p_count => v_count, p_new_total => v_total);
  DBMS_OUTPUT.PUT_LINE(v_count || ' employees in an empty department');         -- 0, no error
  ROLLBACK;
END;
/

-- 2. IN OUT: the caller's value goes in and comes back changed.
CREATE OR REPLACE PROCEDURE format_phone (p_phone IN OUT VARCHAR2) AS
BEGIN
  p_phone := REGEXP_REPLACE(p_phone, '[^0-9]', '');
END;
/
DECLARE
  v_phone VARCHAR2(20) := '515.123.4567';
BEGIN
  format_phone(v_phone);
  DBMS_OUTPUT.PUT_LINE(v_phone);
END;
/

-- 3. Function: returns a value and can be used in SQL, as long as it does no DML there.
CREATE OR REPLACE FUNCTION get_avg_sal (p_dept_id departments.department_id%TYPE) RETURN NUMBER AS
  v_avg NUMBER;
BEGIN
  SELECT AVG(salary) INTO v_avg FROM employees WHERE department_id = p_dept_id;
  RETURN ROUND(v_avg, 2);                  -- an aggregate always returns a row, so no NO_DATA_FOUND
END;
/
SELECT department_name, get_avg_sal(department_id) AS avg_sal FROM departments ORDER BY department_id;

-- 4. Package: the spec is public, the body holds the code plus private helpers.
CREATE OR REPLACE PACKAGE emp_pkg AS
  c_max_salary CONSTANT NUMBER := 50000;
  PROCEDURE set_salary (p_id employees_copy.employee_id%TYPE, p_salary NUMBER);
  PROCEDURE set_salary (p_email VARCHAR2, p_salary NUMBER);      -- overloading
END emp_pkg;
/
CREATE OR REPLACE PACKAGE BODY emp_pkg AS
  PROCEDURE check_salary (p_salary NUMBER) IS                    -- private: not in the spec
  BEGIN
    IF p_salary > c_max_salary THEN
      RAISE_APPLICATION_ERROR(-20002, 'Salary is above ' || c_max_salary);
    END IF;
  END;

  PROCEDURE set_salary (p_id employees_copy.employee_id%TYPE, p_salary NUMBER) IS
  BEGIN
    check_salary(p_salary);
    UPDATE employees_copy SET salary = p_salary WHERE employee_id = p_id;
    IF SQL%ROWCOUNT = 0 THEN RAISE NO_DATA_FOUND; END IF;        -- an UPDATE never raises this itself
  END;

  PROCEDURE set_salary (p_email VARCHAR2, p_salary NUMBER) IS
    v_id employees_copy.employee_id%TYPE;
  BEGIN
    SELECT employee_id INTO v_id FROM employees_copy WHERE email = p_email;
    set_salary(v_id, p_salary);
  END;
END emp_pkg;
/
BEGIN
  emp_pkg.set_salary(p_email => 'SKING', p_salary => 60000);
EXCEPTION
  WHEN OTHERS THEN DBMS_OUTPUT.PUT_LINE(SQLERRM);
END;
/

-- 5. Dynamic SQL: values go in as BINDS; object names cannot be bound, so validate them.
CREATE OR REPLACE FUNCTION count_rows (p_table VARCHAR2, p_dept NUMBER) RETURN NUMBER AS
  v_n NUMBER;
BEGIN
  EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ' || DBMS_ASSERT.SQL_OBJECT_NAME(p_table) || ' WHERE department_id = :d'
    INTO v_n USING p_dept;
  RETURN v_n;
END;
/
SELECT count_rows('EMPLOYEES', 60) AS it_staff FROM dual;

DROP PROCEDURE increase_salaries;
DROP PROCEDURE format_phone;
DROP FUNCTION get_avg_sal;
DROP FUNCTION count_rows;
DROP PACKAGE emp_pkg;
