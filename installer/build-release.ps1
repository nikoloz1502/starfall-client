param([Parameter(Mandatory)] [string]$Version)
# Builds a complete Starfall release folder: Desktop\Starfall Client\Release <Version>
#   StarfallSetup-<Version>.exe   installer: launcher with .NET inside + every Starfall jar ever built.
#                                 The launcher's auto-update downloads this same file and runs it with /update.
#   StarfallLauncher-<Version>.zip  the launcher with every Starfall jar inside (starfall/ folder) — in every update
#   README.txt                    which file is for whom
# These three files go to GitHub — no loose jars, no separate mods archive.
# The launcher version comes from StarfallLauncher.csproj; the GitHub repo is Updater.DefaultRepo.
$ErrorActionPreference = 'Stop'
$launcher = 'C:\Users\nikol\starfall-launcher'
$installer = 'C:\Users\nikol\starfall-installer'
$sf = Join-Path ([Environment]::GetFolderPath('Desktop')) 'Starfall Client'
$rel = Join-Path $sf "Release $Version"

$csproj = Get-Content "$launcher\StarfallLauncher.csproj" -Raw
if ($csproj -notmatch "<Version>$([regex]::Escape($Version))</Version>") { throw "StarfallLauncher.csproj is not at version $Version" }
if ((Get-Content "$launcher\Backend\Updater.cs" -Raw) -notmatch 'DefaultRepo = "nikoloz1502/starfall-client"') { throw 'Updater.DefaultRepo must be nikoloz1502/starfall-client' }

Write-Host '1/5 launcher (self-contained)...'
if (Test-Path "$launcher\publish-sc") { Remove-Item -Recurse -Force "$launcher\publish-sc" }
Push-Location $launcher
dotnet publish -c Release -r win-x64 --self-contained true -p:DebugType=none -o publish-sc -nologo -v q | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'launcher publish failed' }
Pop-Location
Remove-Item "$launcher\publish-sc\*.xml" -ErrorAction SilentlyContinue

Write-Host '2/5 installer payload...'
# StarfallStart.exe = Start-menu shortcut target: updates from GitHub (StarfallSetup-X.exe newer than starfall-release.txt), then opens the launcher
(Get-Content "$installer\StarfallStart\StarfallStart.csproj" -Raw) -replace '<Version>[^<]+</Version>', "<Version>$Version</Version>" | Set-Content "$installer\StarfallStart\StarfallStart.csproj" -Encoding utf8
Push-Location "$installer\StarfallStart"
dotnet build -c Release -nologo -v q | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'StarfallStart build failed' }
Pop-Location
$jars = Get-ChildItem $sf -Filter 'starfall-client-*.jar' -File
if ($jars.Count -eq 0) { throw "no starfall-client jars in $sf" }
$stage = Join-Path $env:TEMP 'starfall-payload'
if (Test-Path $stage) { Remove-Item -Recurse -Force $stage }
New-Item -ItemType Directory -Force "$stage\starfall" | Out-Null
Copy-Item -Recurse "$launcher\publish-sc\*" $stage
$jars | Copy-Item -Destination "$stage\starfall\"
Copy-Item "$installer\StarfallStart\bin\Release\net48\StarfallStart.exe" $stage
Set-Content -Path "$stage\version.txt" -Value $Version -NoNewline -Encoding ascii
Set-Content -Path "$stage\starfall-release.txt" -Value $Version -NoNewline -Encoding ascii
& "$installer\make-zip.ps1" -Source $stage -Target "$installer\payload.zip"

Write-Host '3/5 installer...'
(Get-Content "$installer\StarfallSetup.csproj" -Raw) -replace '<Version>[^<]+</Version>', "<Version>$Version</Version>" | Set-Content "$installer\StarfallSetup.csproj" -Encoding utf8
Push-Location $installer
dotnet build -c Release -nologo -v q | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'installer build failed' }
Pop-Location

Write-Host '4/5 release folder...'
New-Item -ItemType Directory -Force $rel | Out-Null
Copy-Item "$installer\bin\Release\net48\StarfallSetup.exe" "$rel\StarfallSetup-$Version.exe" -Force
& "$installer\make-zip.ps1" -Source $stage -Target "$rel\StarfallLauncher-$Version.zip"   # launcher + starfall\*.jar

Write-Host '5/5 README...'
function Latest($pattern) {
    $jars | Where-Object { $_.Name -match $pattern } |
        Sort-Object { [version]([regex]::Match($_.Name, '\d+\.\d+\.\d+(?:\.\d+)?').Value) } -Descending | Select-Object -First 1 -ExpandProperty Name
}
$j121 = Latest '^starfall-client-\d+\.\d+\.\d+(?:\.\d+)?\.jar$'
$j116 = Latest '^starfall-client-\d+\.\d+\.\d+(?:\.\d+)?-mc1\.16\.5\.jar$'
$j189 = Latest '^starfall-client-\d+\.\d+\.\d+(?:\.\d+)?-mc1\.8\.9\.jar$'
$readme = Get-Content "$installer\release-readme.txt" -Raw -Encoding utf8
$readme = $readme.Replace('{VERSION}', $Version).Replace('{JAR_1_21_11}', $j121).Replace('{JAR_1_16_5}', $j116).Replace('{JAR_1_8_9}', $j189)
[IO.File]::WriteAllText("$rel\README.txt", $readme, (New-Object System.Text.UTF8Encoding($true)))

Get-ChildItem $rel | Sort-Object Name | ForEach-Object { '{0,-40} {1,8:N1} MB' -f $_.Name, ($_.Length / 1MB) }
Write-Host "Done: $rel"

