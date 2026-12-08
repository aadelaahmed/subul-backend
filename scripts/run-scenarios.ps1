# Runs the scenario kit (../subul-app/lib/dev/scenarios) against the backend:
#   1. starts the backend in dev mode with a throw-away embedded PostgreSQL
#      (or uses one that is already running on port 8080),
#   2. runs the chosen scenarios from the Flutter app's command-line runner,
#   3. stops the backend it started, unless -KeepRunning or -Demo.
#
# -Demo: after the run, opens the Flutter app in Edge against this backend (for clicking through).
# -Lan:  listen on every network card, so a phone on the same Wi-Fi can connect. Without it the
#        backend only listens on this computer (127.0.0.1), which needs no firewall permission.
#
# Logs, in the backend folder: scenarios.log (steps), scenario-report.md (the report),
# backend-run.log (the server's own output).
param(
    [string]$Backend = (Split-Path -Parent $PSScriptRoot),
    [switch]$KeepRunning,
    [switch]$Demo,
    [switch]$Lan,
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Scenarios
)

$ErrorActionPreference = 'Continue'
$Backend = [System.IO.Path]::GetFullPath($Backend).TrimEnd('\')   # "...\subul-backend\." -> "...\subul-backend"
$app = Join-Path (Split-Path -Parent $Backend) 'subul-app'
$log = Join-Path $Backend 'scenarios.log'
$report = Join-Path $Backend 'scenario-report.md'
$runLog = Join-Path $Backend 'backend-run.log'
function Log($m) { $line = "=== $(Get-Date -Format 'HH:mm:ss') $m"; $line | Out-File -FilePath $log -Append -Encoding utf8; Write-Host $line }
"=== started $(Get-Date)" | Out-File -FilePath $log -Encoding utf8
if (-not $Scenarios -or $Scenarios.Count -eq 0) { $Scenarios = @('all') }
if ($Demo) { $KeepRunning = $true }

if (-not (Test-Path (Join-Path $app 'tool\scenarios.dart'))) { Log "FAILED: app not found at $app"; exit 1 }
$flutterBin = Join-Path $env:USERPROFILE '.subul-tools\sdk\flutter\bin'
$dart = Join-Path $flutterBin 'dart.bat'
if (-not (Test-Path $dart)) { Log 'FAILED: Flutter not installed yet - run ..\subul-app\flutter-check.bat first'; exit 1 }

$base = 'http://127.0.0.1:8080'   # not 'localhost': that may try IPv6 first, and the backend listens on IPv4
function Healthy { try { (Invoke-RestMethod "$base/actuator/health" -TimeoutSec 3).status -eq 'UP' } catch { $false } }

$server = $null
# Databases earlier runs left behind (only ones no running backend or test holds; NEXT-TASKS 3b).
& (Join-Path $PSScriptRoot 'stop-backend.ps1') -CleanOnly *>> $log
$busy = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue
if ($busy) {
    if (Healthy) { Log "using the backend already running on 8080 (process $($busy[0].OwningProcess)); it is left running" }
    else { Log "FAILED: port 8080 is used by process $($busy[0].OwningProcess), which is not the backend"; exit 1 }
} else {
    # Java 17+ and Maven: the same ones run-tests.bat uses.
    $jdk = Get-ChildItem (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '(^|-)(17|21)\.' -and (Test-Path (Join-Path $_.FullName 'bin\java.exe')) } |
        Select-Object -First 1
    if (-not $jdk) { Log 'FAILED: no JDK 17/21 in %USERPROFILE%\.jdks'; exit 1 }
    $env:JAVA_HOME = $jdk.FullName
    $env:PATH = "$(Join-Path $jdk.FullName 'bin');$env:PATH"
    $mvn = 'C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.3\plugins\maven\lib\maven3\bin\mvn.cmd'
    if (-not (Test-Path $mvn)) { $mvn = Join-Path $env:USERPROFILE '.subul-tools\maven\bin\mvn.cmd' }

    $env:SPRING_PROFILES_ACTIVE = 'dev'
    $env:SERVER_ADDRESS = if ($Lan) { '0.0.0.0' } else { '127.0.0.1' }
    Log "starting backend (java $($jdk.Name), dev profile, listening on $($env:SERVER_ADDRESS):8080)"
    $server = Start-Process -FilePath $mvn -ArgumentList '-B', '-ntp', '-q', 'spring-boot:test-run' `
        -WorkingDirectory $Backend -RedirectStandardOutput $runLog -RedirectStandardError "$runLog.err" `
        -WindowStyle Hidden -PassThru
    $up = $false
    for ($i = 0; $i -lt 120 -and -not $up; $i++) {
        Start-Sleep -Seconds 5
        $up = Healthy
        if ($server.HasExited) { break }
    }
    if (-not $up) { Log 'FAILED: backend did not become healthy (see backend-run.log)'; exit 1 }
    Log 'backend is UP'
}

Log "running scenarios: $($Scenarios -join ' ')"
Push-Location $app
& $dart run tool/scenarios.dart --base $base --report $report @Scenarios *>> $log
$code = $LASTEXITCODE
Pop-Location
Log "scenarios exit code $code ($(if ($code -eq 0) { 'ALL PASSED' } else { 'SOME FAILED - see scenario-report.md' }))"

if ($Demo) {
    Log 'opening the app in Edge (flutter run -d edge); close the app window, then this window, to stop'
    Push-Location $app
    Start-Process -FilePath (Join-Path $flutterBin 'flutter.bat') `
        -ArgumentList 'run', '-d', 'edge', "--dart-define=API_BASE_URL=$base" -WorkingDirectory $app
    Pop-Location
}

if ($server -and -not $KeepRunning) {
    Log 'stopping backend'
    # Also stops the embedded PostgreSQL it started, which a forced stop would leave running (NEXT-TASKS 3b).
    & (Join-Path $PSScriptRoot 'stop-backend.ps1') *>> $log
    Start-Sleep -Seconds 1
    if (-not $server.HasExited) { Stop-Process -Id $server.Id -Force -ErrorAction SilentlyContinue }
} elseif ($server) {
    Log "backend left running on $base (stop-backend.bat stops it)"
}
Log 'DONE'
exit $code
