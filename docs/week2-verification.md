# 第 2 周验证记录

验证日期：2026-12-02

## 模型

| 项目 | 结果 |
|---|---|
| 文件 | `app/src/main/assets/models/det_500m.onnx` |
| 大小 | 2,524,817 bytes |
| SHA-256 | `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A` |
| 输入 | `input.1`，类型 `tensor(float)`，原始形状 `[1,3,?,?]` |
| 实际输入 | `[1,3,640,640]` |
| 输出数量 | 9 |

ONNX 输出形状：

```text
scores: [12800,1], [3200,1], [800,1]
boxes:  [12800,4], [3200,4], [800,4]
kps:    [12800,10], [3200,10], [800,10]
```

## 单元测试

执行：

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

结果：

```text
ScrfdPostProcessorTest
- anchorCentersFollowFeatureMapOrder: PASS
- nmsKeepsHighestScoringOverlappingBox: PASS
```

## 桌面推理校验

使用 InsightFace 测试图片 `Rob_Lowe_0001.jpg`，采用与 Android 相同的：

- 640x640 letterbox；
- RGB 通道；
- `(pixel - 127.5) / 128` 归一化；
- 8、16、32 三组 stride 解码；
- 置信度阈值 0.5；
- NMS 阈值 0.4。

结果：

```text
faces = 1
score ≈ 0.84
bbox  ≈ (78.32, 61.84, 175.11, 195.72)
keypoints = 5
```

检测框覆盖测试图片中的人脸，五个关键点位于双眼、鼻尖和两侧嘴角，说明模型文件、归一化和解码逻辑一致。

## Android 构建

执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

结果：成功。

Debug APK：

```text
dist/FaceLite-week2-debug.apk
size = 72,255,728 bytes
SHA-256 = CAD2D58A67CCFAFE3B177779FB256F54171673955A9DE8E3E16DA3651A3BB30C
```

APK 签名校验：

```text
Verified using v2 scheme: true
Number of signers: 1
```

APK 内已确认包含：

```text
assets/models/det_500m.onnx
lib/arm64-v8a/libonnxruntime.so
lib/arm64-v8a/libonnxruntime4j_jni.so
lib/armeabi-v7a/libonnxruntime.so
lib/armeabi-v7a/libonnxruntime4j_jni.so
```

## 尚未完成

- 当前 `adb devices -l` 没有连接真机。
- 未能完成 APK 真机安装和实时前置摄像头截图。
- 未能验证具体手机的旋转方向、镜像方向和帧率。

连接真机后需要补充：

1. 无权限截图。
2. 无脸预览截图。
3. 单脸检测框和关键点截图。
4. 多脸提示或框选截图。
5. 检测耗时和 FPS 截图。
