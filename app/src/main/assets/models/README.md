# Model Files

The application expects these files in this directory:

```text
det_500m.onnx
edgeface_xxs.onnx
edgeface_xxs_fp16.onnx
minifasnetv2.onnx
```

Download SCRFD with:

```powershell
.\scripts\fetch_scrfd_model.ps1
```

Current verified model:

- Source: InsightFace `buffalo_s` release package
- SHA-256: `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A`
- Size: 2,524,817 bytes

The ONNX file is ignored by Git. Check the model source and license before
redistributing the APK outside the course environment.

Verified hashes:

```text
det_500m.onnx
5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A

edgeface_xxs.onnx
F66F7DE60BB202170E5580CE463AD32D77EFBC0F26F3802CBBC0C74DF094E5E6

minifasnetv2.onnx
BBF14A0F3FFAEE0084F2EF8084591A6AB6800BE10ED2992FD255C1DFDC33518B
```

EdgeFace and MiniFASNetV2 conversion commands are documented in
`tools/model-conversion/README.md`.

`edgeface_xxs_fp16.onnx` is optional. It is generated only for the Week 7
model-variant experiment and must be validated before comparing accuracy or
latency with `edgeface_xxs.onnx`.
