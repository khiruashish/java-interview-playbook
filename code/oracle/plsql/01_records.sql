-- TOPIC: %TYPE, %ROWTYPE, RECORD, nested records
SET SERVEROUTPUT ON

-- 1. %TYPE: the variable follows the column's type, even if the column changes later.
DECLARE
  v_name   VARCHAR2(50);
  v_salary employees.salary%TYPE;
BEGIN
  SELECT first_name || ' ' || last_name, salary INTO v_name, v_salary
  FROM   employees WHERE employee_id = 110;
  DBMS_OUTPUT.PUT_LINE('The salary of ' || v_name || ' is ' || v_salary);
END;
/

-- 2. %ROWTYPE: a whole row. Changing the variable does NOT change the table.
DECLARE
  r_emp employees%ROWTYPE;
BEGIN
  SELECT * INTO r_emp FROM employees WHERE employee_id = 101;
  r_emp.salary := 20000;
  DBMS_OUTPUT.PUT_LINE(r_emp.first_name || ' in memory: ' || r_emp.salary);
  SELECT salary INTO r_emp.salary FROM employees WHERE employee_id = 101;
  DBMS_OUTPUT.PUT_LINE(r_emp.first_name || ' in table : ' || r_emp.salary);
END;
/

-- 3. Your own RECORD, with another record nested inside it.
DECLARE
  TYPE t_edu IS RECORD (university VARCHAR2(100), graduated DATE);
  TYPE t_emp IS RECORD (
    first_name employees.first_name%TYPE,
    salary     employees.salary%TYPE NOT NULL DEFAULT 1000,
    dept       departments%ROWTYPE,
    education  t_edu
  );
  r_emp t_emp;
BEGIN
  SELECT first_name, salary INTO r_emp.first_name, r_emp.salary
  FROM   employees WHERE employee_id = 146;
  SELECT d.* INTO r_emp.dept
  FROM   departments d JOIN employees e ON e.department_id = d.department_id
  WHERE  e.employee_id = 146;

  r_emp.education.university := 'Oxford';
  r_emp.education.graduated  := DATE '2013-01-01';   -- was '01-JAN-13': depends on session settings

  DBMS_OUTPUT.PUT_LINE(r_emp.first_name || ', ' || r_emp.dept.department_name || ', ' ||
                       r_emp.education.university || ' ' || TO_CHAR(r_emp.education.graduated, 'YYYY'));
END;
/
