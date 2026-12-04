$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$downloadDir = Join-Path $projectRoot ".downloads"
$zipPath = Join-Path $downloadDir "buffalo_s.zip"
$extractDir = Join-Path $downloadDir "buffalo_s"
$assetDir = Join-Path $projectRoot "app\src\main\assets\models"
$assetPath = Join-Path $assetDir "det_500m.onnx"
$url = "https://github.com/deepinsight/insightface/releases/download/v0.7/buffalo_s.zip"
$expectedZipSha256 = "D85A87F503F691807CD8BB97128BDF7A0660326CD9CD02657127FA978BAB8B5E"
$expectedModelSha256 = "5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A"

function Assert-Sha256 {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path,
        [Parameter(Mandatory = $true)]
        [string]$Expected
    )

    $actual = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash
    if ($actual -ne $Expected.ToUpperInvariant()) {
        throw "SHA-256 mismatch for ${Path}: expected ${Expected}, got ${actual}"
    }
    Write-Host "SHA256 verified: ${Path}"
}

if (Test-Path -LiteralPath $assetPath) {
    Assert-Sha256 -Path $assetPath -Expected $expectedModelSha256
    if (Test-Path -LiteralPath $zipPath) {
        Assert-Sha256 -Path $zipPath -Expected $expectedZipSha256
    }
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

Assert-Sha256 -Path $zipPath -Expected $expectedZipSha256

Write-Host "Extracting buffalo_s package..."
Expand-Archive -LiteralPath $zipPath -DestinationPath $extractDir -Force
$model = Get-ChildItem -LiteralPath $extractDir -Filter "det_500m.onnx" -File -Recurse |
    Select-Object -First 1

if ($null -eq $model) {
    throw "det_500m.onnx was not found in the downloaded package."
}

Copy-Item -LiteralPath $model.FullName -Destination $assetPath -Force
$hash = Get-FileHash -LiteralPath $assetPath -Algorithm SHA256
Assert-Sha256 -Path $assetPath -Expected $expectedModelSha256

Write-Host "Model installed: $assetPath"
Write-Host "SHA256: $($hash.Hash)"
