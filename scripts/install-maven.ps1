# Downloads Maven 3.9.9 into <Tools>\maven (only used when IntelliJ's bundled Maven isn't found).
param([Parameter(Mandatory = $true)][string]$Tools)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$zip = Join-Path $Tools 'maven.zip'
Invoke-WebRequest -UseBasicParsing -Uri 'https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip' -OutFile $zip
Expand-Archive -Force $zip $Tools
Move-Item (Join-Path $Tools 'apache-maven-3.9.9') (Join-Path $Tools 'maven')
Remove-Item -Force $zip
Write-Output "Installed Maven to $(Join-Path $Tools 'maven')"
