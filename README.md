# FaceLite

基于 Android 前置摄像头的离线人脸检测、活体检测和身份识别工程，面向《操作系统》综合实验。

当前版本为 `0.9.0`，实现 SCRFD、EdgeFace-XXS 和 MiniFASNetV2，支持单/双进程、AIDL、有界推理线程池、Semaphore、系统状态页、事件时间戳和设备端 CSV。V3 增强版本在 V2 基础上增加可滚动主页仪表盘、四项底部导航、每人最多 3 张人脸模板、录入质量评分、7 天识别趋势、管理员角色、CSV 批量导入、本地 AES-GCM 加密存储、密码加密备份恢复、中英文界面资源和更大的触控区域。

远端 `master` 不跟踪 PNG、JPG 等栅格图片；实验截图和测试输入仅保存在本机 `experiments/` 目录，并由 `.gitignore` 排除。Android 应用图标使用矢量 XML 资源。

完整计划和当前进度见：

- `docs/project-master-plan.md`
- `docs/week5-week6-plan.md`
- `docs/contributions.md`

## 实测环境

验证日期：2026-12-04

| 项目 | 实测值 | 验证方式 |
|---|---|---|
| 开发系统 | Windows 11，10.0 amd64 | Gradle 环境信息 |
| Android Studio | 2025.3 | 本机安装信息 |
| JDK | 21.0.7，源码/目标兼容级别为 Java 17 | `java -version` 和 Gradle 配置 |
| Gradle / AGP | 9.3.1 / 9.1.1 | Wrapper 和根工程配置 |
| compileSdk / targetSdk / minSdk | 36.1 / 36.1 / 24 | `app/build.gradle.kts` |
| Android SDK 平台 | `android-34`、`android-36.1` | SDK `platforms` 目录 |
| CameraX | 1.7.0 | Gradle 依赖 |
| ONNX Runtime Android | 1.32.0 | Gradle 依赖 |
| 测试手机 | vivo V2055A，设备代号 `PD2055` | `adb devices -l`、系统属性 |
| 手机系统 | Android 12，API 31 | 系统属性 |
| SoC | Qualcomm SM8250 | `ro.soc.model` |
| 主 ABI | `arm64-v8a` | 系统属性 |
| 支持的 ABI | `arm64-v8a, armeabi-v7a, armeabi` | 系统属性 |
| 运行内存 | 7,833,464 kB，约 7.47 GiB | `/proc/meminfo` |
| 屏幕 | 1080×2400，480 dpi | `wm size`、`wm density` |
| 数据分区 | 224 GB，剩余约 34 GB | `df -h /data` |
| ADB 状态 | `device` | `adb devices -l` |

`local.properties` 中的 `sdk.dir` 必须指向本机 Android SDK。后续验收和性能实验应继续使用上述测试设备与固定 APK 版本。

## 模型

应用需要以下三个模型：

| 模型 | 用途 | 输入 | SHA-256 |
|---|---|---|---|
| SCRFD-500M-KPS | 人脸检测和五点关键点 | 640×640 RGB | `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A` |
| EdgeFace-XXS | 512 维人脸特征 | 112×112 RGB | `F66F7DE60BB202170E5580CE463AD32D77EFBC0F26F3802CBBC0C74DF094E5E6` |
| MiniFASNetV2 | 真人/攻击分类 | 80×80 BGR | `BBF14A0F3FFAEE0084F2EF8084591A6AB6800BE10ED2992FD255C1DFDC33518B` |

模型文件位于 `app/src/main/assets/models/`，ONNX 权重被 `.gitignore` 排除，不直接提交到 Git。

上游源码版本已固定：

- EdgeFace：`ba955538e06a03249ce4f6a3217a1031b44b631f`
- MiniFASNetV2：`b6d5f04ad78778917853b25c778acef6d5626d15`
- SCRFD：InsightFace `v0.7` 的 `buffalo_s.zip`

