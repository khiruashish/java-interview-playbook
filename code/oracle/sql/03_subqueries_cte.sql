-- TOPIC: scalar, correlated and inline-view subqueries, CTEs, hierarchies

-- 1. Scalar subquery: earns more than the IT average (5760). Lorentz, Austin, Pataballa are excluded.
SELECT employee_id, first_name, salary
FROM   employees
WHERE  salary > (SELECT AVG(salary) FROM employees WHERE department_id = 60)
ORDER  BY salary, employee_id;

-- 2. Correlated: earns more than their OWN department's average.
--    Expected: Raphaely, Fripp, Hunold, Ernst, Russell, King, Greenberg
SELECT e.first_name, e.last_name, e.salary, e.department_id
FROM   employees e
WHERE  e.salary > (SELECT AVG(i.salary) FROM employees i WHERE i.department_id = e.department_id)
ORDER  BY e.department_id, e.salary DESC;

-- 3. Same answer with an analytic function: one pass over the table.
SELECT first_name, last_name, salary, department_id
FROM  (SELECT e.*, AVG(salary) OVER (PARTITION BY department_id) AS dept_avg
       FROM   employees e
       WHERE  department_id IS NOT NULL)
WHERE  salary > dept_avg
ORDER  BY department_id, salary DESC;

-- 4. Inline view. Oracle does NOT allow AS before a TABLE alias (AS is for column aliases).
SELECT s.department_id, s.max_salary
FROM  (SELECT department_id, MAX(salary) AS max_salary
       FROM   employees
       GROUP  BY department_id) s
WHERE  s.max_salary > 10000
ORDER  BY s.max_salary DESC;

-- 5. CTE: names each step. Expected ranking: Executive, Finance, IT, Sales, Shipping, Purchasing
WITH dept_totals AS (
  SELECT department_id, SUM(salary) AS total_sal
  FROM   employees
  GROUP  BY department_id
)
SELECT d.department_name, t.total_sal,
       DENSE_RANK() OVER (ORDER BY t.total_sal DESC) AS sal_rank
FROM   dept_totals t
JOIN   departments d ON d.department_id = t.department_id
ORDER  BY sal_rank;

-- 6. Orders above the average order value (360). Expected: orders 1 and 4
SELECT order_id, customer_id, amount
FROM   orders
WHERE  amount > (SELECT AVG(amount) FROM orders)
ORDER  BY order_id;

-- 7. Org chart with a recursive CTE (standard SQL)...
WITH org (employee_id, first_name, lvl) AS (
  SELECT employee_id, first_name, 1 FROM employees WHERE manager_id IS NULL
  UNION ALL
  SELECT e.employee_id, e.first_name, o.lvl + 1
  FROM   employees e JOIN org o ON e.manager_id = o.employee_id
) SEARCH DEPTH FIRST BY employee_id SET seq
SELECT LPAD(' ', 2 * (lvl - 1)) || first_name AS org_chart FROM org ORDER BY seq;

-- 8. ...and with Oracle's CONNECT BY.
SELECT LPAD(' ', 2 * (LEVEL - 1)) || first_name AS org_chart
FROM   employees
START  WITH manager_id IS NULL
CONNECT BY PRIOR employee_id = manager_id
ORDER  SIBLINGS BY employee_id;
