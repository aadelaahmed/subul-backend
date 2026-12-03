@echo off
rem Stops the backend listening on port 8080 (started by start-demo.bat or run-scenarios.bat -KeepRunning).
powershell -NoProfile -Command "$l = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue; if ($l) { Stop-Process -Id $l[0].OwningProcess -Force; Write-Host stopped } else { Write-Host \"nothing on 8080\" }"
