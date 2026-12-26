-- TOPIC: joins, anti/semi joins, UNION vs UNION ALL

-- 1. INNER: only matches. Kimberely Grant (no department) and Contracting (no staff) are missing.
SELECT e.employee_id, e.first_name, d.department_name
FROM   employees e
JOIN   departments d ON d.department_id = e.department_id
ORDER  BY e.employee_id;

-- 2. LEFT: every department, even with no employees.
SELECT d.department_name, e.first_name
FROM   departments d
LEFT   JOIN employees e ON e.department_id = d.department_id
ORDER  BY d.department_name, e.employee_id;

-- 3. RIGHT keeps the RIGHT table. This is query 2 written the other way round:
--    it keeps all DEPARTMENTS, not all employees.
SELECT d.department_name, e.first_name
FROM   employees e
RIGHT  JOIN departments d ON e.department_id = d.department_id
ORDER  BY d.department_name, e.employee_id;

-- 4. FULL: unmatched rows from both sides. Expected: Grant and Contracting
SELECT e.first_name, d.department_name
FROM   employees e
FULL   JOIN departments d ON e.department_id = d.department_id
WHERE  e.employee_id IS NULL OR d.department_id IS NULL;

-- 5. SELF join: employee and manager. LEFT keeps King, who has no manager.
SELECT e.first_name AS employee, m.first_name AS manager
FROM   employees e
LEFT   JOIN employees m ON m.employee_id = e.manager_id
ORDER  BY e.employee_id;

-- 6. Max/min/avg per department INCLUDING empty ones (Question bank, Set 6).
SELECT d.department_name, MAX(e.salary) AS max_sal, MIN(e.salary) AS min_sal,
       ROUND(AVG(e.salary)) AS avg_sal
FROM   departments d
LEFT   JOIN employees e ON e.department_id = d.department_id
GROUP  BY d.department_id, d.department_name
ORDER  BY d.department_name;

-- 7. Departments with no employees. Expected: Contracting
SELECT d.department_name
FROM   departments d
WHERE  NOT EXISTS (SELECT 1 FROM employees e WHERE e.department_id = d.department_id);

-- 8. TRAP: the NOT IN version returns NO rows, because Grant's department_id is NULL
--    and "x NOT IN (..., NULL)" is never true.
SELECT department_name
FROM   departments
WHERE  department_id NOT IN (SELECT department_id FROM employees);

-- 9. UNION removes duplicates (extra work); UNION ALL keeps them. Expected: 3 rows, then 4
SELECT job_id FROM employees WHERE department_id = 90
UNION
SELECT job_id FROM employees WHERE department_id = 60;

SELECT job_id FROM employees WHERE department_id = 90
UNION ALL
SELECT job_id FROM employees WHERE employee_id = 103;

-- 10. A filter on the outer table belongs in ON. In WHERE it turns the LEFT JOIN into an INNER JOIN.
SELECT d.department_name, e.first_name
FROM   departments d
LEFT   JOIN employees e ON e.department_id = d.department_id AND e.salary > 12000
ORDER  BY d.department_name, e.employee_id;
