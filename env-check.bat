@echo off
rem Checks what this machine has for building Subul. Writes env-check.log next to this file.
setlocal
cd /d "%~dp0"
set "LOG=%~dp0env-check.log"
echo === started %date% %time% > "%LOG%"
echo === where java >> "%LOG%"
where java >> "%LOG%" 2>&1
java -version >> "%LOG%" 2>&1
echo === JAVA_HOME=%JAVA_HOME% >> "%LOG%"
echo === .jdks >> "%LOG%"
dir /b "%USERPROFILE%\.jdks" >> "%LOG%" 2>&1
echo === where mvn >> "%LOG%"
where mvn >> "%LOG%" 2>&1
call mvn -v >> "%LOG%" 2>&1
echo === bundled maven (IntelliJ) >> "%LOG%"
dir /s /b "C:\Program Files\JetBrains\mvn.cmd" >> "%LOG%" 2>&1
dir /s /b "%LOCALAPPDATA%\Programs\mvn.cmd" >> "%LOG%" 2>&1
dir /s /b "%LOCALAPPDATA%\JetBrains\Toolbox\apps\mvn.cmd" >> "%LOG%" 2>&1
echo === docker >> "%LOG%"
where docker >> "%LOG%" 2>&1
docker version --format "client={{.Client.Version}} server={{.Server.Version}}" >> "%LOG%" 2>&1
echo === postgres >> "%LOG%"
where psql >> "%LOG%" 2>&1
dir /b "C:\Program Files\PostgreSQL" >> "%LOG%" 2>&1
echo === winget >> "%LOG%"
winget --version >> "%LOG%" 2>&1
echo === powershell + network >> "%LOG%"
powershell -NoProfile -Command "$PSVersionTable.PSVersion.ToString(); foreach ($u in 'https://repo.maven.apache.org/maven2/','https://api.adoptium.net/','https://archive.apache.org/','https://get.enterprisedb.com/') { try { $r = Invoke-WebRequest -UseBasicParsing -Uri $u -TimeoutSec 20; \"$u $($r.StatusCode)\" } catch { \"$u FAILED $($_.Exception.Message)\" } }" >> "%LOG%" 2>&1
echo === disk >> "%LOG%"
powershell -NoProfile -Command "Get-PSDrive C | Select-Object Used,Free | Format-List" >> "%LOG%" 2>&1
echo === DONE %date% %time% >> "%LOG%"
