param([ValidateSet("browserqa","cleanqa")][string]$SourceSchema="browserqa")
# Run only against the trusted synthetic fixture, with application writes paused.
$ErrorActionPreference = 'Stop'
$bin = 'C:\Program Files\PostgreSQL\18\bin'
$connection = @('-w', '-h', 'localhost', '-p', '5432', '-U', 'postgres', '-d', 'campus_portal_test')
$target = 'restore_' + [guid]::NewGuid().ToString('N')
$check = @'
DO $guard$
BEGIN
    IF current_database() <> 'campus_portal_test' OR current_user <> 'postgres'
       OR inet_server_port() <> 5432 OR inet_server_addr() NOT IN ('127.0.0.1'::inet, '::1'::inet)
       OR to_regclass('SOURCE_SCHEMA.flyway_schema_history') IS NULL THEN
        RAISE EXCEPTION 'Expected local SOURCE_SCHEMA fixture';
    END IF;
END $guard$;
'@
$check = $check.Replace("SOURCE_SCHEMA", $SourceSchema)
& "$bin\psql.exe" @connection -X -q -v ON_ERROR_STOP=1 -c $check
if ($LASTEXITCODE) { throw 'Unexpected connection or missing fixture' }

$dump = [IO.Path]::GetTempFileName()
$restore = [IO.Path]::GetTempFileName()
try {
    & "$bin\pg_dump.exe" @connection --schema=$SourceSchema --strict-names --no-owner --no-privileges --no-comments --format=plain --encoding=UTF8 --file=$dump
    if ($LASTEXITCODE) { throw 'Backup failed' }
    $utf8 = [Text.UTF8Encoding]::new($false, $true)
    $out = [IO.StreamWriter]::new($restore, $false, $utf8)
    try {
        $out.WriteLine('BEGIN;')
        $out.WriteLine($check)
        $copy = $false
        $created = $false
        foreach ($line in [IO.File]::ReadLines($dump, $utf8)) {
            # Preserve COPY payloads byte-for-byte, including literal schema names.
            if ($copy) {
                if ($line -eq '\.') { $copy = $false }
            } elseif ($line -ceq "CREATE SCHEMA $SourceSchema;") {
                $line = "CREATE SCHEMA $target;"
                $created = $true
            } elseif (!$line.StartsWith('--')) {
                $line = $line -creplace ('(?<![\w$])SOURCE_SCHEMA\.'.Replace('SOURCE_SCHEMA', $SourceSchema)), "$target."
                if ($line -cmatch ('\bSOURCE_SCHEMA\b'.Replace('SOURCE_SCHEMA', $SourceSchema))) { throw 'Unexpected schema reference' }
                if ($line.StartsWith('COPY ')) {
                    if (!$line.StartsWith("COPY $target.") -or !$line.EndsWith(' FROM stdin;')) { throw 'Unexpected COPY' }
                    $copy = $true
                }
            }
            $out.WriteLine($line)
        }
        if (!$created -or $copy) { throw 'Incomplete dump' }
        $verify = @'
DO $verify$
DECLARE
    t text;
    rows_before bigint;
    rows_after bigint;
    checked integer := 0;
BEGIN
    FOR t IN SELECT tablename FROM pg_tables WHERE schemaname = 'SOURCE_SCHEMA' LOOP
        EXECUTE format('SELECT count(*) FROM SOURCE_SCHEMA.%I', t) INTO rows_before;
        EXECUTE format('SELECT count(*) FROM TARGET_SCHEMA.%I', t) INTO rows_after;
        IF rows_before <> rows_after THEN RAISE EXCEPTION 'Count mismatch in %', t; END IF;
        checked := checked + 1;
    END LOOP;
    IF checked <> 19 OR (('SOURCE_SCHEMA' = 'browserqa') <> EXISTS (SELECT 1 FROM TARGET_SCHEMA.user_accounts)) THEN
        RAISE EXCEPTION 'Incomplete synthetic fixture';
    END IF;
    RAISE NOTICE 'Verified row counts for % tables', checked;
END $verify$;
ROLLBACK;
'@
        $out.WriteLine($verify.Replace("SOURCE_SCHEMA", $SourceSchema).Replace('TARGET_SCHEMA', $target))
    } finally { $out.Dispose() }
    & "$bin\psql.exe" @connection -X -q -v ON_ERROR_STOP=1 -f $restore
    if ($LASTEXITCODE) { throw 'Restore verification failed' }
    Write-Output "Verified $target within a rolled-back transaction."
} finally {
    Remove-Item -LiteralPath $dump, $restore -Force
}
