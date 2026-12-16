param(
    [string]$Version = '1.4.8.0',
    [string]$OutDir = '',
    [string]$DotnetExe = 'dotnet'
)
# Builds a complete Starfall release folder (StarfallSetup-<Version>.exe + StarfallLauncher-<Version>.zip)
$ErrorActionPreference = 'Stop'
$installer = $PSScriptRoot
$repo = Split-Path -Parent $installer
$launcher = Join-Path $repo 'launcher'
$modDir = Join-Path $repo 'mod'
if ([string]::IsNullOrWhiteSpace($OutDir)) {
    $OutDir = Join-Path $repo "release\$Version"
}

Write-Host '1/4 launcher (self-contained)...'
if (Test-Path "$launcher\publish-sc") { Remove-Item -Recurse -Force "$launcher\publish-sc" }
Push-Location $launcher
& $DotnetExe publish -c Release -r win-x64 --self-contained true -p:DebugType=none -o publish-sc -nologo -v q
if ($LASTEXITCODE -ne 0) { Pop-Location; throw 'launcher publish failed' }
Pop-Location
Remove-Item "$launcher\publish-sc\*.xml" -ErrorAction SilentlyContinue

Write-Host '2/4 installer payload...'
(Get-Content "$installer\StarfallStart\StarfallStart.csproj" -Raw) -replace '<Version>[^<]+</Version>', "<Version>$Version</Version>" | Set-Content "$installer\StarfallStart\StarfallStart.csproj" -Encoding utf8
Push-Location "$installer\StarfallStart"
& $DotnetExe build -c Release -nologo -v q
if ($LASTEXITCODE -ne 0) { Pop-Location; throw 'StarfallStart build failed' }
Pop-Location

$jars = Get-ChildItem (Join-Path $modDir 'build\libs') -Filter 'starfall-client-*.jar' -File -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notlike '*-sources.jar' }
if ($jars.Count -eq 0) { throw "No built starfall-client-*.jar found in $modDir\build\libs. Run gradlew build in mod/ first." }

$stage = Join-Path $env:TEMP 'starfall-payload'
if (Test-Path $stage) { Remove-Item -Recurse -Force $stage }
New-Item -ItemType Directory -Force "$stage\starfall" | Out-Null
Copy-Item -Recurse "$launcher\publish-sc\*" $stage
$jars | Copy-Item -Destination "$stage\starfall\"
Copy-Item "$installer\StarfallStart\bin\Release\net48\StarfallStart.exe" $stage
Set-Content -Path "$stage\version.txt" -Value $Version -NoNewline -Encoding ascii
Set-Content -Path "$stage\starfall-release.txt" -Value $Version -NoNewline -Encoding ascii
& "$installer\make-zip.ps1" -Source $stage -Target "$installer\payload.zip"

Write-Host '3/4 installer...'
(Get-Content "$installer\StarfallSetup.csproj" -Raw) -replace '<Version>[^<]+</Version>', "<Version>$Version</Version>" | Set-Content "$installer\StarfallSetup.csproj" -Encoding utf8
Push-Location $installer
& $DotnetExe build -c Release -nologo -v q
if ($LASTEXITCODE -ne 0) { Pop-Location; throw 'installer build failed' }
Pop-Location

Write-Host '4/4 release folder...'
New-Item -ItemType Directory -Force $OutDir | Out-Null
Copy-Item "$installer\bin\Release\net48\StarfallSetup.exe" "$OutDir\StarfallSetup-$Version.exe" -Force
& "$installer\make-zip.ps1" -Source $stage -Target "$OutDir\StarfallLauncher-$Version.zip"

Get-ChildItem $OutDir | Sort-Object Name | ForEach-Object { '{0,-42} {1,8:N1} MB' -f $_.Name, ($_.Length / 1MB) }
Write-Host "Done: $OutDir"
