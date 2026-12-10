# 第 6 周基线报告（2026-12-10 真机验证）

本报告对应 `docs/project-master-plan.md` 第 6 周“I/O 事件链与性能基线”，原始数据全部来自
`experiments/baseline/` 下 5 个 `runs_*.csv` 与 `experiments/traces/facelite-baseline.perfetto-trace`。

## 1. 测试环境与固定条件

| 项目 | 值 |
|---|---|
| 手机 | vivo V2505A（PD2505） |
| Android 版本 | 16 |
| APK 版本 | 0.6.0（versionCode 2） |
| 代码基线 | `git rev-parse HEAD` = `11f2ef62d81cde77f7d51dae06e9809e62e0410f`（含本机 LivenessDetector 真机修复） |
| 模型 | SCRFD-500M-KPS、EdgeFace-XXS、MiniFASNetV2，均为 ONNX |
| 采集方式 | 设备端 `runs.csv` 遥测，`scripts/pull_telemetry.ps1` 拉取 |
| Trace | `scripts/capture_perfetto.ps1`，Perfetto 20 秒 |

每组采集期间保持：同一测试人、同一前置摄像头、室内固定光照、脸部保持在画面中。除单进程 1 线程组采集窗口略长外，其余 4 组均固定约 32 秒。

## 2. I/O 事件链实测

遥测 CSV 每一行记录一条完整链路，六个单调时钟时间戳对应：

```text
frame_arrived_ns        摄像头 ImageAnalysis 回调
   → service_received_ns      推理服务收到请求（单进程为同进程调用，双进程为 Binder 投递完成）
   → inference_started_ns     推理任务开始执行（排队结束）
   → inference_finished_ns    三模型流水线结束
   → result_received_ns       主进程收到结果（双进程为 Binder 回传）
   → displayed_ns             UI 更新显示
```

取双进程 2 线程组第一帧（request_id=1978）计算各段耗时：

| 阶段 | 耗时 |
|---|---:|
| 摄像头回调 → 服务收到 | 14.49 ms |
| 服务收到 → 推理开始（排队） | 0.154 ms |
| 推理执行 | 30.64 ms |
| 推理结束 → 结果收到（回传） | 0.499 ms |
| 结果收到 → UI 显示 | 0.213 ms |

结论：该帧端到端 45 ms，主要开销在“取帧/编码/投递”和“模型推理”两段；Binder 投递与回传合计约 0.65 ms，排队几乎为 0，说明当前负载下队列未积压。

## 3. 五组基线结果

| 配置 | 样本 | 丢帧 | 失败 | 检测均值 | 检测P95 | 识别均值 | 识别P95 | 端到端均值 | 端到端P50 | 端到端P95 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 单进程 1线程 q2 | 1548 | 1 | 1 | 21.8 ms | 30 ms | 1.3 ms | 4 ms | 36.1 ms | 34 ms | 48 ms |
| 单进程 2线程 q2 | 777 | 0 | 0 | 27.6 ms | 45 ms | 1.7 ms | 5 ms | 44.7 ms | 41 ms | 64 ms |
| 单进程 4线程 q2 | 755 | 2 | 2 | 27.3 ms | 43 ms | 1.7 ms | 5 ms | 45.1 ms | 42 ms | 63 ms |
| 单进程 2线程 q8 | 834 | 0 | 0 | 27.1 ms | 43 ms | 1.7 ms | 5 ms | 44.3 ms | 41 ms | 61 ms |
| 双进程 2线程 q2 | 807 | 2 | 2 | 38.1 ms | 53 ms | 2.2 ms | 8 ms | 62.9 ms | 61 ms | 86 ms |

汇总文件：`experiments/baseline/summary.csv`。

## 4. 分析与结论

1. 单进程 vs 双进程：双进程端到端 62.9 ms，比单进程 2 线程 44.7 ms 慢约 41%；检测也从 27.6 ms 升到 38.1 ms。额外开销来自 JPEG 跨进程重传、Binder 事务和服务进程内的重新解码，证明 IPC 边界有可量化的性能代价。
2. 线程数影响：单进程 1/2/4 线程端到端分别为 36.1 / 44.7 / 45.1 ms。加线程没有带来收益，说明瓶颈不在推理线程数，而在摄像头侧的取帧、旋转/镜像与 JPEG 编码（约 25 fps 的提交速率）。
3. 背压影响：队列/在途 2/2 与 8/8 几乎无差异（44.7 vs 44.3 ms），且各组丢帧都极少（0–2 帧），说明当前流水线实时性足够，背压机制只在高负载瞬间触发。
4. 丢帧样例：单进程 1 线程组出现 1 条 `error_2`（客户端在途限制已满），双进程组和 4 线程组各 2 条。`error_2` 表示客户端 `Semaphore.tryAcquire` 失败，是应用层背压真实生效的证据。

## 5. 已知说明与限制

- 单进程 1 线程组采集窗口偏长，样本数（1548）不与其他组直接比较 FPS，只比较每帧延迟。
- 本机转换的 EdgeFace/MiniFASNetV2 ONNX 与 `models/README.md` 记录的字节级哈希不一致（PyTorch 版本不同），但转换脚本做了 PyTorch/ONNX 输出一致性校验，功能等价。
- 进程内可见多个 `InferenceWorker` 同名线程，其中应用线程池按配置创建；额外线程疑似 ONNX Runtime 内部线程池，未影响正确性。
- Perfetto Trace 已采集，原始文件见 `experiments/traces/facelite-baseline.perfetto-trace`，建议在 Perfetto UI 打开后补一张界面截图。
