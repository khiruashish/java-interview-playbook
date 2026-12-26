-- Creates a small HR-style schema with known data, so every script's output is predictable.
-- Safe to re-run: it drops and recreates only its own objects, and only as INTERVIEW.
SET SERVEROUTPUT ON
WHENEVER SQLERROR EXIT FAILURE

BEGIN
  IF USER <> 'INTERVIEW' THEN
    RAISE_APPLICATION_ERROR(-20000, 'Connect as INTERVIEW, not ' || USER);
  END IF;
  FOR t IN (SELECT table_name FROM user_tables
            WHERE  table_name IN ('EMPLOYEES','DEPARTMENTS','JOBS','EMPLOYEES_COPY','STUDENTS','ORDERS')) LOOP
    EXECUTE IMMEDIATE 'DROP TABLE ' || t.table_name || ' CASCADE CONSTRAINTS PURGE';
  END LOOP;
END;
/

CREATE TABLE departments (
  department_id   NUMBER(4)    CONSTRAINT dept_pk PRIMARY KEY,
  department_name VARCHAR2(30) NOT NULL,
  manager_id      NUMBER(6)
);

CREATE TABLE jobs (
  job_id     VARCHAR2(10) CONSTRAINT job_pk PRIMARY KEY,
  job_title  VARCHAR2(35) NOT NULL,
  min_salary NUMBER(8,2),
  max_salary NUMBER(8,2)
);

CREATE TABLE employees (
  employee_id    NUMBER(6)    CONSTRAINT emp_pk PRIMARY KEY,
  first_name     VARCHAR2(20),
  last_name      VARCHAR2(25) NOT NULL,
  email          VARCHAR2(25) NOT NULL CONSTRAINT emp_email_uk UNIQUE,
  phone_number   VARCHAR2(20),
  hire_date      DATE         NOT NULL,
  job_id         VARCHAR2(10) NOT NULL CONSTRAINT emp_job_fk REFERENCES jobs,
  salary         NUMBER(8,2)  CONSTRAINT emp_salary_ck CHECK (salary > 0),
  commission_pct NUMBER(2,2),
  manager_id     NUMBER(6)    CONSTRAINT emp_mgr_fk REFERENCES employees,
  department_id  NUMBER(4)    CONSTRAINT emp_dept_fk REFERENCES departments
);

INSERT INTO departments VALUES (30,  'Purchasing',  114);
INSERT INTO departments VALUES (50,  'Shipping',    121);
INSERT INTO departments VALUES (60,  'IT',          103);
INSERT INTO departments VALUES (80,  'Sales',       145);
INSERT INTO departments VALUES (90,  'Executive',   100);
INSERT INTO departments VALUES (100, 'Finance',     108);
-- No employees: shows outer joins
INSERT INTO departments VALUES (190, 'Contracting', NULL);

INSERT INTO jobs VALUES ('AD_PRES',    'President',                     20000, 40000);
INSERT INTO jobs VALUES ('AD_VP',      'Administration Vice President', 15000, 30000);
INSERT INTO jobs VALUES ('IT_PROG',    'Programmer',                     4000, 10000);
INSERT INTO jobs VALUES ('FI_MGR',     'Finance Manager',                8200, 16000);
INSERT INTO jobs VALUES ('FI_ACCOUNT', 'Accountant',                     4200,  9000);
INSERT INTO jobs VALUES ('PU_MAN',     'Purchasing Manager',             8000, 15000);
INSERT INTO jobs VALUES ('PU_CLERK',   'Purchasing Clerk',               2500,  5500);
INSERT INTO jobs VALUES ('ST_MAN',     'Stock Manager',                  5500,  8500);
INSERT INTO jobs VALUES ('SA_MAN',     'Sales Manager',                 10000, 20080);
INSERT INTO jobs VALUES ('SA_REP',     'Sales Representative',           6000, 12008);

