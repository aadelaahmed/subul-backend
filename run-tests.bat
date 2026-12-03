@echo off
rem Builds Subul and runs every test (unit + integration) on this machine.
rem Needs no admin rights. Uses a JDK 17+ from %USERPROFILE%\.jdks; downloads one into %USERPROFILE%\.subul-tools only if none is found.
rem Integration tests use an embedded PostgreSQL here (no Docker needed).
rem Results: run-tests.log (steps), mvn-verify.log (full Maven output), test-summary.log (per-class results).
setlocal EnableDelayedExpansion
cd /d "%~dp0"
set "TOOLS=%USERPROFILE%\.subul-tools"
set "LOG=%~dp0run-tests.log"
echo === started %date% %time% > "%LOG%"
if not exist "%TOOLS%" mkdir "%TOOLS%"

rem ---------- Java (17 or newer LTS) ----------
rem Prefer a JDK already on this machine (IntelliJ keeps them in %USERPROFILE%\.jdks); download only as a last resort.
set "JAVA_HOME="
if exist "%TOOLS%\jdk21\bin\java.exe" set "JAVA_HOME=%TOOLS%\jdk21"
if not defined JAVA_HOME for /d %%D in ("%USERPROFILE%\.jdks\*21*") do if exist "%%~D\bin\java.exe" set "JAVA_HOME=%%~D"
if not defined JAVA_HOME for /d %%D in ("%USERPROFILE%\.jdks\*17*") do if exist "%%~D\bin\java.exe" set "JAVA_HOME=%%~D"
if not defined JAVA_HOME (
  echo === no JDK 17/21 found, downloading Temurin JDK 21 >> "%LOG%"
  powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\install-jdk21.ps1" -Tools "%TOOLS%" >> "%LOG%" 2>&1
  set "JAVA_HOME=%TOOLS%\jdk21"
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo === java: %JAVA_HOME% >> "%LOG%"
java -version >> "%LOG%" 2>&1
if errorlevel 1 ( echo === FAILED: no usable Java >> "%LOG%" & goto :end )

rem ---------- Maven ----------
set "MVN=C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.3\plugins\maven\lib\maven3\bin\mvn.cmd"
if not exist "%MVN%" (
  if not exist "%TOOLS%\maven\bin\mvn.cmd" (
    echo === downloading Maven 3.9.9 >> "%LOG%"
    powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\install-maven.ps1" -Tools "%TOOLS%" >> "%LOG%" 2>&1
  )
  set "MVN=%TOOLS%\maven\bin\mvn.cmd"
)
echo === maven: !MVN! >> "%LOG%"
call "!MVN!" -v >> "%LOG%" 2>&1

rem ---------- Build and test ----------
set "SUBUL_TEST_DB=embedded"
echo === mvn verify started %time% >> "%LOG%"
call "!MVN!" -B -ntp -Dstyle.color=never clean verify > "%~dp0mvn-verify.log" 2>&1
set "RC=!ERRORLEVEL!"
echo === mvn verify finished %time% with exit code !RC! >> "%LOG%"

rem ---------- Summary ----------
echo Per-class results > "%~dp0test-summary.log"
if exist "target\surefire-reports" type "target\surefire-reports\*.txt" >> "%~dp0test-summary.log" 2>nul
if exist "target\failsafe-reports" type "target\failsafe-reports\*.txt" >> "%~dp0test-summary.log" 2>nul

:end
echo === DONE %date% %time% >> "%LOG%"
