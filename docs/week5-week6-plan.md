# 第 5-6 周实施与验收计划

更新日期：2026-12-03

本计划以课程要求和当前仓库实际状态为准。第 5 周完成操作系统机制及调试能力，第 6 周完成 I/O 事件链分析和功能、性能基线测量。模型优化、重复对照及最终报告集中放到第 7-8 周。

## 实现状态

2026-12-09：第 5 周代码以及第 6 周埋点和采集工具已经实现，Debug 编译通过。按照本次任务范围，没有执行真机功能验证、Perfetto/Profiler 采集、基线数据收集或优化前后对照。

## 当前基线

已完成：

- CameraX 前置摄像头预览、旋转和镜像处理。
- SCRFD、EdgeFace-XXS 与 MiniFASNetV2 的单进程顺序流水线。
- 本地人脸模板注册、识别、未知拒识和删除。
- 活体五帧中三帧稳定的判定。
- Debug APK 构建和部分桌面模型一致性验证。

当前缺口：

- `CameraAnalysis` 单线程同时执行图像转换、检测、活体和识别，没有推理线程池。
- 没有 `:inference` 独立进程、AIDL 接口或 Binder 客户端。
- 没有实际使用 `Semaphore`，也没有有界队列、在途任务限制和丢帧统计。
- 没有 PID、TID、请求编号、IPC 时延、连接状态、异常和重连记录。
- 没有系统运行状态/调试页面。
- 没有摄像头 I/O 事件链时间戳、Perfetto Trace 或基线原始数据。
- vivo V2055A 已连接，FaceLite 0.4.0 已安装并完成基础检测、权限和生命周期验证。
- 第 2-4 周的真机截图、三段模型运行视频和真机性能数据仍待补。

## 最终交付物

第 5 周结束时：

- 可切换的单进程/双进程运行模式。
- `:inference` 推理服务与 AIDL 接口。
- 可配置推理线程池、实际生效的 `Semaphore` 和限流丢帧策略。
- 实时状态页。
- PID/TID、IPC 日志、Semaphore 状态和故障恢复证据。

第 6 周结束时：

- 摄像头回调至 UI 显示的完整事件链说明。
- Perfetto/Android Studio Profiler Trace 及截图。
- 基线实验原始 CSV、汇总表和基线报告。
- 可复现实验条件、样本数和 P50/P95 统计。

## 第 5 周任务

### 1. 补齐真机前置证据

1. 连接 Android 真机，确认 USB 调试授权。
2. 重新构建并安装 APK。
3. 补拍无权限、无脸、单脸、多脸、注册、识别、真人和攻击场景。
4. 固定并记录手机型号、Android 版本、CPU、RAM、CameraX、Gradle 和 ONNX Runtime 版本。

真机不可用会阻塞第 5-6 周最终验收，不能用模拟器替代。

### 2. 定义 Binder 协议

新增 `ipc/` 包和 AIDL 文件，建议接口包含：

```text
submitFrame(requestId, jpegBytes, registrationName, recognize)
cancel(requestId)
getServiceStatus()
```

回调至少返回：

```text
requestId
faceCount
detectionMs
livenessMs
recognitionMs
endToEndMs
registrationName
matchName
similarity
servicePid
errorCode
errorMessage
```

注意：Binder 单次事务不能直接传递任意大小的 RGBA 帧。640x480 RGBA 帧约 1.2 MB，不能直接作为普通 Binder 数组传输。课程原型可先发送压缩 JPEG；如研究原始帧传输，应使用共享内存或文件描述符，并单独记录编解码/拷贝开销。

### 3. 创建独立推理进程

在 `AndroidManifest.xml` 中添加非导出服务：

```xml
<service
    android:name=".ipc.InferenceService"
    android:process=":inference"
    android:exported="false" />
```

推理服务负责加载三个模型和执行检测、活体、对齐、特征提取。主进程保留 CameraX、UI、模板交互和 Binder 客户端。

必须提供真实可运行的单进程/双进程切换，不能只画架构图。

### 4. 增加推理线程池

- 摄像头线程只负责取帧、旋转/镜像、压缩、限制在途任务和投递。
- UI 主线程只处理界面状态。
- 推理进程使用固定大小 `ExecutorService`，线程名应包含 `InferenceWorker`。
- 线程池大小至少支持 1、2、4 的可配置切换；设备能力不足时允许跳过 4。
- 分别记录应用层队列时长和 ONNX Runtime 内部线程数，不能把二者混为内核 CPU 调度。

### 5. 增加 Semaphore 和背压

- 代码中必须直接出现 `Semaphore.acquire/tryAcquire` 与 `finally { release() }`。
- 客户端和服务端分别管理自己的许可额度，普通 Kotlin `Semaphore` 不得描述为跨进程共享信号量。
- 对比“仅 KEEP_ONLY_LATEST/无额外限制”和“有界在途任务/丢旧帧”两种策略。
- 异常、超时、取消和服务断连路径都必须释放许可。

状态页至少实时显示其中三项：

```text
可用许可数
在途推理任务数
待处理队列长度
已处理帧数
被丢弃帧数
```

### 6. 记录 IPC 和线程证据

每次请求至少记录：

```text
requestId
frameArrivedAt
encodedAt
binderSentAt
serviceReceivedAt
inferenceStartedAt
inferenceFinishedAt
resultReceivedAt
displayedAt
clientPid
servicePid
workerTid
serviceConnected
errorCode
```

时间戳统一使用同一时钟源的单调时间，优先使用 `SystemClock.elapsedRealtimeNanos()`。

### 7. 增加系统运行状态页

