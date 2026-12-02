# 第 3-4 周实现记录

## 已完成

- SCRFD 五点关键点输出用于 112x112 人脸对齐。
- EdgeFace-XXS ONNX 特征提取，输出 512 维并执行 L2 归一化。
- 余弦相似度匹配，阈值设为 `0.45`。
- 本地身份注册、更新、识别、未知拒识和删除。
- MiniFASNetV2 的 2.7 倍人脸扩展裁剪和 80x80 推理。
- 活体结果采用最近 5 次结果中的至少 3 次真人判定。
- 完整顺序：检测 → 活体 → 对齐 → EdgeFace → 匹配。
- 主界面增加“注册”“暂停识别”“删除”操作。

## 模型

| 模型 | 输入 | 输出 | ONNX SHA-256 |
|---|---|---|---|
| EdgeFace-XXS | 1x3x112x112 | 1x512 embedding | `F66F7DE60BB202170E5580CE463AD32D77EFBC0F26F3802CBBC0C74DF094E5E6` |
| MiniFASNetV2 | 1x3x80x80 | 1x3 logits | `BBF14A0F3FFAEE0084F2EF8084591A6AB6800BE10ED2992FD255C1DFDC33518B` |

转换一致性：

```text
EdgeFace max_abs_diff = 1.113862e-06
MiniFASNetV2 max_abs_diff = 5.960464e-07
```

## 识别校验

使用同一人的两张测试图：

```text
Rob_Lowe_0001 vs Rob_Lowe_0002: cosine = 0.603064
```

使用不同人的测试图：

```text
Rob_Lowe vs Nathalie_Baye: cosine = 0.010324
Rob_Lowe vs image_T1: cosine = -0.019426
```

因此阈值设为 `0.45`。这只是当前小样本上的初始阈值，真机验收前仍需用更多正负样本校准并报告误接受、误拒绝。

## 活体校验

官方 MiniFASNetV2 的 `ToTensor` 保留 `[0,255]` 像素范围，模型输入使用 BGR 顺序。Android 移植已按此实现。

使用官方样例：

```text
真人 image_T1.jpg: real_probability = 0.990223
攻击 image_F1.jpg: real_probability = 0.001333
攻击 image_F2.jpg: real_probability = 0.000639
```

因此真人类概率阈值采用 `0.65`，并结合 5 帧中的 3 帧投票。

## 尚未完成

- 连接 Android 真机后的注册、识别和活体截图。
- 不同光照、打印照片和屏幕回放场景的阈值复测。
- 删除模板后的重启恢复测试。

## 第 4 周构建

```text
versionName = 0.4.0
APK = dist/FaceLite-week4-debug.apk
size = 78,560,919 bytes
SHA-256 = 05DBB36E6CC3141DA079E5A40BDDF78C115A220B358FFAB549581F4CB9C48BFA
```

APK 已包含：

```text
assets/models/det_500m.onnx
assets/models/edgeface_xxs.onnx
assets/models/minifasnetv2.onnx
```

当前 `adb devices -l` 仍未检测到真机，因此运行截图和现场性能验证待补。
