$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$downloadDir = Join-Path $projectRoot ".downloads"
$zipPath = Join-Path $downloadDir "buffalo_s.zip"
$extractDir = Join-Path $downloadDir "buffalo_s"
$assetDir = Join-Path $projectRoot "app\src\main\assets\models"
$assetPath = Join-Path $assetDir "det_500m.onnx"
$url = "https://github.com/deepinsight/insightface/releases/download/v0.7/buffalo_s.zip"

if (Test-Path -LiteralPath $assetPath) {
    Write-Host "SCRFD model already exists: $assetPath"
    exit 0
}

New-Item -ItemType Directory -Path $downloadDir, $extractDir, $assetDir -Force | Out-Null

if (-not (Test-Path -LiteralPath $zipPath)) {
    Write-Host "Downloading the official InsightFace buffalo_s package..."
    curl.exe -L --retry 5 --retry-delay 3 -o $zipPath $url
    if ($LASTEXITCODE -ne 0) {
        throw "Model download failed with exit code $LASTEXITCODE"
    }
}

Write-Host "Extracting buffalo_s package..."
Expand-Archive -LiteralPath $zipPath -DestinationPath $extractDir -Force
$model = Get-ChildItem -LiteralPath $extractDir -Filter "det_500m.onnx" -File -Recurse |
    Select-Object -First 1

if ($null -eq $model) {
    throw "det_500m.onnx was not found in the downloaded package."
}

Copy-Item -LiteralPath $model.FullName -Destination $assetPath -Force
$hash = Get-FileHash -LiteralPath $assetPath -Algorithm SHA256

Write-Host "Model installed: $assetPath"
Write-Host "SHA256: $($hash.Hash)"
