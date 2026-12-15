param([Parameter(Mandatory)] [string]$Source, [Parameter(Mandatory)] [string]$Target)
# Zips a folder with standard "/" separators (Windows PowerShell 5.1's built-in zipping writes "\").
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
if (Test-Path $Target) { Remove-Item $Target }
$root = (Resolve-Path $Source).Path.TrimEnd('\') + '\'
$zip = [System.IO.Compression.ZipFile]::Open($Target, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    Get-ChildItem $Source -Recurse -File | ForEach-Object {
        $name = $_.FullName.Substring($root.Length).Replace('\', '/')
        [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, $name, [System.IO.Compression.CompressionLevel]::Optimal)
    }
} finally { $zip.Dispose() }
