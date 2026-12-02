# Model Conversion

These scripts convert the official PyTorch weights to ONNX for the Android
application.

Required Python packages:

```text
torch
timm
onnx
onnxruntime
numpy
```

## EdgeFace-XXS

```powershell
python .\tools\model-conversion\convert_edgeface.py `
  --upstream .\.tools\upstream\edgeface-main `
  --checkpoint .\.tools\upstream\edgeface-main\checkpoints\edgeface_xxs.pt `
  --output .\app\src\main\assets\models\edgeface_xxs.onnx
```

## MiniFASNetV2

```powershell
python .\tools\model-conversion\convert_minifas.py `
  --upstream .\.tools\upstream\Silent-Face-Anti-Spoofing-master `
  --checkpoint .\.tools\upstream\Silent-Face-Anti-Spoofing-master\resources\anti_spoof_models\2.7_80x80_MiniFASNetV2.pth `
  --output .\app\src\main\assets\models\minifasnetv2.onnx
```

Both scripts compare PyTorch and ONNX Runtime outputs and fail if the maximum
absolute difference exceeds `1e-5`.
