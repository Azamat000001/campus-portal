param(
    [switch]$Background,
    [switch]$Stop,
    [switch]$Build,
    [ValidateRange(1024,65535)][int]$Port = 8080
)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $pidFile = Join-Path $PSScriptRoot "target\demo-$Port.pid"
    $url = "http://127.0.0.1:$Port"
    $db = 'jdbc:postgresql://localhost:5432/campus_portal_demo'
    $artifact = Join-Path $PSScriptRoot 'target\campus-portal-0.0.1-SNAPSHOT.jar'
    $jar = Join-Path $PSScriptRoot "target\demo-$Port.jar"
    if (Test-Path -LiteralPath $pidFile) {
        $serverId = [int](Get-Content -LiteralPath $pidFile -Raw)
        $server = Get-CimInstance Win32_Process -Filter "ProcessId=$serverId"
        if ($server -and $server.Name -eq 'java.exe' -and ($server.CommandLine.Contains($jar) -or $server.CommandLine.Contains($artifact)) -and
            $server.CommandLine.Contains("--spring.profiles.active=demo ") -and
            $server.CommandLine.Contains("--server.port=$Port ") -and
            $server.CommandLine.Contains("--spring.datasource.url=$db ")) {
            if (!$Stop) { Write-Host "Already running: $url (PID $serverId)"; return }
            Stop-Process -Id $serverId -ErrorAction Stop
            Wait-Process -Id $serverId -Timeout 15 -ErrorAction SilentlyContinue
            Remove-Item -LiteralPath $pidFile
            Write-Host 'Demo stopped.'
            return
        }
    }
    if ($Stop) { Write-Host 'No matching background demo server.'; return }
    if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $Port) {
        throw "Port $Port is busy. Use -Port 8081."
    }
    if (Get-ChildItem Env: | Where-Object Name -Match '^SPRING_(FLYWAY_|DATASOURCE_|CONFIG_|APPLICATION_JSON|PROFILES_)') {
        throw 'Start in a clean shell without Spring configuration overrides.'
    }
    $jdk = $env:JAVA_HOME
    if (!$jdk -and (Test-Path "$HOME\.jdks\openjdk-27\bin\java.exe")) { $jdk = "$HOME\.jdks\openjdk-27" }
    $java = if ($jdk) { Join-Path $jdk 'bin\java.exe' } else { (Get-Command java.exe).Source }
    if ($Build -or !(Test-Path -LiteralPath $artifact)) {
        $maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
        if (!$maven) { $maven = Get-ChildItem "$HOME\.m2\wrapper\dists" -Recurse -Filter mvn.cmd | Select-Object -First 1 -ExpandProperty FullName }
        if (!$maven) { throw 'Install Maven or add mvn.cmd to PATH.' }
        $previous = $env:JAVA_HOME
        try {
            if ($jdk) { $env:JAVA_HOME = $jdk }
            & $maven -B -ntp verify
            if ($LASTEXITCODE) { throw 'Maven verify failed.' }
        } finally { $env:JAVA_HOME = $previous }
    }
    # Both direct Java launches and Start-Process inherit the current process environment.
    # Never put the API key on the command line or print it.
    $geminiEnabled = $env:GEMINI_ENABLED -eq 'true'
    $geminiKeyPresent = ![string]::IsNullOrWhiteSpace($env:GEMINI_API_KEY)
    Write-Host "Gemini enabled: $geminiEnabled; API key present: $geminiKeyPresent"
    if ($geminiEnabled -and !$geminiKeyPresent) {
        Write-Warning 'Gemini is enabled without an API key. Campus AI will use local fallback.'
    }
    # Keep the running demo independent of subsequent Maven package operations.
    Copy-Item -LiteralPath $artifact -Destination $jar -Force
    $options = @('-jar', $jar, '--spring.profiles.active=demo', '--server.address=127.0.0.1',
        "--server.port=$Port", "--spring.datasource.url=$db", '--spring.datasource.username=campus_demo_local',
        '--campus.upload-dir=./uploads/demo', '--spring.config.location=classpath:/application.properties')
    $previousPassword = $env:DB_PASSWORD
    try {
        # A blank credential works only with the existing local trust rule.
        $env:DB_PASSWORD = $env:CAMPUS_DEMO_DB_PASSWORD
        if (!$env:DB_PASSWORD) { $options += '--spring.datasource.password=' }
        if (!$Background) {
            Write-Host "Demo: $url (Ctrl+C to stop)"
            & $java @options
            if ($LASTEXITCODE) { throw 'Demo exited with an error.' }
            return
        }
        $options[1] = '"'+$jar+'"'
        $log = "target\demo-$Port.log"
        $process = Start-Process -FilePath $java -ArgumentList $options -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput $log -RedirectStandardError "target\demo-$Port.err"
        Set-Content -LiteralPath $pidFile -Value $process.Id -Encoding ascii
    } finally { $env:DB_PASSWORD = $previousPassword }
    for ($i=0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 1
        if ($process.HasExited) { throw "Demo failed. See $log and target\demo-$Port.err" }
        try {
            if ((Invoke-RestMethod "$url/actuator/health" -TimeoutSec 2).status -eq 'UP') {
                Write-Host "Demo: $url (PID $($process.Id))"
                return
            }
        } catch { continue }
    }
    throw "Health check timed out. See $log. Run with -Stop before retrying."
} finally { Pop-Location }
