-- TOPIC: nested tables and varrays inside PL/SQL
--
--                    Associative array   Nested table         VARRAY
-- Size limit         none                none                 fixed maximum
-- Needs constructor  no                  yes                  yes
-- Can have gaps      yes                 yes, after DELETE    no
-- Table column       no                  yes                  yes
SET SERVEROUTPUT ON

-- 1. Nested table: construct, EXTEND, assign.
DECLARE
  TYPE t_names IS TABLE OF VARCHAR2(50);
  l_names t_names := t_names('Alex', 'Bruce', 'John');
BEGIN
  l_names.EXTEND;
  l_names(l_names.LAST) := 'Bob';
  l_names.DELETE(2);                       -- leaves a gap: COUNT is 3 but LAST is still 4
  DBMS_OUTPUT.PUT_LINE('count ' || l_names.COUNT || ', last ' || l_names.LAST);
  FOR i IN 1 .. l_names.LAST LOOP          -- 1..COUNT would silently miss Bob
    IF l_names.EXISTS(i) THEN DBMS_OUTPUT.PUT_LINE(i || ' ' || l_names(i)); END IF;
  END LOOP;
END;
/

-- 2. BULK COLLECT instead of the EXTEND + SELECT-in-a-loop version.
DECLARE
  TYPE t_names IS TABLE OF employees.first_name%TYPE;
  l_names t_names;
BEGIN
  SELECT first_name BULK COLLECT INTO l_names FROM employees WHERE department_id = 60 ORDER BY employee_id;
  FOR i IN 1 .. l_names.COUNT LOOP         -- safe when empty; FIRST..LAST raises an error on NULL bounds
    DBMS_OUTPUT.PUT_LINE(l_names(i));
  END LOOP;
END;
/

-- 3. VARRAY: bounded. LIMIT is the maximum, COUNT is what is in use.
DECLARE
  TYPE t_top IS VARRAY(5) OF VARCHAR2(50);
  l_top t_top := t_top('Alex', 'Bruce', 'John', 'Bob');
BEGIN
  DBMS_OUTPUT.PUT_LINE('count ' || l_top.COUNT || ', limit ' || l_top.LIMIT);
  l_top.EXTEND(2);                         -- 6 > 5
EXCEPTION
  WHEN SUBSCRIPT_OUTSIDE_LIMIT THEN DBMS_OUTPUT.PUT_LINE('A varray cannot grow past its limit');
END;
/

-- 4. Schema-level type: shared by many programs. Drop it only AFTER the last use
--    (the old varray3 script dropped it first, so its block could not compile).
CREATE OR REPLACE TYPE t_name_list AS VARRAY(20) OF VARCHAR2(100);
/
DECLARE
  l_names t_name_list := t_name_list('Steven', 'Neena');
BEGIN
  FOR r IN (SELECT column_value AS name FROM TABLE(l_names)) LOOP
    DBMS_OUTPUT.PUT_LINE(r.name);
  END LOOP;
END;
/
DROP TYPE t_name_list;
