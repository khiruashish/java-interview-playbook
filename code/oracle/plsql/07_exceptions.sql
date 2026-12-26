-- TOPIC: predefined, named (EXCEPTION_INIT) and user-defined exceptions, logging, re-raising
SET SERVEROUTPUT ON

-- 1. Predefined exceptions. An inner block lets the outer one carry on.
DECLARE
  v_name    employees.first_name%TYPE;
  v_dept_id employees.department_id%TYPE;
BEGIN
  SELECT first_name INTO v_name FROM employees WHERE employee_id = 103;
  BEGIN
    SELECT department_id INTO v_dept_id FROM employees WHERE first_name = v_name;  -- two Alexanders
  EXCEPTION
    WHEN TOO_MANY_ROWS THEN DBMS_OUTPUT.PUT_LINE('More than one ' || v_name);
  END;
  SELECT first_name INTO v_name FROM employees WHERE employee_id = -1;
EXCEPTION
  WHEN NO_DATA_FOUND THEN DBMS_OUTPUT.PUT_LINE('No employee with that id');
END;
/

-- 2. Give an Oracle error number a name. ORA-01407 = cannot update to NULL.
DECLARE
  cannot_be_null EXCEPTION;
  PRAGMA EXCEPTION_INIT(cannot_be_null, -1407);
BEGIN
  UPDATE employees_copy SET email = NULL WHERE employee_id = 100;
EXCEPTION
  WHEN cannot_be_null THEN DBMS_OUTPUT.PUT_LINE('Email is mandatory');
END;
/

-- 3. A business rule: raise your own exception.
DECLARE
  too_high_salary EXCEPTION;
  v_salary employees.salary%TYPE;          -- was PLS_INTEGER, which rounds the salary
BEGIN
  SELECT salary INTO v_salary FROM employees WHERE employee_id = 100;
  IF v_salary > 20000 THEN RAISE too_high_salary; END IF;
EXCEPTION
  WHEN too_high_salary THEN DBMS_OUTPUT.PUT_LINE('Salary ' || v_salary || ' needs approval');
END;
/

-- 4. WHEN OTHERS: log, then RAISE. Without RAISE the caller believes the call succeeded.
--    The autonomous transaction keeps the log row even though the caller rolls back.
CREATE TABLE error_log (logged_at TIMESTAMP DEFAULT SYSTIMESTAMP, message VARCHAR2(4000), backtrace VARCHAR2(4000));

CREATE OR REPLACE PROCEDURE log_error (p_message VARCHAR2, p_backtrace VARCHAR2) AS
  PRAGMA AUTONOMOUS_TRANSACTION;
BEGIN
  INSERT INTO error_log (message, backtrace) VALUES (SUBSTR(p_message, 1, 4000), SUBSTR(p_backtrace, 1, 4000));
  COMMIT;
END;
/
BEGIN
  BEGIN
    UPDATE employees_copy SET salary = salary / 0 WHERE employee_id = 100;
  EXCEPTION
    WHEN OTHERS THEN
      log_error(SQLERRM, DBMS_UTILITY.FORMAT_ERROR_BACKTRACE);   -- backtrace gives the failing line
      ROLLBACK;
      RAISE;
  END;
EXCEPTION
  WHEN ZERO_DIVIDE THEN DBMS_OUTPUT.PUT_LINE('Caller still sees the error');
END;
/
SELECT message FROM error_log;

DROP PROCEDURE log_error;
DROP TABLE error_log PURGE;
