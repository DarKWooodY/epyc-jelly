# Builds EPYC Jelly. Usage: .\build.ps1 [gradle tasks...]   (default: assembleDebug)
# Reads the JDK / build locations used on this machine; adjust if you move the toolchain.
$ErrorActionPreference = 'Stop'
$toolchain = Join-Path $env:USERPROFILE 'AndroidDev'
$jdk = Get-ChildItem $toolchain -Directory -Filter 'jdk-*' | Sort-Object Name -Descending | Select-Object -First 1
if (-not $jdk) { throw "No JDK found in $toolchain" }
$env:JAVA_HOME = $jdk.FullName
$env:ANDROID_HOME = Join-Path $toolchain 'sdk'

$tasks = if ($args.Count -gt 0) { $args } else { @('assembleDebug') }
$cache = Join-Path $toolchain 'build\epyc-jelly\.gradle'
& "$PSScriptRoot\gradlew.bat" -p $PSScriptRoot --project-cache-dir $cache @tasks
exit $LASTEXITCODE
