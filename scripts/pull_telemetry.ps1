param(
    [string]$Destination = "experiments\baseline\runs.csv"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$destinationPath = Join-Path $root $Destination
$destinationDirectory = Split-Path -Parent $destinationPath
New-Item -ItemType Directory -Path $destinationDirectory -Force | Out-Null

$devicePath = "/sdcard/Android/data/com.swu.os.facelite/files/telemetry/runs.csv"
adb pull $devicePath $destinationPath
if ($LASTEXITCODE -ne 0) {
    throw "Telemetry pull failed with exit code $LASTEXITCODE"
}

$file = Get-Item -LiteralPath $destinationPath
Write-Host "Telemetry saved: $($file.FullName)"
Write-Host "Size: $($file.Length) bytes"