INSERT INTO employees VALUES (100,'Steven','King','SKING','515.123.4567',DATE '2003-06-17','AD_PRES',24000,NULL,NULL,90);
INSERT INTO employees VALUES (101,'Neena','Kochhar','NKOCHHAR','515.123.4568',DATE '2005-09-21','AD_VP',17000,NULL,100,90);
INSERT INTO employees VALUES (102,'Lex','De Haan','LDEHAAN','515.123.4569',DATE '2001-01-13','AD_VP',17000,NULL,100,90);
INSERT INTO employees VALUES (103,'Alexander','Hunold','AHUNOLD','590.423.4567',DATE '2006-01-03','IT_PROG',9000,NULL,102,60);
INSERT INTO employees VALUES (104,'Bruce','Ernst','BERNST','590.423.4568',DATE '2007-05-21','IT_PROG',6000,NULL,103,60);
INSERT INTO employees VALUES (105,'David','Austin','DAUSTIN','590.423.4569',DATE '2005-06-25','IT_PROG',4800,NULL,103,60);
INSERT INTO employees VALUES (106,'Valli','Pataballa','VPATABAL','590.423.4560',DATE '2006-02-05','IT_PROG',4800,NULL,103,60);
INSERT INTO employees VALUES (107,'Diana','Lorentz','DLORENTZ','590.423.5567',DATE '2007-02-07','IT_PROG',4200,NULL,103,60);
INSERT INTO employees VALUES (108,'Nancy','Greenberg','NGREENBE','515.124.4569',DATE '2002-08-17','FI_MGR',12000,NULL,101,100);
INSERT INTO employees VALUES (109,'Daniel','Faviet','DFAVIET','515.124.4169',DATE '2002-08-16','FI_ACCOUNT',9000,NULL,108,100);
INSERT INTO employees VALUES (110,'John','Chen','JCHEN','515.124.4269',DATE '2005-09-28','FI_ACCOUNT',8200,NULL,108,100);
INSERT INTO employees VALUES (114,'Den','Raphaely','DRAPHEAL','515.127.4561',DATE '2002-12-07','PU_MAN',11000,NULL,100,30);
INSERT INTO employees VALUES (115,'Alexander','Khoo','AKHOO','515.127.4562',DATE '2003-05-18','PU_CLERK',3100,NULL,114,30);
INSERT INTO employees VALUES (120,'Matthew','Weiss','MWEISS','650.123.1234',DATE '2004-07-18','ST_MAN',8000,NULL,100,50);
INSERT INTO employees VALUES (121,'Adam','Fripp','AFRIPP','650.123.2234',DATE '2005-04-10','ST_MAN',8200,NULL,100,50);
INSERT INTO employees VALUES (145,'John','Russell','JRUSSEL','011.44.1344.429268',DATE '2004-10-01','SA_MAN',14000,.4,100,80);
INSERT INTO employees VALUES (146,'Karen','Partners','KPARTNER','011.44.1344.467268',DATE '2005-01-05','SA_MAN',13500,.3,100,80);
-- No department
INSERT INTO employees VALUES (178,'Kimberely','Grant','KGRANT',NULL,DATE '2007-05-24','SA_REP',7000,.15,145,NULL);

-- Practice tables: duplicates and order totals
CREATE TABLE students (name VARCHAR2(30), age NUMBER(3));
INSERT INTO students VALUES ('Asha', 21);
INSERT INTO students VALUES ('Asha', 21);
INSERT INTO students VALUES ('Ravi', 22);
INSERT INTO students VALUES ('Ravi', 22);
INSERT INTO students VALUES ('Ravi', 22);
INSERT INTO students VALUES ('Meena', 23);

CREATE TABLE orders (order_id NUMBER PRIMARY KEY, customer_id NUMBER NOT NULL, amount NUMBER NOT NULL);
INSERT INTO orders VALUES (1, 101, 500);
INSERT INTO orders VALUES (2, 101, 200);
INSERT INTO orders VALUES (3, 102, 300);
INSERT INTO orders VALUES (4, 102, 700);
INSERT INTO orders VALUES (5, 103, 100);

-- Scratch copy for every script that changes data. CTAS keeps NOT NULL but NOT PK/FK/indexes.
CREATE TABLE employees_copy AS SELECT * FROM employees;
COMMIT;

PROMPT Schema ready: 18 employees, 7 departments.
