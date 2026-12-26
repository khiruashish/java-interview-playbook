-- TOPIC: indexes, execution plans, views

-- 1. Composite index: equality column first, then the range column.
CREATE INDEX ec_dept_sal_ix ON employees_copy (department_id, salary);

EXPLAIN PLAN FOR
SELECT * FROM employees_copy WHERE department_id = 60 AND salary BETWEEN 4000 AND 8000;
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY(format => 'BASIC +PREDICATE'));
-- EXPLAIN PLAN is only a prediction. For the plan really used, with actual row counts:
--   SELECT /*+ GATHER_PLAN_STATISTICS */ ... ;
--   SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY_CURSOR(format => 'ALLSTATS LAST'));   -- needs V$ access

-- 2. A function on the column hides it from a normal index. Index the expression instead.
CREATE INDEX ec_upper_name_ix ON employees_copy (UPPER(last_name));
SELECT employee_id, last_name FROM employees_copy WHERE UPPER(last_name) = 'KING';

-- 3. "Partial" index: a B-tree skips rows whose key is entirely NULL, so this holds only sales staff.
CREATE INDEX ec_sales_only_ix ON employees_copy (CASE WHEN commission_pct > 0 THEN employee_id END);

-- 4. Test dropping an index safely: INVISIBLE hides it from the optimizer, but it is still maintained.
ALTER INDEX ec_dept_sal_ix INVISIBLE;
ALTER INDEX ec_dept_sal_ix VISIBLE;

-- 5. Statistics drive the plan. CASCADE includes the indexes.
BEGIN
  DBMS_STATS.GATHER_TABLE_STATS(ownname => USER, tabname => 'EMPLOYEES_COPY', cascade => TRUE);
END;
/

-- 6. Which indexes exist, and on what?
SELECT index_name, column_position, column_name
FROM   user_ind_columns
WHERE  table_name = 'EMPLOYEES_COPY'
ORDER  BY index_name, column_position;

DROP INDEX ec_dept_sal_ix;
DROP INDEX ec_upper_name_ix;
DROP INDEX ec_sales_only_ix;

-- 7. A view stores the query, not the data. WITH CHECK OPTION blocks writes the view could not see.
CREATE OR REPLACE VIEW it_staff_v AS
SELECT employee_id, first_name, department_id FROM employees_copy WHERE department_id = 60
WITH CHECK OPTION;
SELECT * FROM it_staff_v ORDER BY employee_id;
DROP VIEW it_staff_v;

-- Not run here because they need extra set-up or options:
--   Bitmap index (few distinct values, read-mostly warehouse; bad for concurrent DML):
--     CREATE BITMAP INDEX emp_job_bix ON employees_copy (job_id);
--   Local index: only valid on a PARTITIONED table, otherwise ORA-14016:
--     CREATE INDEX sales_dt_ix ON sales (sale_date) LOCAL;
