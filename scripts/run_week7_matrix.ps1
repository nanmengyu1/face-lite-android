param(
    [ValidateSet("B0", "M1", "S1", "C1", "A1", "T1", "T2", "T4")]
    [string[]]$Profiles = @("B0", "M1", "S1", "C1", "A1", "T1", "T2", "T4"),
    [ValidateSet("SINGLE_PROCESS", "DUAL_PROCESS")]
    [string]$Mode = "SINGLE_PROCESS",
    [int]$Repeat = 1,
    [int]$DurationSeconds = 30,
    [string]$OutputDirectory = "experiments\week7\raw"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$outputPath = Join-Path $root $OutputDirectory
New-Item -ItemType Directory -Path $outputPath -Force | Out-Null
$deviceTelemetry = "/sdcard/Android/data/com.swu.os.facelite/files/telemetry/runs.csv"

adb devices -l
if ($LASTEXITCODE -ne 0) {
    throw "adb devices failed with exit code $LASTEXITCODE"
}

foreach ($profile in $Profiles) {
    for ($run = 1; $run -le $Repeat; $run++) {
        $stamp = Get-Date -Format "yyyyMMdd-HHmmss"
        $fileName = "$Mode-$profile-run$run-$stamp.csv"
        $destination = Join-Path $outputPath $fileName

        adb shell rm -f $deviceTelemetry | Out-Null
        adb shell am force-stop com.swu.os.facelite | Out-Null
        adb shell am start `
            -n com.swu.os.facelite/.MainActivity `
            --es account_name "Week7Experiment" `
            --es week7_profile $profile `
            --es process_mode $Mode | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "Unable to launch FaceLite for $Mode/$profile"
        }

        Write-Host "Running $Mode/$profile, repetition $run/$Repeat."
        Write-Host "Keep the same person and lighting in frame. Waiting $DurationSeconds seconds."
        Start-Sleep -Seconds ([Math]::Max(1, $DurationSeconds))

        adb pull $deviceTelemetry $destination | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "Telemetry pull failed for $Mode/$profile repetition $run"
        }
        $file = Get-Item -LiteralPath $destination
        Write-Host "Saved $($file.FullName), bytes=$($file.Length)"
    }
}

Write-Host "Week 7 capture complete. Raw files: $outputPath"
