-- TOPIC: the most-asked query problems

-- 1. ROW_NUMBER vs RANK vs DENSE_RANK on ties.
--    For 24000, 17000, 17000: ROW_NUMBER 1,2,3 | RANK 1,2,2 | DENSE_RANK 1,2,2
SELECT first_name, salary, department_id,
       ROW_NUMBER() OVER (PARTITION BY department_id ORDER BY salary DESC, employee_id) AS rn,
       RANK()       OVER (PARTITION BY department_id ORDER BY salary DESC) AS rk,
       DENSE_RANK() OVER (PARTITION BY department_id ORDER BY salary DESC) AS dr
FROM   employees
WHERE  department_id IN (60, 90)
ORDER  BY department_id, rn;

-- 2. Nth HIGHEST SALARY: use DENSE_RANK. Expected for N = 3: 14000 (John Russell)
SELECT employee_id, first_name, salary
FROM  (SELECT e.*, DENSE_RANK() OVER (ORDER BY salary DESC) AS dr FROM employees e)
WHERE  dr = 3;

-- 2b. WRONG with ties: ROW_NUMBER returns 17000, the third ROW, not the third highest salary.
SELECT employee_id, first_name, salary
FROM  (SELECT e.*, ROW_NUMBER() OVER (ORDER BY salary DESC, employee_id) AS rn FROM employees e)
WHERE  rn = 3;

-- 3. Nth highest without analytics: N-1 distinct salaries are higher. Expected: 14000
SELECT DISTINCT e.salary
FROM   employees e
WHERE  2 = (SELECT COUNT(DISTINCT i.salary) FROM employees i WHERE i.salary > e.salary);

-- 4. Top earner per department, keeping ties.
SELECT department_id, first_name, salary
FROM  (SELECT e.*, RANK() OVER (PARTITION BY department_id ORDER BY salary DESC) AS rk
       FROM employees e WHERE department_id IS NOT NULL)
WHERE  rk = 1
ORDER  BY department_id;

-- 5. Find duplicates. Expected: Asha 2, Ravi 3
SELECT name, age, COUNT(*) AS copies
FROM   students
GROUP  BY name, age
HAVING COUNT(*) > 1
ORDER  BY name;

-- 6. Delete duplicates, keep one. Expected: 3 rows deleted, 3 left
DELETE FROM students
WHERE  ROWID NOT IN (SELECT MIN(ROWID) FROM students GROUP BY name, age);
SELECT name, age FROM students ORDER BY name;
ROLLBACK;

-- 6b. Same with ROW_NUMBER: lets you choose WHICH copy to keep through ORDER BY.
DELETE FROM students
WHERE  ROWID IN (SELECT rid
                 FROM  (SELECT ROWID AS rid,
                               ROW_NUMBER() OVER (PARTITION BY name, age ORDER BY ROWID) AS rn
                        FROM   students)
                 WHERE  rn > 1);
ROLLBACK;

-- 7. Pagination, Oracle 12c+. Always sort by something unique, or pages can overlap.
SELECT employee_id, first_name
FROM   employees
ORDER  BY employee_id
OFFSET 5 ROWS FETCH NEXT 5 ROWS ONLY;

-- 7b. Pre-12c. ROWNUM is assigned before ORDER BY, so sort inside and number outside.
SELECT employee_id, first_name
FROM  (SELECT q.*, ROWNUM AS rn
       FROM  (SELECT employee_id, first_name FROM employees ORDER BY employee_id) q
       WHERE  ROWNUM <= 10)
WHERE  rn > 5;

-- 7c. Keyset ("seek") pagination: stays fast on deep pages because nothing is skipped over.
SELECT employee_id, first_name
FROM   employees
WHERE  employee_id > 104          -- last id of the previous page
ORDER  BY employee_id
FETCH  FIRST 5 ROWS ONLY;

-- 8. Previous/next row, running total, share of department.
SELECT first_name, hire_date, salary,
       LAG(salary)  OVER (ORDER BY hire_date) AS prev_sal,
       LEAD(salary) OVER (ORDER BY hire_date) AS next_sal,
       SUM(salary)  OVER (ORDER BY hire_date ROWS UNBOUNDED PRECEDING) AS running_total,
       ROUND(100 * RATIO_TO_REPORT(salary) OVER (), 1) AS pct_of_dept
FROM   employees
WHERE  department_id = 60
ORDER  BY hire_date;

-- 9. Rows to one comma-separated value.
SELECT department_id, LISTAGG(first_name, ', ') WITHIN GROUP (ORDER BY first_name) AS team
FROM   employees
WHERE  department_id IS NOT NULL
GROUP  BY department_id
ORDER  BY department_id;

-- 10. Rows to columns.
SELECT *
FROM  (SELECT department_id, salary FROM employees)
PIVOT (SUM(salary) FOR department_id IN (60 AS it, 90 AS executive, 100 AS finance));

-- 11. Gaps in a sequence of ids. Expected: 111-113, 116-119, 122-144, 147-177
SELECT employee_id + 1 AS gap_from, next_id - 1 AS gap_to
FROM  (SELECT employee_id, LEAD(employee_id) OVER (ORDER BY employee_id) AS next_id FROM employees)
WHERE  next_id - employee_id > 1
ORDER  BY gap_from;
