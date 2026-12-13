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

## 真机功能回归

2026-12-11 在 vivo V2055A（Android 12/API 31）上安装 0.7.0（versionCode 3）完成以下功能回归：

| 场景 | 结果 |
|---|---|
| 单进程 + BOUNDED_QUEUE | 主进程 PID 17536；检测、活体、识别和状态页正常；在途限制触发客户端背压提示 |
| 单进程 + LATEST_ONLY | 在途限制 1；覆盖帧 3457；等待帧存在，最老等待 49 ms |
| 双进程 + BOUNDED_QUEUE | 主进程 PID 17536，`:inference` PID 5100；服务连接正常；IPC P50/P95 为 4/8 ms |
| 横竖屏重建 | 连续往返旋转后主/推理 PID 不变；无 `FATAL EXCEPTION`、`SIGABRT` 或 destroyed mutex |
| 前后台切换 | 两进程均存活；返回为 HOT 启动，PID 不变，错误日志为空 |
| 交互入口 | 暂停/恢复识别、注册对话框、模板删除列表和状态页动态字段均正常 |
| 状态显示稳定性 | 顶部状态最多每 1 秒刷新；推理错误最多每 5 秒提示一次并保留 2 秒；检测置信度、顶部状态和底部提示均改为带阴影文字，不再使用黑色矩形 |

真机回归同时发现并修复了 XML 膨胀缺少 `DetectionOverlayView(Context, AttributeSet)` 构造函数的问题。状态显示改造后的连续截图保存在本机 `experiments/screenshots/w7-clean-ui-1.png` 和 `w7-clean-ui-2.png`，人脸截图按项目规则不进入 Git。

静态检查使用 SDK `lint.bat` 对 Gradle 生成的 Lint 模型执行。由于 SDK Lint 9.0.0 缺少 Groovy 且无法正确解析当前 AGP 依赖，排除 `GradleDetector` 和 `Instantiatable` 两个工具误报组后，结果为 `No issues found`，退出码 0。完整 Gradle `:app:lintDebug` 仍受 Maven 依赖下载阻塞。

## 蓝色界面重设计

2026-12-13 对相机主界面进行蓝白主题重设计，保留原有四个操作入口和全部推理功能：

- 主界面不显示品牌名称，让相机画面和识别状态成为主体。
- 顶部状态使用白色文字和深蓝阴影，不再使用黑色或深色卡片背景。
- 底部操作区改为浅蓝白圆角玻璃面板，按钮增加注册、扫描、删除和设置矢量图标。
- 注册按钮使用蓝色主渐变，识别暂停时切换为蓝色高亮，删除按钮保留低饱和红色警示。
- 流程提示改为蓝白胶囊样式，检测框改为白色，关键点保留青蓝色。
- 注册、删除、状态和运行配置弹窗使用 Light Dialog 蓝白圆角主题；输入文字和列表文字使用深蓝，输入提示使用灰蓝。
- 状态文字继续低频刷新，避免重新引入高频闪动。

`testDebugUnitTest`、`assembleDebug` 和 SDK Lint 均通过。中间版本已在真机确认主界面、暂停态和弹窗布局；最终输入文字和全部弹窗复核因设备再次断开尚未完成。

## 未执行

- 没有生成 FP16 ONNX。
- 没有运行优化前后实验。
- 没有准确率、延迟、CPU、内存、功耗或 UI 卡顿数据。
- 非 Root 真机不允许从 ADB shell 注入 `SIGKILL`，本轮未重测推理进程异常重连。
- `ADAPTIVE` 阈值和效果尚未验证。

## 构建检查

```text
:app:assembleDebug
BUILD SUCCESSFUL
```
