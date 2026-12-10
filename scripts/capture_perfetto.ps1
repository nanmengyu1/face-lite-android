param(
    [int]$DurationSeconds = 20,
    [string]$OutputPath = "experiments\traces\facelite.perfetto-trace"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$localConfig = Join-Path $env:TEMP "facelite-perfetto.txt"
$outputFile = Join-Path $root $OutputPath
$outputDirectory = Split-Path -Parent $outputFile
New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null

$durationMs = [Math]::Max(1, $DurationSeconds) * 1000
$config = @"
buffers: {
  size_kb: 65536
  fill_policy: RING_BUFFER
}
data_sources: {
  config {
    name: "linux.ftrace"
    ftrace_config {
      ftrace_events: "sched/sched_switch"
      ftrace_events: "sched/sched_wakeup"
      ftrace_events: "sched/sched_wakeup_new"
      ftrace_events: "power/cpu_frequency"
      ftrace_events: "binder/binder_transaction"
      atrace_categories: "sched"
      atrace_categories: "gfx"
      atrace_categories: "view"
      atrace_categories: "camera"
      atrace_categories: "binder_driver"
      atrace_apps: "com.swu.os.facelite"
    }
  }
}
duration_ms: $durationMs
flush_period_ms: 1000
"@

Set-Content -LiteralPath $localConfig -Value $config -Encoding utf8
adb push $localConfig /data/misc/perfetto-configs/facelite-perfetto.txt
if ($LASTEXITCODE -ne 0) {
    throw "Perfetto config push failed with exit code $LASTEXITCODE"
}

$remoteTrace = "/data/misc/perfetto-traces/facelite-$(Get-Date -Format 'yyyyMMdd-HHmmss').perfetto-trace"
adb shell perfetto `
    --txt `
    -c /data/misc/perfetto-configs/facelite-perfetto.txt `
    -o $remoteTrace
if ($LASTEXITCODE -ne 0) {
    throw "Perfetto capture failed with exit code $LASTEXITCODE"
}

adb pull $remoteTrace $outputFile
if ($LASTEXITCODE -ne 0) {
    throw "Perfetto trace pull failed with exit code $LASTEXITCODE"
}

$trace = Get-Item -LiteralPath $outputFile
Write-Host "Perfetto trace saved: $($trace.FullName)"
Write-Host "Size: $($trace.Length) bytes"
