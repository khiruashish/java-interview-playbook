-- TOPIC: associative arrays (index-by tables): in-memory key/value lookups, like a Java Map
SET SERVEROUTPUT ON

-- 1. Sparse integer keys. Walk with FIRST/NEXT, because 1..COUNT would hit keys that do not exist.
DECLARE
  TYPE t_names IS TABLE OF VARCHAR2(50) INDEX BY PLS_INTEGER;
  l_names t_names;
  i       PLS_INTEGER;
BEGIN
  l_names(100) := 'Bob';
  l_names(120) := 'Sue';
  i := l_names.FIRST;
  WHILE i IS NOT NULL LOOP
    DBMS_OUTPUT.PUT_LINE(i || ' ' || l_names(i));
    i := l_names.NEXT(i);
  END LOOP;
END;
/

-- 2. String keys holding whole rows; keys come back sorted. Also LAST/PRIOR, EXISTS and DELETE.
DECLARE
  TYPE t_emps IS TABLE OF employees%ROWTYPE INDEX BY employees.email%TYPE;
  l_emps t_emps;
  k      employees.email%TYPE;
BEGIN
  -- One query, instead of one SELECT per id inside a 100..110 loop
  FOR r IN (SELECT * FROM employees WHERE department_id = 60) LOOP
    l_emps(r.email) := r;
  END LOOP;

  k := l_emps.LAST;                        -- descending order
  WHILE k IS NOT NULL LOOP
    DBMS_OUTPUT.PUT_LINE(k || ' -> ' || l_emps(k).first_name);
    k := l_emps.PRIOR(k);
  END LOOP;

  l_emps.DELETE('AHUNOLD');
  DBMS_OUTPUT.PUT_LINE('left: ' || l_emps.COUNT || ', AHUNOLD exists: ' ||
                       CASE WHEN l_emps.EXISTS('AHUNOLD') THEN 'yes' ELSE 'no' END);
END;
/

-- 3. Typical use: cache a small lookup table to avoid repeated queries.
DECLARE
  TYPE t_dept_names IS TABLE OF departments.department_name%TYPE INDEX BY PLS_INTEGER;
  l_dept t_dept_names;
BEGIN
  FOR d IN (SELECT department_id, department_name FROM departments) LOOP
    l_dept(d.department_id) := d.department_name;
  END LOOP;
  FOR e IN (SELECT first_name, department_id FROM employees WHERE employee_id IN (100, 103, 178) ORDER BY employee_id) LOOP
    DBMS_OUTPUT.PUT_LINE(e.first_name || ': ' ||
      CASE WHEN e.department_id IS NOT NULL THEN l_dept(e.department_id) ELSE 'no department' END);
  END LOOP;
END;
/
