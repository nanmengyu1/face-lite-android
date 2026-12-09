# 第 6 周基线数据目录

当前只建立目录与字段约定，尚未执行基线验证。

## 采集流程

1. 固定手机、系统版本、APK、三个模型、CameraX 分辨率和光照条件。
2. 在 App 的“状态 → 运行配置”中选择实验配置。
3. 每种配置重复执行同一操作流程。
4. 下拉设备端 `runs.csv`：

```powershell
.\scripts\pull_telemetry.ps1
```

5. 将每组配置输出分别保存，例如：

```text
single-t1-q2.csv
single-t2-q2.csv
dual-t1-q2.csv
dual-t2-q2.csv
dual-t4-q8.csv
```

## 必填字段

```text
timestamp
app_version
mode
thread_count
queue_capacity
in_flight_limit
request_id
phone_model
android_version
frame_arrived_ns
service_received_ns
inference_started_ns
inference_finished_ns
result_received_ns
displayed_ns
ipc_ms
end_to_end_ms
detection_ms
liveness_ms
recognition_ms
heavy_stage_ms
faces
liveness_stable
identity_name
similarity
status
error
```

汇总时必须报告样本数、均值、P50、P95、最小/最大值以及丢弃和失败数量。
