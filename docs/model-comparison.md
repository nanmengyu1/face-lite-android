# 三模型对比与部署计划

| 项目 | SCRFD-500M-KPS | EdgeFace-XXS | MiniFASNetV2 |
|---|---|---|---|
| 功能 | 人脸检测与五点关键点 | 人脸特征提取 | 静默活体检测 |
| 来源 | InsightFace | otroshi/edgeface | MiniVision |
| 代表规模 | 500M 级轻量检测器 | 1.24M 参数，94.72 MFLOPs | 0.435M 参数，81 MFLOPs |
| 典型输入 | 640x640 RGB | 112x112 RGB | 80x80 RGB |
| 输出 | 分数、bbox、5 点关键点 | 归一化特征向量 | 真人/攻击分数 |
| 实现顺序 | 第 2 周 | 第 3 周 | 第 4 周 |
| 主要风险 | 输出解码、NMS、旋转坐标 | 模型转换、阈值校准 | 光照、屏幕回放、模型融合 |

## 仓库与复用边界

- SCRFD 模型和推理流程参考 `deepinsight/insightface`。只复用模型、配置与解码思路，应用结构由本项目实现。
- EdgeFace 参考 `otroshi/edgeface`。使用 PyTorch 权重转换为 ONNX，Android 侧实现预处理和余弦匹配。
- MiniFASNetV2 参考 `minivision-ai/Silent-Face-Anti-Spoofing`。第 4 周只部署一个 2.7 倍裁剪的 80x80 模型，避免一开始引入三尺度融合复杂度。
- CameraX 参考 `android/camera-samples`。
- ONNX Runtime 使用官方 Maven Android 包，不修改第三方运行时源码。

## 许可与提交

| 仓库 | 仓库许可 | 提交策略 |
|---|---|---|
| InsightFace / SCRFD | 见仓库内 `detection/scrfd/LICENSE` | 代码思路和脚本可复用；模型二进制通过下载脚本获取 |
| EdgeFace | 见仓库 `LICENSE` | 记录模型和代码来源，不默认再分发权重 |
| Silent-Face-Anti-Spoofing | Apache-2.0 | 保留 NOTICE，确认模型权重使用范围 |
| CameraX samples | Android 官方示例 | 参考结构与实现方式 |

最终报告必须分别列出“第三方代码”“实际修改”“本人原创功能”。
