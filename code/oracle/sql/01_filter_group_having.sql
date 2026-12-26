-- TOPIC: WHERE, GROUP BY, HAVING, DISTINCT, NULL handling
-- Logical order: FROM > WHERE > GROUP BY > HAVING > SELECT > ORDER BY

-- 1. Filter and sort. Add a tie-breaker so equal salaries always come back in the same order.
SELECT employee_id, first_name, salary
FROM   employees
WHERE  department_id = 60
ORDER  BY salary DESC, employee_id;

-- 2. Aggregates per department. The NULL department forms its own group.
SELECT department_id, COUNT(*) AS emp_count, SUM(salary) AS total_sal,
       ROUND(AVG(salary), 2) AS avg_sal, MIN(salary) AS min_sal, MAX(salary) AS max_sal
FROM   employees
GROUP  BY department_id
ORDER  BY department_id;

-- 3. HAVING filters groups; WHERE filters rows before grouping.
--    Expected order: 90 (58000), 100 (29200), 60 (28800)
SELECT department_id, COUNT(*) AS cnt, SUM(salary) AS total
FROM   employees
GROUP  BY department_id
HAVING COUNT(*) >= 3 AND SUM(salary) > 25000
ORDER  BY total DESC;

-- 4. Customers who spent more than 500 in total. Expected: 101 = 700, 102 = 1000
SELECT customer_id, SUM(amount) AS total_amount
FROM   orders
GROUP  BY customer_id
HAVING SUM(amount) > 500
ORDER  BY customer_id;

-- 5. COUNT(*) counts rows, COUNT(col) skips NULLs. Expected: 18, 3, 6
SELECT COUNT(*) AS all_rows, COUNT(commission_pct) AS with_commission,
       COUNT(DISTINCT department_id) AS departments
FROM   employees;

-- 6. Asked in interviews: salary > 10k, joined within a date range, phone present.
--    A half-open range (>= start, < next start) stays correct when DATE has a time part.
SELECT employee_id, first_name, salary, hire_date
FROM   employees
WHERE  salary > 10000
AND    hire_date >= DATE '2004-01-01' AND hire_date < DATE '2006-01-01'
AND    phone_number IS NOT NULL
ORDER  BY hire_date;
