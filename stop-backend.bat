@echo off
rem Stops the backend listening on port 8080 (started by start-demo.bat or run-scenarios.bat -KeepRunning), and the
rem throw-away databases that test and demo runs leave behind. See scripts\stop-backend.ps1.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\stop-backend.ps1"
