$ErrorActionPreference = 'Stop'
$tag = [guid]::NewGuid().ToString('N')
$lines = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'runtime-grants.sql')
$grants = ($lines | Where-Object { $_ -notmatch '^\s*(--|$|\\set ON_ERROR_STOP on$|BEGIN;$|COMMIT;$|SET LOCAL search_path TO :"tenant", pg_catalog;$)' }) -join " "
if ($grants -cnotmatch '^(GRANT [A-Za-z0-9_, ()":]+ TO :"runtime"; *)+$') {
    throw 'Unexpected runtime-grants.sql format.'
}
$sql = @'
BEGIN;
SET LOCAL lock_timeout = '3s';
SET LOCAL statement_timeout = '15s';
SET LOCAL search_path TO pg_catalog;
DO $guard$
BEGIN
    IF current_database() <> 'campus_portal_test' OR current_user <> 'postgres'
       OR inet_server_port() <> 5432 OR inet_server_addr() IS NULL
       OR inet_server_addr() NOT IN ('127.0.0.1'::inet, '::1'::inet)
       OR to_regclass('cleanqa.flyway_schema_history') IS NULL THEN
        RAISE EXCEPTION 'Expected local migrated cleanqa fixture';
    END IF;
END $guard$;
CREATE ROLE :"owner" NOLOGIN;
CREATE ROLE :"runtime" NOLOGIN;
GRANT USAGE ON SCHEMA cleanqa TO :"owner" WITH GRANT OPTION;
GRANT ALL ON ALL TABLES IN SCHEMA cleanqa TO :"owner" WITH GRANT OPTION;
GRANT ALL ON ALL SEQUENCES IN SCHEMA cleanqa TO :"owner" WITH GRANT OPTION;
SET LOCAL ROLE :"owner";
SET LOCAL search_path TO cleanqa, pg_catalog;
__GRANTS__
SET LOCAL ROLE :"runtime";
SELECT id, username, role, session_version FROM user_accounts WHERE false FOR UPDATE;
UPDATE user_accounts SET enabled=enabled, username=username, password_hash=password_hash,
    reset_digest=NULL, reset_expires_at=NULL WHERE false;
SELECT id FROM enrollments WHERE false FOR SHARE;
SELECT capacity FROM course_offerings WHERE false FOR UPDATE;
SELECT * FROM assignment_recipients WHERE false;
UPDATE offering_grades SET score=score, graded_at=graded_at, category=category,
    weight=weight, max_score=max_score WHERE false;
INSERT INTO contract_payments(student_id,receipt,amount,paid_on,recorded_by)
    SELECT 1,'qa',1,current_date,1 WHERE false RETURNING id;
INSERT INTO audit_log(action) SELECT 'QA' WHERE false RETURNING id;
DO $checks$
BEGIN
    IF NOT has_sequence_privilege('cleanqa.audit_log_id_seq','USAGE')
       OR NOT has_sequence_privilege('cleanqa.contract_payments_id_seq','USAGE') THEN
        RAISE EXCEPTION 'Missing sequence grants';
    END IF;
    BEGIN
        UPDATE cleanqa.user_accounts SET role='ADMIN' WHERE false;
        RAISE EXCEPTION 'Unexpected role update permission';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        DELETE FROM cleanqa.audit_log WHERE false;
        RAISE EXCEPTION 'Unexpected audit deletion permission';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM 1 FROM cleanqa.flyway_schema_history WHERE false;
        RAISE EXCEPTION 'Unexpected Flyway access';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END $checks$;
ROLLBACK;
'@
$sql.Replace('__GRANTS__', $grants) | & 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -X -w -h localhost -p 5432 -U postgres -d campus_portal_test -v ON_ERROR_STOP=1 -v tenant=cleanqa -v "owner=qa_owner_$tag" -v "runtime=qa_runtime_$tag" -f -
if ($LASTEXITCODE -ne 0) { throw 'Runtime grants verification failed.' }
Write-Host 'Runtime grants checked and rolled back.'
