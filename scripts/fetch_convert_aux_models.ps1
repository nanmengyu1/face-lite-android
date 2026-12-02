param(
    [string]$PythonExe = "python"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$tools = Join-Path $root ".tools"
$upstream = Join-Path $tools "upstream"
$edgeZip = Join-Path $tools "edgeface-main.zip"
$silentZip = Join-Path $tools "silent-face-master.zip"
$edgeDir = Join-Path $upstream "edgeface-main"
$silentDir = Join-Path $upstream "Silent-Face-Anti-Spoofing-master"
$onnxTools = Join-Path $tools "python310"

New-Item -ItemType Directory -Path $tools, $upstream -Force | Out-Null

if (-not (Test-Path -LiteralPath $edgeZip)) {
    curl.exe -L --retry 5 --retry-delay 3 -o $edgeZip `
        "https://codeload.github.com/otroshi/edgeface/zip/refs/heads/main"
}
if (-not (Test-Path -LiteralPath $silentZip)) {
    curl.exe -L --retry 5 --retry-delay 3 -o $silentZip `
        "https://codeload.github.com/minivision-ai/Silent-Face-Anti-Spoofing/zip/refs/heads/master"
}

if (-not (Test-Path -LiteralPath $edgeDir)) {
    Expand-Archive -LiteralPath $edgeZip -DestinationPath $upstream -Force
}
if (-not (Test-Path -LiteralPath $silentDir)) {
    Expand-Archive -LiteralPath $silentZip -DestinationPath $upstream -Force
}

if (Test-Path -LiteralPath $onnxTools) {
    $env:PYTHONPATH = "$onnxTools;$env:PYTHONPATH"
}

& $PythonExe (Join-Path $root "tools\model-conversion\convert_edgeface.py") `
    --upstream $edgeDir `
    --checkpoint (Join-Path $edgeDir "checkpoints\edgeface_xxs.pt") `
    --output (Join-Path $root "app\src\main\assets\models\edgeface_xxs.onnx")

& $PythonExe (Join-Path $root "tools\model-conversion\convert_minifas.py") `
    --upstream $silentDir `
    --checkpoint (Join-Path $silentDir "resources\anti_spoof_models\2.7_80x80_MiniFASNetV2.pth") `
    --output (Join-Path $root "app\src\main\assets\models\minifasnetv2.onnx")
