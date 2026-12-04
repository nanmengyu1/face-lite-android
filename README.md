# FaceLite

基于 Android 前置摄像头的离线人脸检测、活体检测和身份识别工程，面向《操作系统》综合实验。

当前版本为 `0.4.0`，已经实现 SCRFD、EdgeFace-XXS 和 MiniFASNetV2 的单进程顺序流水线。双进程、AIDL、线程池、Semaphore、系统状态页和性能基线属于后续阶段，尚未实现。

完整计划和当前进度见：

- `docs/project-master-plan.md`
- `docs/week5-week6-plan.md`

## 环境

- Windows 10/11，PowerShell
- JDK 17 源码兼容级别，当前命令行验证使用 JDK 21
- Gradle 9.3.1、Android Gradle Plugin 9.1.1
- Android SDK 36.1
- CameraX 1.7.0
- ONNX Runtime Android 1.32.0
- Android 真机，Android 7.0（API 24）及以上
- `arm64-v8a`、`armeabi-v7a`

`local.properties` 中的 `sdk.dir` 必须指向本机 Android SDK。Android Studio 版本和最终测试手机型号尚未固定，需要在真机验收前补充记录。

## 模型

应用需要以下三个模型：

| 模型 | 用途 | 输入 | SHA-256 |
|---|---|---|---|
| SCRFD-500M-KPS | 人脸检测和五点关键点 | 640×640 RGB | `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A` |
| EdgeFace-XXS | 512 维人脸特征 | 112×112 RGB | `F66F7DE60BB202170E5580CE463AD32D77EFBC0F26F3802CBBC0C74DF094E5E6` |
| MiniFASNetV2 | 真人/攻击分类 | 80×80 BGR | `BBF14A0F3FFAEE0084F2EF8084591A6AB6800BE10ED2992FD255C1DFDC33518B` |

模型文件位于 `app/src/main/assets/models/`，ONNX 权重被 `.gitignore` 排除，不直接提交到 Git。

获取 SCRFD：

```powershell
.\scripts\fetch_scrfd_model.ps1
```

获取上游工程并转换 EdgeFace 与 MiniFASNetV2：

```powershell
.\scripts\fetch_convert_aux_models.ps1 -PythonExe python
```

转换脚本需要 `torch`、`timm`、`onnx`、`onnxruntime`、`numpy`，并会比较 PyTorch 与 ONNX Runtime 输出。详细命令见 `tools/model-conversion/README.md`。

## 构建

在项目根目录执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

Debug APK：

```text
app\build\outputs\apk\debug\app-debug.apk
```

## 连接真机

1. 手机开启开发者选项和 USB 调试。
2. 连接数据线，并在手机上确认 RSA 授权。
3. 确认设备状态：

```powershell
adb devices -l
```

只应在设备状态显示为 `device` 时继续。

安装并启动：

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.swu.os.facelite/.MainActivity
```

## 使用流程

1. 第一次启动时允许应用使用摄像头。
2. 将前置摄像头对准一张真人脸。
3. 查看实时预览、人脸框、五个关键点、置信度、检测耗时和 FPS。
4. 点击“注册”，输入名称后保持单张真人脸，等待界面显示注册完成。
5. 保持识别开启，应用会在活体稳定后显示匹配身份或“未知”。
6. 点击“暂停识别/开始识别”切换身份匹配状态。
7. 点击“删除”，选择已有模板并删除。
8. 切到后台时 CameraX 停止，回到前台后恢复；退出 Activity 时关闭模型和摄像头线程。

## 当前流水线

```text
前置摄像头
→ CameraX ImageAnalysis
→ RGBA 转 Bitmap、旋转和前摄镜像
→ SCRFD 检测与五点关键点
→ 单张人脸判断
→ MiniFASNetV2 活体检测
→ 五帧中三帧确认
→ 五点仿射对齐到 112×112
→ EdgeFace 提取 512 维特征
→ 余弦相似度匹配
→ 界面显示
```

当前由 `CameraAnalysis` 单线程执行格式转换和全部推理，识别阈值固定为 `0.45`，活体真人概率阈值为 `0.65`。

## 源码目录

```text
app/src/main/java/com/swu/os/facelite/
├── MainActivity.kt
├── alignment/
│   └── FaceAligner.kt
├── camera/
│   └── RgbaBitmapConverter.kt
├── detection/
│   ├── FaceDetection.kt
│   ├── ScrfdDetector.kt
│   └── ScrfdPostProcessor.kt
├── liveness/
│   ├── LivenessDetector.kt
│   └── LivenessSmoother.kt
├── pipeline/
│   └── FacePipeline.kt
├── recognition/
│   ├── EdgeFaceDetector.kt
│   ├── EmbeddingStore.kt
│   └── IdentityMatcher.kt
└── ui/
    └── DetectionOverlayView.kt
```

## 已验证和尚未完成

已有记录包括：

- SCRFD、EdgeFace 和 MiniFASNetV2 的模型哈希与桌面样例验证。
- SCRFD 后处理、活体平滑和身份匹配单元测试。
- Debug APK 构建成功，并包含三个 ONNX 模型和 ONNX Runtime 本地库。

尚未完成：

- 当前没有连接 Android 真机，缺少安装、截图、视频和现场运行证据。
- 注册、识别、活体、删除和生命周期的真机回归测试。
- 固定手机、系统和 APK 版本后的准确率、延迟、FPS、CPU 和内存数据。
- AIDL、独立推理进程、线程池、Semaphore、背压、状态页和 Perfetto Trace。

## 已知限制

- 只处理单张人脸的活体和识别流程。
- 模型预处理和阈值只在小样本课程数据上验证，不能声称具有生产级准确率。
- 当前不包含双进程和系统机制实验代码。
- 模型再分发前仍需按第三方许可和课程要求复核。

## 文档

- `docs/architecture.md`：目标架构和数据流
- `docs/data-compliance.md`：数据最小化和隐私边界
- `docs/model-comparison.md`：三类模型对比
- `docs/open-source-references.md`：开源来源和复用边界
- `docs/week1-project-plan.md`：周计划和验收清单
- `docs/week2-verification.md`：模型和检测验证
- `docs/week3-week4-implementation.md`：识别、活体和完整流水线
- `docs/week5-week6-plan.md`：操作系统机制和性能基线计划
- `docs/project-master-plan.md`：总计划和任务状态
- `THIRD_PARTY_NOTICES.md`：第三方许可说明
