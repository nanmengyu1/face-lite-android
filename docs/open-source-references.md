# GitHub 开源来源与复用说明

| 用途 | 仓库 | 当前用途 |
|---|---|---|
| CameraX | https://github.com/android/camera-samples | 预览、ImageAnalysis、生命周期参考 |
| SCRFD | https://github.com/deepinsight/insightface | 检测模型、输入归一化、输出解码参考 |
| Android 人脸应用参考 | https://github.com/deepinsight/insightface/tree/master/cpp-package/inspireface/android/InspireFaceExample | 分析线程、注册、识别、活体页面结构参考 |
| EdgeFace | https://github.com/otroshi/edgeface | 识别模型和 PyTorch 推理参考 |
| MiniFASNetV2 | https://github.com/minivision-ai/Silent-Face-Anti-Spoofing | 活体模型、80x80 预处理参考 |
| 活体 Android 示例 | https://github.com/minivision-ai/Silent-Face-Anti-Spoofing-APK | Android 活体流程参考 |
| ONNX Runtime | https://github.com/microsoft/onnxruntime | ONNX Runtime Android 依赖与 API |
| CameraX 社区架构参考 | https://github.com/AnhTrung732/Face_Recognition_Realtime_CameraX | CameraX 人脸注册流程参考，不采用其 FaceNet/MTCNN 作为最终模型 |

## 项目自主实现

- Android 界面和覆盖层。
- CameraX 帧到 Bitmap 的转换与镜像处理。
- SCRFD 在 Android/Kotlin 中的 ONNX 预处理、输出解码和 NMS。
- 后续 AIDL、双进程、有界队列、Semaphore 和性能记录。

## 禁止事项

- 不整包复制社区工程后改包名。
- 不删除原项目许可证和版权说明。
- 不把官方模型代码描述成本人原创。
- 不提交来源不明或禁止再分发的模型权重。
