# Model Conversion

These scripts convert the official PyTorch weights to ONNX for the Android
application.

Upstream repositories are pinned to exact commits in `docs/upstream-lock.md`.
Do not replace these commits with moving branch names when reproducing the
reported ONNX hashes.

Required Python packages:

```text
torch
timm
onnx
onnxruntime
numpy
```

## EdgeFace-XXS

FP32:

```powershell
python .\tools\model-conversion\convert_edgeface.py `
  --upstream .\.tools\upstream-pinned\extracted\edgeface-ba955538e06a03249ce4f6a3217a1031b44b631f `
  --checkpoint .\.tools\upstream-pinned\extracted\edgeface-ba955538e06a03249ce4f6a3217a1031b44b631f\checkpoints\edgeface_xxs.pt `
  --precision fp32 `
  --output .\app\src\main\assets\models\edgeface_xxs.onnx
```

FP16:

```powershell
python .\tools\model-conversion\convert_edgeface.py `
  --upstream .\.tools\upstream-pinned\extracted\edgeface-ba955538e06a03249ce4f6a3217a1031b44b631f `
  --checkpoint .\.tools\upstream-pinned\extracted\edgeface-ba955538e06a03249ce4f6a3217a1031b44b631f\checkpoints\edgeface_xxs.pt `
  --precision fp16 `
  --output .\app\src\main\assets\models\edgeface_xxs_fp16.onnx
```

FP16 conversion keeps public input and output tensors as FP32 to avoid changing
the Android preprocessing interface. It requires `onnxconverter-common`.

## MiniFASNetV2

```powershell
python .\tools\model-conversion\convert_minifas.py `
  --upstream .\.tools\upstream-pinned\extracted\Silent-Face-Anti-Spoofing-b6d5f04ad78778917853b25c778acef6d5626d15 `
  --checkpoint .\.tools\upstream-pinned\extracted\Silent-Face-Anti-Spoofing-b6d5f04ad78778917853b25c778acef6d5626d15\resources\anti_spoof_models\2.7_80x80_MiniFASNetV2.pth `
  --output .\app\src\main\assets\models\minifasnetv2.onnx
```

Both scripts compare PyTorch and ONNX Runtime outputs and fail if the maximum
absolute difference exceeds `1e-5`.