完整 commit、归档哈希、权重哈希和许可证记录见 `docs/upstream-lock.md`。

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
adb shell am start -n com.swu.os.facelite/.LoginActivity
```

## 使用流程

1. 首次启动填写姓名、身份证号、手机号并设置至少 4 位密码/PIN；第一个注册账号为管理员，后续账号为普通用户。
2. 登录后进入“主页”仪表盘，查看人员数、平均录入质量、今日识别数、最近 7 天趋势和常用工具。
3. 底部固定横向四项导航：主页、信息录入、检测、我的；检测页保持无操作按钮，只显示人脸框与识别结果。
4. 信息录入：点击注册，填写姓名、性别、年龄、编号、手机号和备注，保持单张真人脸完成活体与模板保存；同一人最多保留 3 张模板。
5. 主页与我的：管理当前账号的人员库、识别记录、运行状态、设置、备份恢复和帮助；删除人员、清空数据、批量导入、备份恢复和高级运行配置仅管理员可执行。
6. 批量导入使用 `docs/person-import-template.csv` 规定的列：`name,gender,age,label,phone,note`。
7. 备份文件使用用户设置的备份密码加密，换机恢复时输入同一密码；恢复后按当前设备的 Android Keystore 重新加密。
8. 首次登录会显示简短使用引导；人员、模板和识别记录均按当前账号隔离。
9. 切到后台时 CameraX 停止，回到前台后恢复；退出 Activity 时关闭客户端和模型。

## 当前流水线

```text
前置摄像头
→ CameraX ImageAnalysis
→ RGBA 转 Bitmap、旋转和前摄镜像
→ JPEG 编码
→ 单进程本地调度 / Binder 双进程投递
→ BOUNDED_QUEUE、LATEST_ONLY 或 ADAPTIVE 背压策略
→ SCRFD 检测与五点关键点
→ MiniFASNetV2 活体检测
→ 五点仿射对齐
→ EdgeFace 特征提取
→ 本地模板匹配
→ 结果回调、CSV 记录和界面显示
```

`CameraAnalysis` 只负责取帧、转换、编码和投递，不执行模型推理。单进程模式使用本地有界线程池；双进程模式通过 AIDL 将 JPEG 帧发送到 `:inference` 服务。每个推理线程持有独立 FacePipeline，避免多个线程共享同一 ONNX Session。

EdgeFace 支持 FP32 和 FP16 模型变体。`LATEST_ONLY` 在客户端额度不足时只保留一个最新等待帧；`ADAPTIVE` 根据最近端到端延迟在普通拒绝和最新帧合并之间切换。

识别阈值固定为 `0.45`，活体真人概率阈值为 `0.65`。

## 源码目录

```text
app/src/main/java/com/swu/os/facelite/
├── MainActivity.kt
├── model/
│   └── ModelAssetLoader.kt
├── ipc/
│   ├── InferenceClient.kt
│   ├── InferenceProtocol.kt
│   ├── InferenceService.kt
│   ├── LocalInferenceClient.kt
│   └── RemoteInferenceClient.kt
├── runtime/
│   ├── InferenceRuntime.kt
│   └── RuntimeSettings.kt
├── telemetry/
│   └── TelemetryCsvWriter.kt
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

## 真机验证与尚未完成

已有记录包括：

- SCRFD、EdgeFace 和 MiniFASNetV2 的模型哈希与桌面样例验证。
- SCRFD 后处理、活体平滑和身份匹配单元测试。
- Debug APK 构建成功，并包含三个 ONNX 模型和 ONNX Runtime 本地库。
- 修复 Activity 销毁与 ONNX Session 并发关闭导致的原生崩溃；真机多次前后台切换和横竖屏旋转后保持运行。
- 0.6.0 的 AIDL、独立服务、线程池、Semaphore、状态页和初始化工具均通过 Debug 编译。
- 0.7.0 的 EdgeFace 模型变体、最新帧/自适应背压、实验入口和统计工具已通过 Debug 编译。

尚未完成：

- 已在 vivo V2055A 上完成安装、权限拒绝、无脸、单脸、横屏和前后台恢复验证。
- 已保存 `人脸 3`、三个检测框和 15 个关键点的多脸真机截图。
- 注册、识别、活体和删除流程仍需完整的真机回归测试。
- 固定手机、系统和 APK 版本后的准确率、延迟、FPS、CPU 和内存数据。
- 0.6.0 双进程进程隔离、服务终止重连、线程池配置和背压策略尚未做真机验证。
- 尚未采集 Perfetto Trace、CSV 基线、CPU/内存数据和优化对照。
- 尚未生成并验证 FP16 EdgeFace 模型。
- 尚未执行 B0/M1/S1/C1/A1/T1/T2/T4 的优化前后对照。

## 已知限制

- 只处理单张人脸的活体和识别流程。
- 模型预处理和阈值只在小样本课程数据上验证，不能声称具有生产级准确率。
- 0.6.0 的双进程和系统机制代码已实现，但未经运行时验收，不能据此声称性能已改善。
- FP16 和最新帧策略只完成代码与工具，不能据此声称一定更快或精度不降。
- 模型再分发前仍需按第三方许可和课程要求复核。

## 文档

- `docs/architecture.md`：目标架构和数据流
- `docs/data-compliance.md`：数据最小化和隐私边界
- `docs/model-comparison.md`：三类模型对比
- `docs/upstream-lock.md`：上游 commit、归档和模型哈希
- `docs/open-source-references.md`：开源来源和复用边界
- `docs/week1-project-plan.md`：周计划和验收清单
- `docs/week2-verification.md`：模型和检测验证
- `docs/week3-week4-implementation.md`：识别、活体和完整流水线
- `docs/week5-week6-plan.md`：操作系统机制和性能基线计划
- `docs/week5-week6-implementation.md`：第 5-6 周代码实现记录
- `docs/io-event-chain.md`：摄像头 I/O、Binder 和推理事件链
- `docs/week7-optimization.md`：第 7 周优化实现说明
- `docs/optimization-matrix.md`：第 7 周实验矩阵
- `docs/contributions.md`：成员分工、模块和 commit 对应
- `docs/project-master-plan.md`：总计划和任务状态
- `THIRD_PARTY_NOTICES.md`：第三方许可说明
