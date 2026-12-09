# 摄像头 I/O 与推理事件链

更新日期：2026-12-09

本文描述 FaceLite 0.6.0 的可观测事件链。当前只完成代码埋点和采集工具，尚未执行真机 Trace 或基线验证。

## 分层链路

```text
摄像头硬件事件/驱动
→ Android Camera HAL / cameraserver
→ CameraX / Camera2
→ ImageAnalysis 回调
→ RGBA 转 Bitmap、旋转和镜像
→ JPEG 编码
→ Binder 客户端请求
→ :inference 服务接收
→ 推理线程池排队
→ SCRFD / MiniFASNetV2 / EdgeFace
→ Binder 结果回调
→ 主线程绘制覆盖层和状态文字
```

普通 Android 应用只能观测 CameraX 回调和系统 Trace，不能直接编写摄像头硬件中断服务程序，也不能保证读取底层 IRQ。应用层任务队列也不等同于 Linux 内核 CPU 调度。

## 时间戳

所有跨进程时间戳使用 `SystemClock.elapsedRealtimeNanos()`：

| 字段 | 产生位置 | 含义 |
|---|---|---|
| `frameArrivedNs` | `MainActivity.analyzeFrame` | CameraX 回调交给应用分析线程 |
| `serviceReceivedNs` | `InferenceService.submitFrame` | Binder 服务收到帧 |
| `inferenceStartedNs` | `InferenceRuntime.processFrame` | 推理工作线程开始处理 |
| `inferenceFinishedNs` | `InferenceRuntime.processFrame` | 三模型流水线结束 |
| `resultReceivedNs` | `InferenceClient` 回调 | 主进程收到推理结果 |
| `displayedNs` | `MainActivity.updateResult` | 覆盖层和状态文字更新 |

派生指标：

```text
queueMs = inferenceStartedNs - serviceReceivedNs
ipcAndCallbackMs = resultReceivedNs - inferenceFinishedNs
endToEndMs = resultReceivedNs - frameArrivedNs
displayMs = displayedNs - resultReceivedNs
```

## Trace 区段

应用已加入以下 `Trace.beginSection`：

```text
FaceLite.frame
FaceLite.convert
FaceLite.jpegEncode
FaceLite.submit
FaceLite.binder.submit
FaceLite.binder.receive
FaceLite.service.decode
FaceLite.inference
FaceLite.binder.result
FaceLite.display
```

Perfetto 中应重点查看：

- `CameraAnalysis` 线程的唤醒、转换和编码。
- `InferenceWorker-*` 线程的排队、运行和等待。
- `:inference` 进程的 PID 与线程 TID。
- `binder/binder_transaction` 事件。
- UI 主线程的显示区段。
- CPU 频率和调度唤醒。

## 原始数据

设备端自动写入：

```text
/sdcard/Android/data/com.swu.os.facelite/files/telemetry/runs.csv
```

CSV 包含请求编号、进程/线程、时间戳、IPC、端到端、三阶段延迟、人脸数、身份和错误字段。

拉取命令：

```powershell
.\scripts\pull_telemetry.ps1
```

## 尚未执行

- 真机前后台与旋转期间的 Perfetto Trace。
- 单进程/双进程、1/2/4 线程和不同队列配置的重复基线。
- Android Studio Profiler 的 CPU、内存和线程状态截图。
- 基线 CSV 的均值、P50、P95 和对照分析。
