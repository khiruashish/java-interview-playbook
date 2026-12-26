-- Smoke test: runs every topic in order and stops at the first error.
-- sqlplus interview/<password>@//localhost:1521/FREEPDB1 @run_all.sql   (run from this folder)
SET SERVEROUTPUT ON LINESIZE 200 PAGESIZE 100 FEEDBACK ON
@setup/01_schema_and_data.sql
WHENEVER SQLERROR EXIT FAILURE ROLLBACK
@sql/01_filter_group_having.sql
@sql/02_joins_and_sets.sql
@sql/03_subqueries_cte.sql
@sql/04_ranking_duplicates_pagination.sql
@sql/05_dml_merge_transactions.sql
@sql/06_indexes_and_plans.sql
@plsql/01_records.sql
@plsql/02_cursors.sql
@plsql/03_associative_arrays.sql
@plsql/04_nested_tables_and_varrays.sql
@plsql/05_collections_in_tables.sql
@plsql/06_bulk_processing.sql
@plsql/07_exceptions.sql
@plsql/08_procedures_functions_packages.sql
@plsql/09_triggers.sql
@plsql/10_sequences_and_dml_records.sql
PROMPT ALL SCRIPTS PASSED
