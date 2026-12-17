# From the project root after mvn verify. Use a dedicated local test database only.
$ErrorActionPreference = 'Stop'
$bin = 'C:\Program Files\PostgreSQL\18\bin'
$psqlArgs = @('-X','-w','-h','localhost','-p','5432','-U','postgres','-d','campus_portal_test','-v','ON_ERROR_STOP=1')
& "$bin\psql.exe" @psqlArgs -c 'CREATE SCHEMA IF NOT EXISTS cleanqa; CREATE SCHEMA IF NOT EXISTS browserqa;'
if ($LASTEXITCODE) { throw 'Test database unavailable' }
$env:DB_USERNAME='postgres'
if (!$env:DB_PASSWORD) { throw 'Set DB_PASSWORD for test PostgreSQL' }
$env:SERVER_ADDRESS='127.0.0.1'
$env:SERVER_PORT='18765'
$env:CAMPUS_UPLOAD_DIR='target/test-uploads'
$jar = Get-Item target/campus-portal-*.jar
if (@($jar).Count -ne 1) { throw 'Expected exactly one packaged jar' }
foreach ($schema in 'cleanqa','browserqa') {
    $env:DB_URL="jdbc:postgresql://localhost:5432/campus_portal_test?currentSchema=$schema"
    $env:SPRING_PROFILES_ACTIVE=if($schema -eq 'browserqa'){'demo'}else{'test'}
    $proc=Start-Process "$env:JAVA_HOME/bin/java.exe" -ArgumentList '-jar', "target/$($jar.Name)" -WorkingDirectory (Get-Location) -WindowStyle Hidden -PassThru -RedirectStandardOutput "target/$schema.log" -RedirectStandardError "target/$schema.err"
    try {
        for($i=0;$i -lt 60;$i++){
            Start-Sleep -Seconds 1
            if($proc.HasExited){throw "Startup failed. See target/$schema.log"}
            if(Select-String 'Started CampusPortalApplication' "target/$schema.log"){break}
        }
        if($i -ge 60 -or (Invoke-RestMethod http://127.0.0.1:18765/actuator/health).status -ne 'UP'){throw 'Startup timeout'}
        if ($schema -eq 'cleanqa') {
            $rows = & "$bin\psql.exe" @psqlArgs -At -c 'SELECT (SELECT count(*) FROM cleanqa.students)+(SELECT count(*) FROM cleanqa.grades)+(SELECT count(*) FROM cleanqa.enrollments)+(SELECT count(*) FROM cleanqa.user_accounts)'
            if ($LASTEXITCODE -or $rows -ne '0') {throw 'Unexpected clean schema data'}
        } else {
            node scripts/browser-test.cjs
            if($LASTEXITCODE){throw 'Browser checks failed'}
        }
    } finally {
        if(!$proc.HasExited){$proc.Kill();$proc.WaitForExit()}
    }
}
& ./scripts/verify-restore.ps1
& ./scripts/verify-restore.ps1 -SourceSchema cleanqa
