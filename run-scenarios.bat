@echo off
rem Starts the backend in dev mode, runs the scenario kit against it, stops the backend.
rem   run-scenarios.bat                 all checks
rem   run-scenarios.bat admin review    only those (browse, admin, suggest, review, links, length, security, seed)
rem   run-scenarios.bat -KeepRunning    leave the backend running afterwards
rem Results: scenarios.log and scenario-report.md. See scripts\run-scenarios.ps1.
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\run-scenarios.ps1" -Backend "%~dp0." %*
