@echo off
rem Try the app by hand: starts the backend (dev mode), adds demo data, opens the app in Edge.
rem Sign in with the dev buttons (user or admin). stop-backend.bat stops the backend afterwards.
rem Add -Lan to let a phone on the same Wi-Fi reach the backend.
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\run-scenarios.ps1" -Backend "%~dp0." -Demo %* seed
