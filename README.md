# FaceLite

Android 前置摄像头实时人脸检测工程，面向《操作系统》综合实验第 1-2 周任务。

## 环境

- Windows 10/11
- Android Studio 或命令行 Gradle
- JDK 17+
- Android SDK 36.1
- Android 真机，Android 7.0（API 24）及以上
- 当前仅打包 `arm64-v8a` 与 `armeabi-v7a` 真机 ABI
- CameraX 1.7.0
- ONNX Runtime Android 1.32.0

## 下载 SCRFD 模型

模型权重不直接提交到 Git。首次构建前，在项目根目录执行：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\fetch_scrfd_model.ps1
```

脚本从 InsightFace 官方 v0.7 发布包中提取 `det_500m.onnx`。使用前请阅读模型随包提供的许可证和 InsightFace 项目说明。

模型 SHA-256：

```text
5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A
```

## 构建

```powershell
.\gradlew.bat :app:assembleDebug
```

APK 输出：

```text
app\build\outputs\apk\debug\app-debug.apk
```

## 连接真机

1. 手机开启开发者选项和 USB 调试。
2. 使用 USB 数据线连接电脑并确认 RSA 授权。
3. 执行：

```powershell
adb devices -l
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.swu.os.facelite/.MainActivity
```

## 第 2 周验收

- 默认打开前置摄像头。
- 屏幕显示实时预览。
- 检测框、5 个关键点和置信度叠加到预览上。
- 顶部显示模型名、人脸数、检测耗时和分析帧率。
- 无权限、模型缺失、无摄像头设备时显示错误提示。
- 切到后台后相机停止，回到前台后恢复。

## 已验证

- `:app:testDebugUnitTest`：2 个 SCRFD 后处理测试通过。
- `:app:assembleDebug`：APK 构建成功。
- 桌面 ONNX Runtime：输入 640x640，输出 9 个张量。
- InsightFace 测试人脸：检测到 1 张脸，置信度约 0.84，解码出 5 个关键点。

真机截图仍需连接 Android 手机后补充。

## 当前目录

```text
app/src/main/java/com/swu/os/facelite/
├── MainActivity.kt
├── camera/
│   └── RgbaBitmapConverter.kt
├── detection/
│   ├── FaceDetection.kt
│   ├── ScrfdDetector.kt
│   └── ScrfdPostProcessor.kt
└── ui/
    └── DetectionOverlayView.kt
```

## 已记录的开源来源

详见 `docs/open-source-references.md` 和 `docs/model-comparison.md`。
