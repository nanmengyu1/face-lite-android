# 第 7 周优化代码说明

实现日期：2026-12-11

本文件只说明代码与实验工具实现，不包含优化前后测量结果。

## 模型侧：EdgeFace FP32/FP16

- 新增 `EdgeFaceModelVariant`，支持 `FP32` 和 `FP16`。
- [convert_edgeface.py](../tools/model-conversion/convert_edgeface.py) 新增 `--precision fp16`。
- FP16 转换保留公开输入输出为 FP32，Android 预处理接口不变。
- `FacePipeline` 接受 EdgeFace 模型资产路径。
- 单进程和双进程推理都按当前配置选择模型。
- 状态页和 CSV 记录模型变体与模型大小。

FP16 模型必须在后续验证前实际生成；本阶段没有运行转换或精度测试。

## 系统侧：最新帧优先与自适应背压

新增三种策略：

```text
BOUNDED_QUEUE
LATEST_ONLY
ADAPTIVE
```

`FramePolicyInferenceClient` 包裹本地或远端客户端：

- 有界策略：许可不足时保留原错误。
- 最新帧策略：保留一个最新等待帧，旧等待帧标记为 `FRAME_COALESCED`。
- 自适应策略：近期端到端延迟达到阈值后启用最新帧合并。
- 每次完成或失败后自动尝试提交等待中的最新帧。
- 状态和遥测记录覆盖次数、是否存在等待帧及等待时间。

代码结构保持精简：

- 8 组实验配置直接定义在 `RuntimeSettings.kt`，不再维护独立配置类文件。
- 单个最新等待帧的保存、取用和年龄计算内联在 `FramePolicyInferenceClient`。
- 配置选择使用统一的 `Week7Profile.matches` 判断，避免主界面重复比较字段。
- 重构后删除 2 个辅助 Kotlin 文件，功能与外部接口不变。

## 实验入口

状态页“运行配置”提供 B0、M1、S1、C1、A1、T1、T2、T4 八组配置。也可通过启动参数选择：

```powershell
adb shell am start -n com.swu.os.facelite/.MainActivity `
  --es week7_profile C1 `
  --es process_mode SINGLE_PROCESS
```

## 工具

- `scripts/run_week7_matrix.ps1`：按配置启动 App 并拉取真实 CSV。
- `scripts/summarize_week7.py`：按配置聚合均值、P50、P95、最小/最大值，并生成 CSV、Markdown 和 SVG 图。

统计脚本在无数据时直接失败，不会生成虚构结果。

## 未执行

- 没有生成 FP16 ONNX。
- 没有安装或启动 0.7.0。
- 没有运行优化前后实验。
- 没有准确率、延迟、CPU、内存、功耗或 UI 卡顿数据。

## 构建检查

```text
:app:assembleDebug
BUILD SUCCESSFUL
```
