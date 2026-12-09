# 第 5-6 周代码实现记录

实现日期：2026-12-09

本记录只说明代码和采集工具实现，不包含真机功能验证、性能数据、截图或 Trace。

## 第 5 周实现

- 新增 AIDL：`IInferenceService`、`IInferenceCallback`。
- 新增独立进程服务：`InferenceService`，进程名 `:inference`。
- 新增单进程/双进程客户端：
  - `LocalInferenceClient`
  - `RemoteInferenceClient`
- 摄像头线程只负责转 Bitmap、JPEG 编码和投递。
- 推理进程使用固定线程池，线程名为 `InferenceWorker-N`。
- 每个推理线程拥有独立的 FacePipeline 和 ONNX Session。
- 客户端和服务端分别使用 `Semaphore` 限制在途任务。
- 使用有界 `ArrayBlockingQueue` 和拒绝策略实现背压与丢帧。
- 请求携带 requestId、帧到达时间和推理选项。
- 结果携带 PID、TID、服务接收/开始/结束时间和阶段耗时。
- 支持服务断开通知、请求超时和自动重连。
- 新增系统状态页，显示进程、线程池、许可、队列、丢包、IPC 和阶段延迟。
- 新增“运行配置”入口，可切换单/双进程、1/2/4 线程和两档队列策略。

## 第 6 周实现

- 摄像头、Binder、服务、推理和显示阶段加入 `Trace` 区段。
- FrameRequest 和 InferenceResponse 使用统一单调时钟记录时间。
- App 自动写入设备端 `runs.csv`。
- 新增 `scripts/pull_telemetry.ps1`。
- 新增 `scripts/capture_perfetto.ps1`。
- 新增 I/O 事件链说明：`docs/io-event-chain.md`。
- 新增基线数据目录和字段说明：`experiments/baseline/README.md`。

## 明确未执行

- 未安装或运行 0.6.0 APK。
- 未证明主进程和 `:inference` 进程真实启动。
- 未测试服务终止、超时和重连。
- 未采集状态页截图、CSV、Perfetto Trace 或 CPU/内存数据。
- 未完成单/双进程、线程数和背压策略对照。
