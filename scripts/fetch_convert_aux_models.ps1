param(
    [string]$PythonExe = "python",
    [switch]$PrepareOnly
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$tools = Join-Path $root ".tools"
$upstream = Join-Path $tools "upstream-pinned"
$extractDir = Join-Path $upstream "extracted"
$edgeCommit = "ba955538e06a03249ce4f6a3217a1031b44b631f"
$silentCommit = "b6d5f04ad78778917853b25c778acef6d5626d15"
$edgeArchiveSha256 = "5F4064DE8390B279CBEF7AAD25602DF26980273CD837E977F0B21A0194E4B160"
$silentArchiveSha256 = "801E5AFC49C587566EA55833D47C7C9EC12A7B5823031C4EECD6C6CA99131474"
$edgeCheckpointSha256 = "5B6BAC48EA660ACA185BE8A8AC934DB2093B51259461721DA53C468230BC24C9"
$silentCheckpointSha256 = "A5EB02E1843F19B5386B953CC4C9F011C3F985D0EE2BB9819EEA9A142099BEC0"
$edgeZip = Join-Path $upstream "edgeface-$edgeCommit.zip"
$silentZip = Join-Path $upstream "silent-face-$silentCommit.zip"
$edgeDir = Join-Path $extractDir "edgeface-$edgeCommit"
$silentDir = Join-Path $extractDir "Silent-Face-Anti-Spoofing-$silentCommit"
$edgeCheckpoint = Join-Path $edgeDir "checkpoints\edgeface_xxs.pt"
$silentCheckpoint = Join-Path $silentDir "resources\anti_spoof_models\2.7_80x80_MiniFASNetV2.pth"
$onnxTools = Join-Path $tools "python310"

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

function Get-PinnedArchive {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path,
        [Parameter(Mandatory = $true)]
        [string]$Url,
        [Parameter(Mandatory = $true)]
        [string]$ExpectedSha256
    )

    if (-not (Test-Path -LiteralPath $Path)) {
        curl.exe -L --retry 5 --retry-delay 3 -o $Path $Url
        if ($LASTEXITCODE -ne 0) {
            throw "Download failed with exit code $LASTEXITCODE for ${Url}"
        }
    }
    Assert-Sha256 -Path $Path -Expected $ExpectedSha256
}

New-Item -ItemType Directory -Path $tools, $upstream, $extractDir -Force | Out-Null

Get-PinnedArchive `
    -Path $edgeZip `
    -Url "https://codeload.github.com/otroshi/edgeface/zip/$edgeCommit" `
    -ExpectedSha256 $edgeArchiveSha256

Get-PinnedArchive `
    -Path $silentZip `
    -Url "https://codeload.github.com/minivision-ai/Silent-Face-Anti-Spoofing/zip/$silentCommit" `
    -ExpectedSha256 $silentArchiveSha256

if (-not (Test-Path -LiteralPath $edgeCheckpoint)) {
    Write-Host "Extracting EdgeFace ${edgeCommit}..."
    Expand-Archive -LiteralPath $edgeZip -DestinationPath $extractDir -Force
}
if (-not (Test-Path -LiteralPath $silentCheckpoint)) {
    Write-Host "Extracting Silent-Face-Anti-Spoofing ${silentCommit}..."
    Expand-Archive -LiteralPath $silentZip -DestinationPath $extractDir -Force
}

if (-not (Test-Path -LiteralPath $edgeCheckpoint)) {
    throw "EdgeFace checkpoint was not found after extraction: ${edgeCheckpoint}"
}
if (-not (Test-Path -LiteralPath $silentCheckpoint)) {
    throw "MiniFASNetV2 checkpoint was not found after extraction: ${silentCheckpoint}"
}

Assert-Sha256 -Path $edgeCheckpoint -Expected $edgeCheckpointSha256
Assert-Sha256 -Path $silentCheckpoint -Expected $silentCheckpointSha256

if ($PrepareOnly) {
    Write-Host "Pinned upstream sources are ready. Conversion skipped."
    return
}

if (Test-Path -LiteralPath $onnxTools) {
    $env:PYTHONPATH = "$onnxTools;$env:PYTHONPATH"
}

& $PythonExe (Join-Path $root "tools\model-conversion\convert_edgeface.py") `
    --upstream $edgeDir `
    --checkpoint $edgeCheckpoint `
    --output (Join-Path $root "app\src\main\assets\models\edgeface_xxs.onnx")
if ($LASTEXITCODE -ne 0) {
    throw "EdgeFace conversion failed with exit code $LASTEXITCODE"
}

& $PythonExe (Join-Path $root "tools\model-conversion\convert_minifas.py") `
    --upstream $silentDir `
    --checkpoint $silentCheckpoint `
    --output (Join-Path $root "app\src\main\assets\models\minifasnetv2.onnx")
if ($LASTEXITCODE -ne 0) {
    throw "MiniFASNetV2 conversion failed with exit code $LASTEXITCODE"
}
