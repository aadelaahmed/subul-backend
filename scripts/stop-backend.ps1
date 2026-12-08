# Stops the backend listening on port 8080, then cleans up the throw-away databases that test and demo runs leave
# behind. Used by stop-backend.bat and run-scenarios.ps1.
#
# Why: the dev backend and the integration tests run an embedded PostgreSQL (zonky). A normal exit stops it, but
# stopping the backend with Stop-Process skips that, so its postgres.exe kept running, and each run's data folder
# (%TEMP%\epg<digits>) stayed behind. 203 postgres.exe had piled up by 7 Dec 2026 (doc 31, NEXT-TASKS 3b).
#
# How it tells a leftover from a database in use: zonky keeps a lock on <data folder>\epg-lock while its Java process
# runs. A folder whose lock can be taken belongs to no running backend or test, so its postgres.exe processes are
# stopped and the folder is deleted. A locked folder is never touched, so a test run going on at the same time is safe.
#
#   -CleanOnly   only clean up leftovers; leave whatever listens on 8080 running.
param([switch]$CleanOnly)

$ErrorActionPreference = 'Continue'

if (-not $CleanOnly) {
    $listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue
    if ($listener) {
        Stop-Process -Id $listener[0].OwningProcess -Force -ErrorAction SilentlyContinue
        Write-Host "stopped the backend (process $($listener[0].OwningProcess))"
        Start-Sleep -Seconds 2   # let Windows release its lock on the database folder
    } else {
        Write-Host 'nothing on 8080'
    }
}

# True when nobody holds the folder's epg-lock (or it has none): no running backend or test uses it.
function Test-Unused([string]$dir) {
    $lock = Join-Path $dir 'epg-lock'
    if (-not (Test-Path $lock)) { return $true }
    try {
        $stream = [System.IO.File]::Open($lock, 'Open', 'ReadWrite', 'None')
        $stream.Close()
        return $true
    } catch {
        return $false
    }
}

$temp = [System.IO.Path]::GetTempPath()
$all = @(Get-CimInstance Win32_Process)
$pg = @($all | Where-Object { $_.Name -eq 'postgres.exe' -and $_.CommandLine -match 'embedded-pg' })

# The main postgres.exe of each database names its folder: -D "C:/.../Temp/epg123".
$stopped = 0
$inUse = @{}
foreach ($main in $pg | Where-Object { $_.CommandLine -match '-D "([^"]+)"' -and $_.CommandLine -notmatch '--fork' }) {
    [void]($main.CommandLine -match '-D "([^"]+)"')
    $dir = $Matches[1] -replace '/', '\'
    if (-not (Test-Unused $dir)) { $inUse[$dir.ToLowerInvariant()] = $true; continue }
    # The database and its helper processes (their parent is the main one), and the cmd.exe that started it.
    $family = @($main) + @($pg | Where-Object { $_.ParentProcessId -eq $main.ProcessId })
    $starter = $all | Where-Object { $_.ProcessId -eq $main.ParentProcessId -and $_.Name -eq 'cmd.exe' }
    foreach ($p in $family + @($starter)) {
        if ($p) { Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue; $stopped++ }
    }
}

# Data folders nobody uses any more.
Start-Sleep -Milliseconds 500
$removed = 0
foreach ($dir in Get-ChildItem -Path $temp -Directory -Filter 'epg*' -ErrorAction SilentlyContinue) {
    if ($dir.Name -notmatch '^epg\d+$') { continue }
    if ($inUse.ContainsKey($dir.FullName.ToLowerInvariant())) { continue }
    if (-not (Test-Unused $dir.FullName)) { continue }
    Remove-Item -Recurse -Force $dir.FullName -ErrorAction SilentlyContinue
    if (-not (Test-Path $dir.FullName)) { $removed++ }
}

Write-Host "cleaned up: $stopped leftover database processes stopped, $removed old database folders removed"
