-- Run ONCE as an admin (SYSTEM) inside your pluggable database, e.g. FREEPDB1 or XEPDB1.
-- Everything else in this folder runs as INTERVIEW, so it can never touch your HR schema.
-- Local practice only: change the password if the database is reachable by anyone else.
CREATE USER interview IDENTIFIED BY "Interview_1" QUOTA UNLIMITED ON users;

-- Only the privileges the scripts need, never GRANT ALL PRIVILEGES.
GRANT CREATE SESSION, CREATE TABLE, CREATE VIEW, CREATE SEQUENCE,
      CREATE PROCEDURE, CREATE TRIGGER, CREATE TYPE TO interview;
