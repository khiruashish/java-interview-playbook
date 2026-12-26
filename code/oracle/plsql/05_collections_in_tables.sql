-- TOPIC: object types, and varrays / nested tables stored in columns
-- In real designs a normal child table (employee_phones) is usually better: easier to index, constrain and join.
SET SERVEROUTPUT ON

CREATE OR REPLACE TYPE t_phone AS OBJECT (p_type VARCHAR2(10), p_number VARCHAR2(50));
/
CREATE OR REPLACE TYPE t_phone_varray AS VARRAY(3) OF t_phone;
/
CREATE OR REPLACE TYPE t_phone_table AS TABLE OF t_phone;
/

-- 1. VARRAY column: small, ordered, read and written as a whole.
CREATE TABLE emp_phones_va (employee_id NUMBER PRIMARY KEY, first_name VARCHAR2(50), phones t_phone_varray);
INSERT INTO emp_phones_va VALUES (10, 'Alex', t_phone_varray(t_phone('HOME', '1111111'), t_phone('WORK', '2222222')));

SELECT e.first_name, p.p_type, p.p_number FROM emp_phones_va e, TABLE(e.phones) p;

-- 2. Nested table column: no limit, and single elements can be changed with SQL.
CREATE TABLE emp_phones_nt (employee_id NUMBER PRIMARY KEY, first_name VARCHAR2(50), phones t_phone_table)
  NESTED TABLE phones STORE AS emp_phones_nt_store;
INSERT INTO emp_phones_nt VALUES (11, 'Bob', t_phone_table(t_phone('HOME', '1111111'), t_phone('WORK', '2222222')));

INSERT INTO TABLE (SELECT phones FROM emp_phones_nt WHERE employee_id = 11) VALUES (t_phone('FAX', '9999999'));
UPDATE TABLE (SELECT phones FROM emp_phones_nt WHERE employee_id = 11) p SET p.p_number = '3333333' WHERE p.p_type = 'WORK';

-- 3. Same from PL/SQL. Use LAST after EXTEND, never a hard-coded index.
DECLARE
  l_phones t_phone_table;
BEGIN
  SELECT phones INTO l_phones FROM emp_phones_nt WHERE employee_id = 11;
  l_phones.EXTEND;
  l_phones(l_phones.LAST) := t_phone('MOBILE', '4444444');
  UPDATE emp_phones_nt SET phones = l_phones WHERE employee_id = 11;
END;
/
SELECT e.first_name, p.p_type, p.p_number FROM emp_phones_nt e, TABLE(e.phones) p ORDER BY p.p_type;

DROP TABLE emp_phones_va PURGE;
DROP TABLE emp_phones_nt PURGE;
DROP TYPE t_phone_varray;
DROP TYPE t_phone_table;
DROP TYPE t_phone;
