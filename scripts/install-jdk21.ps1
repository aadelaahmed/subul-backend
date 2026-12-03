# Downloads a portable Temurin JDK 21 into <Tools>\jdk21 (no admin rights, no system changes).
param([Parameter(Mandatory = $true)][string]$Tools)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$zip = Join-Path $Tools 'jdk21.zip'
$tmp = Join-Path $Tools 'jdk21-tmp'
$dest = Join-Path $Tools 'jdk21'
Invoke-WebRequest -UseBasicParsing -Uri 'https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk' -OutFile $zip
if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
Expand-Archive -Force $zip $tmp
$inner = Get-ChildItem $tmp | Select-Object -First 1
Move-Item $inner.FullName $dest
Remove-Item -Recurse -Force $tmp, $zip
Write-Output "Installed JDK 21 to $dest"