页面至少显示：

- 主进程 PID、推理进程 PID。
- 服务连接状态、请求总数、失败数和 IPC 平均/P95 时延。
- 推理线程池大小、线程名和运行状态。
- Semaphore 可用许可、在途任务、队列长度和丢帧数。
- 检测、活体、识别、端到端耗时。
- 单进程/双进程当前模式及切换入口。

### 8. 验证异常和重连

- 在推理进行中终止 `:inference` 进程。
- 验证主进程不崩溃、界面提示明确、在途许可被释放。
- 验证请求超时和重连恢复。
- 保存 `logcat`、状态页截图和恢复后的成功请求记录。

### 9. 第 5 周验收命令

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
adb devices -l
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell dumpsys activity processes | Select-String -Pattern 'com.swu.os.facelite'
```

必须检查退出码和实际输出，确认列表中同时出现主进程和 `:inference` 进程。

## 第 6 周任务

### 1. 建立摄像头 I/O 事件链

绘制并验证以下链路：

```text
摄像头硬件事件/驱动
→ Camera HAL/系统服务
→ CameraX/Camera2
→ 应用 ImageAnalysis 回调
→ 帧转换和编码
→ Binder 投递
→ 推理任务排队
→ 推理开始/结束
→ 结果回到主进程
→ UI 显示
```

报告必须说明普通 Android App 只能观测应用回调及系统 Trace，不能直接编写摄像头硬件中断服务程序，也不能保证读取底层 IRQ。

### 2. 采集系统 Trace

- 使用 Perfetto 或 Android Studio Profiler 录制至少一次完整交互。
- 覆盖摄像头回调、线程唤醒、等待、推理执行、Binder 和 UI 更新。
- 保存原始 Trace 文件，不只保存截图。
- Trace 文件建议放入 `experiments/traces/`，截图和操作说明一并保留。

### 3. 固定测试条件

每组实验固定：

```text
同一台 Android 真机
同一 Android 版本
同一 APK commit
同一三个模型及输入尺寸
同一 CameraX 分辨率和方向
同一光照环境
同一测试人员和操作流程
```

记录每次配置的样本数、平均值、P50、P95、最小/最大值和失败次数。

### 4. 完成基线对照

第 6 周至少完成：

| 实验主题 | 配置 | 主要指标 |
|---|---|---|
| 基线运行 | 原始模型、默认配置 | 三模型延迟、端到端延迟、有效 FPS |
| 进程与 IPC | 单进程、双进程 | IPC 时延、端到端延迟、内存、故障恢复 |
| 线程调度 | 至少两种线程池大小 | CPU、P50/P95 延迟、UI 卡顿 |
| 信号量与背压 | 无额外限制、有界并发/丢帧 | 排队延迟、丢帧率、有效 FPS、内存 |

每个主要配置建议至少重复 20 次；如受限，必须如实报告实际样本数，不能将少量结果描述为稳定结论。

### 5. 保存原始数据

建议目录：

```text
experiments/
├── baseline/
│   ├── runs.csv
│   └── summary.csv
├── traces/
│   ├── baseline.perfetto-trace
│   └── dual-process.perfetto-trace
├── screenshots/
└── logs/
```

`runs.csv` 至少包含：

```text
timestamp
commit
mode
thread_count
queue_policy
request_id
phone_model
android_version
frame_arrived_ns
binder_sent_ns
service_received_ns
detection_ms
liveness_ms
recognition_ms
end_to_end_ms
queue_ms
display_ms
processed
dropped
faces
liveness_result
identity_result
cpu_percent
memory_mb
error
```

### 6. 生成基线报告

基线报告至少包含：

- 测试环境和固定条件。
- 每组配置的样本数、均值、P50、P95。
- 单进程/双进程的 IPC、延迟、内存和故障恢复对比。
- 不同线程配置的延迟、FPS、CPU 和 UI 卡顿对比。
- 无额外限制/有界并发与丢帧的稳定性和排队延迟对比。
- 至少一个失败或异常样例及原因分析。
- 明确区分应用层任务队列和内核 CPU 调度。

## 推荐实现顺序

1. 连接真机，补齐第 2-4 周运行证据。
2. 把模型流水线从 `MainActivity`/`FacePipeline` 中解耦，形成可在同进程或服务进程调用的接口。
3. 定义 AIDL 和 JPEG 帧传输协议。
4. 建立 `:inference` 服务并完成单进程/双进程等价性验证。
5. 增加线程池、Semaphore、队列和丢帧统计。
6. 增加状态页、日志和异常重连。
7. 加入事件时间戳与 Perfetto Trace。
8. 运行基线矩阵，保存原始 CSV 并生成基线报告。

## 完成定义

满足以下条件才算完成第 5-6 周：

- APK 在 Android 真机运行，三个模型功能仍可用。
- PID 证明主进程和推理进程真实存在。
- AIDL 请求和结果可追踪，IPC 日志含请求编号、时间、PID 和异常。
- 线程池、Semaphore 获取/释放和丢帧路径均有真实代码与运行证据。
- 状态页可动态展示进程、线程、队列和阶段耗时。
- 推理服务终止后界面能提示、恢复并重新连接。
- Perfetto/Profiler Trace 和基线原始数据已保存。
- 报告中单进程/双进程、线程配置和背压策略均有可复核数据。

## 不属于第 5-6 周

- 第 7 周的 FP16/INT8、NNAPI 等优化结论。
- 第 8 周的最终 Word、PPT 和答辩准备。

但第 5-6 周必须开始保存截图、日志、CSV 和 Trace，后续报告不得补造数据。
