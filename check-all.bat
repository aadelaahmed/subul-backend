@echo off
rem Runs every check in order: backend tests, Flutter analyze + tests, then every scenario against a live backend.
rem Logs: test-summary.log, ..\subul-app\flutter-check.log, scenarios.log + scenario-report.md
call "%~dp0run-tests.bat"
call "%~dp0..\subul-app\flutter-check.bat"
call "%~dp0run-scenarios.bat"
