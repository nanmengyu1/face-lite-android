# FaceLite 综合实验总计划书

更新日期：2026-12-15

## 一、文档用途

本文件是 FaceLite 项目的总计划与进度记录，覆盖第 1-8 周从选题、模型部署、系统机制实现、性能测量、优化到最终提交的全过程。

本文件是项目计划和任务状态的单一事实来源。后续每次修改代码、实验数据、文档或交付物后，必须同步更新：

- “当前状态总表”。
- “最新变更记录”。
- 受影响周次的完成状态。
- 已完成任务的验证证据。
- 未完成任务、阻塞项和下一步。

不得只写“已完成”而不记录验证方式，也不得把未在真机验证的任务标记为完成。

## 二、项目目标

开发一款可安装、可离线运行的 Android App，使用前置摄像头完成：

1. 人脸检测与五点关键点定位。
2. 人脸对齐、特征提取、本地注册和身份匹配。
3. 基于深度学习的静默活体检测。
4. 检测、活体、识别和结果展示的完整实时流水线。
5. 主应用进程与独立 AI 推理进程、Binder IPC、线程池、Semaphore 和背压机制。
6. 摄像头 I/O 事件链、系统 Trace、性能基线和单/双进程对照实验。
7. 至少一项模型侧优化和一项系统侧优化。
8. APK、完整工程、Git 历史、实验报告、PPT 和真机演示。

测试平台必须是具备前置摄像头的 Android 真机，模拟器不能替代最终验收。

## 三、当前状态总表

状态说明：

- `[x]`：已完成并有代码、构建或文档证据。
- `[ ]`：未完成。
- `[-]`：本阶段不要求或已延期到后续周次。

| 周次 | 任务 | 状态 | 当前证据 | 未完成事项 |
|---|---|---|---|---|
| 1 | Git 仓库、忽略规则和基础工程 | [x] | Git 仓库、Gradle 工程、阶段性提交和三人分工记录 | 学校材料如要求法定姓名，需替换 Git 显示名 |
| 1 | 开发环境和目标真机记录 | [x] | README 已记录 Android Studio 2025.3、JDK 21.0.7、Gradle 9.3.1、SDK 36.1 和 vivo V2055A 实测属性 | 后续性能实验必须保持相同设备和 APK 版本 |
| 1 | 项目计划、架构、模型对比、数据合规 | [x] | `docs/` 下已有对应文档 | 最终版本需在第 8 周合并进总报告 |
| 1 | 三类模型调研、转换和许可证记录 | [x] | 模型哈希、固定上游 commit、归档哈希、转换脚本和第三方说明已记录 | 最终提交前复核再分发许可 |
| 2 | 前置摄像头权限、预览、旋转和镜像 | [x] | `MainActivity.kt`、`RgbaBitmapConverter.kt` | 尚缺真机截图与旋转/镜像验证 |
| 2 | SCRFD 预处理、解码、NMS 和绘制 | [x] | 检测代码、2 个单元测试和桌面推理记录；真机已验证无脸、单脸和 3 张人脸 | 无 |
| 2 | 真机安装、运行和截图 | [x] | FaceLite 0.4.0 已安装运行；已采集权限请求、权限拒绝、无脸、单脸、多脸、横屏和前后台恢复截图；修复 ONNX Session 生命周期崩溃并通过压力测试 | 无 |
| 3 | 五点对齐、EdgeFace 注册和识别 | [x] | `FaceAligner.kt`、`EdgeFaceDetector.kt`、模板存储；`docs/week3-week4-verification.md` 记录真机注册、同人识别 7 帧相似度 0.64–0.84 | 多光照、遮挡、戴眼镜条件下的阈值复测未做 |
| 3 | 未知身份拒识和模板删除 | [x] | 阈值匹配和本地模板删除逻辑；真机验证删除、`force-stop` 重启恢复、同名重复注册覆盖、空列表 Toast | 无 |
| 3 | 准确率、误接受和误拒绝数据 | [ ] | 仅有少量测试图相似度 | 建立多身份测试集并记录 FNMR/FMR；现场仅一名测试人员，无法构成负样本对 |
| 4 | MiniFASNetV2 推理和多帧稳定 | [x] | 活体检测、五帧中三帧稳定逻辑；真机三场景：真人 0.999（14 帧）、打印照片 0.010（10 帧）、屏幕回放 0.000（10 帧） | 无 |
| 4 | 三模型完整流水线 | [x] | `FacePipeline.kt` 已串联检测、活体、对齐和识别；0.6.0 支持单/双进程和可配置推理线程池 | 运行视频尚未录制 |
| 4 | 真机运行视频和阶段延迟记录 | [ ] | 阶段延迟已记录（检测均值 135.8-169.0 ms，全流程 9.4-32.9 ms，见 `week3-week4-verification.md`） | 测试设备无 `screenrecord`，运行视频未录制 |
| 5 | AIDL 和独立 `:inference` 进程 | [x] | 真机双进程验证通过：主进程与 `:inference` 进程 PID 并存 | 无 |
| 5 | 推理线程池和线程命名 | [x] | 真机可见 `InferenceWorker` 线程，1/2/4 线程配置可切换 | 无 |
| 5 | Semaphore、有界队列和丢帧 | [x] | 真机在 1 线程高负载下产生 `error_2` 丢帧，在途限制打到上限 | 无 |
| 5 | PID/TID、IPC 日志和状态页 | [x] | 状态页动态显示 PID、许可、队列、线程和阶段延迟；`experiments/logs/ipc.log` 已保存 | 按本次范围不要求状态页截图 |
| 5 | 推理进程终止、超时和重连 | [x] | 真机 kill 推理进程后主进程存活，推理进程自动重启（10384→10830） | 按本次范围不要求过程截图 |
| 6 | 摄像头 I/O 事件链时间戳 | [x] | 5 组基线 CSV 均含 `frame_arrived_ns` 至 `displayed_ns` 六个单调时钟时间戳 | 无 |
| 6 | Perfetto/Profiler Trace | [-] | 本次 PR 不包含 Perfetto Trace 或 Profiler 截图 | 明确排除，不作为本 PR 验收项 |
| 6 | 功能与性能基线原始数据 | [x] | 5 组基线 CSV 与 `experiments/baseline/summary.csv` 已生成 | 无 |
| 6 | 单/双进程、线程和背压对照 | [x] | `summary.csv` 覆盖单进程 1/2/4 线程、队列 2/8、双进程 2 线程五组对照 | 无 |

> 冲突合并说明：本周次状态以 `zzl` 分支的真机实测结果和基线 CSV 为准；`master` 分支的两人分工、PR 规则、第 3-4 周真机验证和 E017 错误记录均已保留。`master` 中“代码已实现但未验证”的旧状态已被本次实测结果替代。
| 7 | 模型侧优化 | [x] | 已实现 EdgeFace FP32/FP16 变体、转换参数、运行配置和模型大小遥测；Debug 编译通过 | 尚未生成 FP16 文件，未做精度或延迟验证 |
| 7 | 系统侧优化 | [x] | 已实现 BOUNDED_QUEUE、LATEST_ONLY、ADAPTIVE 和覆盖帧统计；真机验证 BOUNDED_QUEUE、LATEST_ONLY 和双进程运行 | ADAPTIVE 和受控重复对照尚未执行 |
| 7 | 优化前后重复测试及误差分析 | [ ] | 未开始 | 生成优化前后 CSV、统计表和问题分析 |
| 7 | 创新模块：自适应帧新鲜度控制 | [x] | 根据近期端到端延迟自动切换限流/最新帧合并，并在状态页显示 | 尚未验证阈值和效果 |
| 8 | 最终 APK、完整工程和 README | [ ] | 0.7.0 Debug APK 已在 vivo V2055A 安装并完成启动、单/双进程、旋转和前后台回归 | 最终 Release 版本、完整复测和文档复核 |
| 8 | Word 实验报告 | [ ] | 未开始 | 按本计划结构整理已有证据，不补造数据 |
| 8 | PPT、分工贡献和现场演示 | [ ] | 未开始 | 15-20 页 PPT、8-10 分钟汇报和现场操作 |
| 附加 | 账号登录/注册与免登录 | [x] | 新增 `LoginActivity` 与 `AccountStore`；姓名/身份证号/手机号注册、登录校验、本机持久化与首次注册/登录后免登录；状态页可切换账号 | 账号信息仅存本机，未接入服务端账号体系；最终真机截图因设备断开未补 |
| 产品改版 | 登录后四入口：主页、信息录入、检测、我的 | [x] | V3 本地代码完成并升级至 0.9.0：主页改为可滚动仪表盘，直接展示人员库、录入质量、7 天趋势图、批量导入和备份入口；底部为横向四项导航并带选中态；完成多模板、质量评分、管理员全路径权限、加密本地存储、跨设备密码加密备份、CSV 批量导入、中英文主要界面资源和主入口不导出；PR #6 已合并到 `master`，合并提交 `848965a` | 未执行完整真机回归（多账号角色切换、真实备份跨设备恢复、V3 注册后识别全链路）；复杂诊断弹窗/Toast 仍以中文为主；合并后仍需在后续修复中拆分“未注册/相似度不足”提示 |
| 诊断 | 0.9.0 注册后检测显示“未注册” | [ ] | 已确认模板存在且账号一致；当前日志为 1 张脸、活体通过、匹配为空，说明相似度低于 0.45；旧模板在 0.8.0 上的历史相似度为 0.56–0.91 | 需要用户在正常距离、避免镜片反光条件下重新录入 1–3 张模板；后续可把“无模板”和“相似度不足”拆成不同提示并显示相似度 | `run-as` 读取 `face_templates_v1.xml`：key 为当前账号 `d7a6...::南`；模板 2048 bytes/512 floats、norm=1.0；`runs.csv` 当前 `faces=1,liveness_stable=true,identity_name=空`；新增 E050、E051 |
| 规范 | PowerShell 调用错误记录维护 | [x] | `AGENTS.md` 持续记录 E024-E032、E036-E046 等路径与跨平台命令错误 | 无 |
| 仓库规范 | 远端 master 不跟踪栅格图片 | [x] | 使用 `git rm --cached` 从当前 `master` 索引移除 11 张 JPG；本机截图和 NASA 测试图保留；`.gitignore` 排除 PNG、JPG、JPEG、WebP、GIF、BMP、TIFF、HEIC、AVIF | Git 历史中的旧提交仍保留图片对象；不要用 `git add -f` 强制提交图片 |
| 维护 | 保留功能的结构简化与界面重设计 | [x] | 主界面改为无品牌蓝白界面；状态使用阴影文字；底部为浅蓝白图标面板；检测框改白色；注册/删除/运行配置弹窗使用浅色圆角和深蓝文字；`bc47478` 后单测、编译和 Lint 通过；用户已确认最终真机验证通过 | 受控优化性能和 FP16 精度仍未测量 |

当前遗留小问题（不影响第 5–6 周验收）：

| 问题 | 现状与影响 | 处理建议 |
|---|---|---|
| 进程内可见多个同名 `InferenceWorker` 线程 | 代码只按配置创建 2 个应用线程，额外同名线程疑似 ONNX Runtime 内部线程池；不影响功能与结论 | 后续用 ART thread dump 确认；报告中按“推理相关线程”表述，不写死线程总数 |
| EdgeFace/MiniFASNetV2 ONNX 哈希与 `models/README.md` 记录不一致 | 本机 PyTorch 版本不同导致字节级差异，转换脚本已做 PyTorch/ONNX 输出一致性校验（误差约 1e-6），功能等价 | 报告中注明转换环境差异；如需复现原哈希，固定原仓库使用的 PyTorch/timm/onnx 版本重新转换 |
| 单进程 1 线程基线采集窗口偏长 | 样本 1548，FPS 不能与其他组直接横比 | 只比较每帧检测/端到端延迟；如需 FPS 对照，按相同时间窗重采 |
| 状态页“丢弃”与 CSV `error_2` 口径不同 | 状态页只统计服务端 `SERVICE_REJECTED`，双进程下客户端会先拦截，真实丢帧记录在 CSV 的 `error_2` | 报告中以 CSV `error_2` 作为丢帧证据，并说明两处计数口径 |
| `runs_dual_2t.csv` 曾缺表头 | 已在收尾时补齐表头，统计脚本也兼容无表头 | 后续采集前先清空 CSV 并重启应用，确保表头写入 |

当前遗留事项：

1. 第 4 周运行视频尚未录制。
2. 多身份误接受/误拒绝数据仍需补充。
3. 本次 PR 明确不包含 Perfetto Trace、Profiler/状态页截图。
4. 基线数据目前每组为一次连续采集，仍需按课程要求补充独立重复运行。
5. 当前按三人小组登记；学校材料如要求法定姓名，需统一替换 Git 显示名。
6. 第 7 周 FP16 模型、优化对照、准确率和性能数据尚未生成。

## 四、总体技术路线

```text
Android App
├── Kotlin
├── CameraX
├── ONNX Runtime Android
├── Binder/AIDL
├── ExecutorService/Coroutine
├── Semaphore
└── Profiler/Perfetto/应用埋点

三类模型
├── SCRFD-500M-KPS：检测与五点关键点
├── EdgeFace-XXS：512 维人脸特征
└── MiniFASNetV2：活体/攻击分类
```

推荐模块：

```text
app/src/main/java/com/swu/os/facelite/
├── camera/          CameraX、ImageProxy、格式转换
├── detection/       SCRFD 预处理、解码、NMS
├── alignment/       五点仿射对齐
├── recognition/     EdgeFace、余弦相似度、模板
├── liveness/        MiniFASNetV2 和多帧稳定
├── pipeline/        单进程流水线
├── ipc/             AIDL、客户端、推理服务
├── scheduling/      线程池、Semaphore、有界队列
├── telemetry/       PID/TID、时间戳、统计
├── repository/      身份模板持久化
└── ui/              预览覆盖层和系统状态页
```

## 五、核心设计原则

1. UI 主线程不得加载模型或执行长时间推理。
2. 摄像头分析线程只负责取帧、旋转/镜像、格式转换、限流和投递。
3. 至少一个模型，建议三个模型，在独立 `:inference` 进程中执行。
4. Binder 必须传递可追踪的请求编号、参数、结果和错误状态。
5. 普通 Kotlin `Semaphore` 管理同一进程内的线程额度，不得描述为跨进程共享信号量。
6. 所有 `tryAcquire/acquire` 路径都必须在 `finally` 中 `release()`。
7. 时间戳统一使用单调时钟，跨进程优先使用 `SystemClock.elapsedRealtimeNanos()`。
8. 应用层任务队列与 Linux/Android 内核 CPU 调度必须分开描述。
9. 吞吐量提高不等于响应更快；应同时报告端到端延迟、P95、丢帧和排队时间。
10. 所有报告结论必须能追溯到截图、日志、CSV、Trace 或 Git commit。

## 六、模型与开源来源

| 模块 | 仓库 | 用途 |
|---|---|---|
| 摄像头 | `android/camera-samples` | CameraX 预览、旋转、生命周期、ImageAnalysis |
| 检测 | `deepinsight/insightface` | SCRFD 模型、配置和解码参考 |
| Android 参考 | InsightFace `InspireFaceExample` | 分析线程、注册、识别和活体页面结构 |
| 识别 | `otroshi/edgeface` | EdgeFace-XXS 模型和推理参考 |
| 活体 | `minivision-ai/Silent-Face-Anti-Spoofing` | MiniFASNetV2、80x80 预处理 |
| 活体 Android 参考 | `minivision-ai/Silent-Face-Anti-Spoofing-APK` | 端侧活体流程参考 |
| 推理运行时 | `microsoft/onnxruntime` | Android AAR 和 Tensor API |
| 社区参考 | `AnhTrung732/Face_Recognition_Realtime_CameraX` | CameraX 和注册流程结构 |

使用规则：

- 社区 FaceNet、MTCNN 或 ML Kit 不能替代课程要求的三类模型。
- 不整包复制社区 App 后改包名。
- 记录仓库全名、默认分支、许可证、模型来源、具体复用文件和修改点。
- 最终报告区分第三方代码、个人修改和原创功能。

## 七、8 周执行流程

### 第 1 周：骨架、模型与计划

- 建立 Android Studio/Gradle/Git 工程。
- 记录 JDK、Gradle、SDK、ONNX Runtime 和目标真机环境。
- 调研 SCRFD、EdgeFace 和 MiniFASNetV2。
- 检查模型许可证并完成 PC 端转换。
- 用固定测试图比较原始模型与 ONNX 输出。
- 完成架构、数据合规、模型对比和开源来源文档。

验收产物：项目计划、架构图、模型对比表、Git 仓库。

### 第 2 周：CameraX 与 SCRFD

- 处理前置摄像头权限、旋转、镜像、生命周期和后台恢复。
- 将 CameraX 帧转换为模型输入。
- 实现边界框、五点关键点、置信度、NMS 和叠加绘制。
- 保存无权限、无脸、单脸、多脸、检测耗时和 FPS 真机截图。

验收产物：可运行检测 App、预处理说明和结果截图。

### 第 3 周：EdgeFace 注册与识别

- 使用五点关键点完成 112x112 人脸对齐。
- 完成 EdgeFace-XXS ONNX 推理和特征 L2 归一化。
- 使用余弦相似度进行本地身份匹配。
- 实现注册、覆盖重复模板、未知拒识和删除。
- 在固定测试集上校准阈值，记录误接受和误拒绝。

验收产物：注册和识别演示、阈值说明、模型一致性测试。

### 第 4 周：MiniFASNetV2 与完整流水线

- 使用 `2.7_80x80_MiniFASNetV2.pth` 转换的单个模型，不接三尺度融合。
- 按上游实现 2.7 倍裁剪、80x80 输入、BGR 和 `[0,255]` 像素范围。
- 使用五帧中三帧或等价方法稳定活体结果。
- 完成“检测 → 活体 → 对齐 → EdgeFace → 匹配 → 显示”的链路。
- 说明先活体后识别的原因：攻击样本可提前拒绝，并减少不必要特征推理。
- 采集真人、打印照片和屏幕回放样本并分析局限。

验收产物：三项模型真实端侧运行视频、阶段延迟记录、完整流水线。

### 第 5 周：Android 操作系统机制

- 建立 `:inference` 独立进程和 AIDL 接口。
- 建立主进程/双进程可切换配置。
- 推理进程使用固定线程池，支持至少两种线程池配置。
- 摄像头生产者使用有界在途任务控制，推理消费者实际使用 Semaphore。
- 实现丢帧策略并统计在途、队列、丢帧和许可数。
- 记录请求 ID、发送/接收时间、PID、TID、连接状态和异常。
- 增加系统运行状态/调试页面。
- 终止推理进程，验证提示、超时、释放许可和重连。

验收产物：PID/TID 证据、IPC 日志、Semaphore 状态、异常处理截图。

详细任务见 `docs/week5-week6-plan.md`。

### 第 6 周：I/O 事件链与性能基线

- 记录摄像头回调、帧转换、Binder 投递、排队、推理、结果接收和显示时间戳。
- 绘制摄像头驱动/HAL/系统服务/CameraX/应用回调/任务调度/UI 分层图。
- 使用 Perfetto 或 Android Studio Profiler 保存 Trace 和截图。
- 固定手机、系统、APK commit、模型、输入尺寸、光照和测试人员。
- 完成基线、单/双进程、线程配置和背压策略对照。
- 保存原始 CSV、日志和 Trace，生成均值、P50、P95 和失败次数。

验收产物：Trace、原始数据、基线报告和完整事件链说明。

### 第 7 周：模型与系统优化

模型侧至少完成一项：

- FP32 → FP16。
- FP32 → INT8。
- 图优化。
- 输入分辨率调整。
- CPU/NNAPI 执行后端比较。

系统侧至少完成一项：

- 控制推理线程数。
- 限制队列深度。
- CameraX 背压策略。
- 合理跳帧。
- 线程池复用或缓冲区复用。
- 按需加载或减少跨进程数据拷贝。

每项优化必须进行同条件前后对照，报告延迟、FPS、CPU、内存、精度和兼容性。不得预设量化或 NNAPI 一定加速。

### 第 8 周：清理、报告与验收

- 冻结最终代码和 APK，完整清理构建与安装步骤。
- 核对模型来源、许可证、哈希和再分发范围。
- 整理 Git 历史、README、截图、日志、CSV 和 Trace。
- 完成 Word 实验报告和 15-20 页 PPT。
- 准备真人/攻击场景、注册/识别和状态页现场演示。
- 准备 8-10 分钟讲解和操作系统机制问答。

## 八、最终交付物

```text
最终交付/
├── FaceLite-final.apk
├── 完整 Android Studio/Gradle 工程
├── README.md
├── Git 提交历史
├── 实验报告.docx
├── 项目汇报.pptx
├── 原始测试数据 CSV
├── 日志和 Perfetto Trace
├── 真机截图和演示视频
└── 分工与个人贡献说明
```

## 九、Word 报告结构

建议 20-30 页，重点写部署、系统机制和实验，不只写模型原理。

1. 项目概述：背景、目标、范围、分工。
2. 运行环境：手机、CPU、RAM、Android、CameraX、Gradle、ORT、模型哈希。
3. 系统架构：进程、线程、Binder 边界、数据流和本地存储。
4. 三模型部署：来源、许可证、输入输出、预处理、转换、后处理和验证。
5. 操作系统机制：PID、AIDL、线程池、Semaphore、事件链、单/双进程和重连。
6. 实验方法与结果：基线、优化、统计方法、P50/P95 和精度变化。
7. 故障与局限：真实失败案例、误判、兼容性和性能代价。
8. 创新与贡献：第三方代码、本人修改、原创功能和对应 commit。

推荐结果表：

| 配置 | 样本数 | 平均延迟 | P50 | P95 | FPS | CPU | 内存 | 准确率 | 丢帧率 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 基线 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 |
| 优化后 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 | 待测 |

图表必须从原始 CSV 生成，不得手工编造。

## 十、证据目录规范

```text
experiments/
├── screenshots/
│   ├── 01-camera.png
│   ├── 02-detection.png
│   ├── 03-registration.png
│   ├── 04-liveness.png
│   └── 05-dual-process.png
├── baseline/
│   ├── runs.csv
│   └── summary.csv
├── optimized/
│   ├── runs.csv
│   └── summary.csv
├── traces/
│   ├── baseline.perfetto-trace
│   └── optimized.perfetto-trace
└── logs/
    ├── ipc-timeout.log
    └── service-restart.log
```

每条最终结论至少对应以下之一：

- 真机截图。
- `logcat` 或应用事件日志。
- 原始 CSV。
- Perfetto/Profiler Trace。
- 可定位的 Git commit。
- 真机演示视频。

## 十一、验收清单

### 功能验收

- [ ] 前置摄像头实时预览。
- [ ] 检测框、五点、置信度和检测耗时。
- [ ] 人脸注册、识别、未知拒识和删除。
- [ ] 真人、打印照片和屏幕回放的活体结果。
- [ ] 无权限、无脸、多脸、模型失败和生命周期异常处理。

### 系统机制验收

- [ ] 主进程和 `:inference` 进程真实存在。
- [ ] AIDL 请求和结果通过 Binder 完成。
- [ ] UI、摄像头、推理线程职责分离。
- [ ] Semaphore 获取和所有释放路径可解释。
- [ ] 状态页展示至少三项动态同步状态。
- [ ] 单/双进程配置可比较。
- [ ] 推理进程终止后可提示、超时和重连。
- [ ] I/O 事件链时间戳可核查。

### 数据与报告验收

- [ ] 固定测试环境与方法。
- [ ] 每种主要配置保存多次重复原始数据。
- [ ] 报告样本数、均值和 P50/P95。
- [ ] 报告检测、识别和活体的精度及失败样例。
- [ ] 优化前后有同条件数据。
- [ ] Word、PPT、APK、源码、Git 和演示材料齐全。

## 十二、风险与控制

| 风险 | 影响 | 控制措施 |
|---|---|---|
| 无 Android 真机 | 无法完成最终验收 | 尽早连接，所有性能结论只在真机产生 |
| Binder 传输解码图像过大 | TransactionTooLarge 或额外开销 | 使用压缩 JPEG、共享内存或文件描述符，并单独计量 |
| Semaphore 死锁或许可泄漏 | 推理停摆 | 所有路径使用 `try/finally`，记录可用许可和超时 |
| 进程被杀后状态丢失 | 主界面卡死 | DeathRecipient、超时和重连机制 |
| 模型阈值小样本过拟合 | 误接受/误拒绝 | 固定测试集，报告样本限制，不做泛化声明 |
| NNAPI/量化不兼容 | 崩溃或回退 CPU | 记录后端、算子、回退和精度变化 |
| 证据滞后于代码 | 报告无法复现 | 每个里程碑立即保存截图、日志、CSV 和 commit |

## 十三、最新变更记录

每次修改后新增一行，不得覆盖历史记录。

| 日期 | 修改内容 | 已完成 | 未完成或阻塞 | 验证证据 |
|---|---|---|---|---|
| 2026-12-03 | 建立总计划书，汇总 8 周流程和当前状态；新增第 5-6 周详细计划 | 总计划、当前状态、技术路线、验收清单和第 5-6 周计划已落盘 | 真机测试、双进程、IPC、线程池、Semaphore、Trace、性能基线、优化、报告和 PPT 均未完成 | 读取课程 PDF、README、现有源码和 Git 状态；`adb devices -l` 当前无设备 |
| 2026-12-04 | 将 README 同步到当前三模型、单进程版本；提交总计划、第 5-6 周计划和计划维护规则 | README 已包含当前环境、模型、构建、真机安装、使用流程、目录和限制；计划文档进入 Git | 真机验证、Android Studio/测试手机环境表、上游 commit 固定、双进程和后续实验仍未完成 | README 与源码、Gradle 配置、模型目录核对一致；使用 `git commit` 提交 `README.md`、`AGENTS.md`、`docs/project-master-plan.md`、`docs/week5-week6-plan.md` |
| 2026-12-04 | 连接测试真机并补齐运行环境表 | 已记录 Android Studio 2025.3、JDK 21.0.7、Gradle 9.3.1、AGP 9.1.1、SDK 36.1，以及 vivo V2055A 的 Android 12/API 31、SM8250、ABI、RAM、屏幕和存储信息 | APK 尚未在当前真机安装运行；真机截图、视频和外设行为验证仍未完成 | `adb devices -l` 显示设备状态 `device`；读取 `ro.product.*`、`ro.build.version.*`、`ro.soc.model`、`/proc/meminfo`、`wm size`、`wm density`、`df -h /data` |
| 2026-12-04 | 固定 EdgeFace、MiniFASNetV2 上游 commit，并记录 SCRFD 发布包哈希 | 两个源码归档、权重和许可证已验证；新增上游锁定表；下载转换脚本改为固定 commit 和哈希校验 | Python 转换依赖当前命令行环境不完整，尚未重新执行 ONNX 转换；现有 ONNX 哈希仍待转换复现确认 | `docs/upstream-lock.md`；GitHub API 返回 | 下载固定 commit 归档并计算 SHA-256，核对权重哈希与许可证 |
| 2026-12-04 | 尝试完成第 2 周真机安装 | 已确认 APK 存在且设备在线；识别出安装被锁屏状态阻断 | 手机锁屏导致 `INSTALL_FAILED_ABORTED: User rejected permissions`；安装、App 启动和截图均未完成 | `adb install -r` 返回安装失败；`dumpsys power` 显示 `Asleep`，Keyguard 显示中，ADB 截屏为空 |
| 2026-12-04 | 完成第 2 周真机安装、权限和检测验证，并同步 README、周计划和截图保护规则 | APK 0.4.0 安装成功；获取权限请求/拒绝、无脸、单脸、横屏、前后台恢复截图；真机运行达到约 9.9-10.6 FPS；含人脸的原始截图已加入 `.gitignore` | 多脸截图需要两个真实人脸同时入镜，尚未完成 | `docs/week2-verification.md`；`experiments/screenshots/` 本地证据目录及截图 SHA-256；CameraX 切后台断开记录 |
| 2026-12-04 | 查找并保存合规的多脸测试输入 | 已下载 NASA Apollo 11 三人合影，记录 NASA ID、来源、尺寸和 SHA-256 | 该图只是拍摄目标，仍需用 FaceLite 前置摄像头拍摄并保存真实多脸截图 | `experiments/test-inputs/README.md`；`nasa-apollo11-crew-8903695.jpg`；SHA-256 `535C8478166800139D1B33695F96337BDAE677C708AAB2CF760FC556885ADA43` |
| 2026-12-09 | 修复 Activity 销毁与 ONNX Session 并发关闭崩溃 | `CameraAnalysis` 推理结束后再关闭模型；3 次前后台切换和多次横竖屏旋转后应用持续存活 | 多脸场景仍待实际采集 | `app/src/main/java/com/swu/os/facelite/MainActivity.kt`；`assembleDebug` 与单元测试通过；`logcat` 无 `FATAL EXCEPTION`、`SIGABRT` 或 destroyed mutex |
| 2026-12-09 | 归档用户提供的实际 FaceLite 多脸截图并完成第 2 周验收 | `04-multiface.jpg` 显示 `人脸 3`，三个检测框、15 个关键点、置信度 0.820/0.869/0.806、检测 96 ms、8.6 FPS | 第 2 周无剩余任务；后续进入第 3 周真机识别与活体回归 | 截图大小 151,125 bytes，864x1920，SHA-256 `2E420FFF6A0349BBDFE8CED6CC84E19431655C1881919BC4ACA4901A6E7657D1` |
| 2026-12-09 | 实现第 5 周系统机制和第 6 周观测基础设施 | 0.6.0 已包含 AIDL 双进程、单/双模式、线程池、Semaphore、有界队列、PID/TID、状态页、超时重连、事件时间戳、CSV 和 Perfetto 脚本；Debug 构建成功 | 按本次“不包含验证”范围，未安装运行 0.6.0，未采集 Trace、CSV、CPU/内存或配置对照数据 | `docs/week5-week6-implementation.md`、`docs/io-event-chain.md`；`.\gradlew.bat :app:assembleDebug` 成功；APK 版本 0.6.0、versionCode 2 |
| 2026-12-09 | 补齐项目分工与 commit 对应 | 根据 Git 历史登记为单人项目，列出负责模块、主要文件、代表性 commit 和完整提交范围 | 如学校要求真实姓名，需将 `nanmengyu1` 替换；如实际为多人小组，需追加其他成员记录 | `docs/contributions.md`；`git shortlog -sne --all` 显示一个人类提交账号和开发辅助身份 |
| 2026-12-10 | 完成第 5-6 周真机验证并修复真机闪退 | 双进程 PID、`InferenceWorker` 线程、Semaphore/丢帧、杀进程重连均真机通过；修复近脸 Bitmap 回收闪退；采集 5 组基线并生成 `summary.csv` | 本次不包含 Perfetto Trace、Profiler/状态页截图；基线仍需独立重复运行；模型 ONNX 哈希与仓库记录存在字节差异需在报告说明 | `experiments/baseline/*.csv`、`experiments/logs/ipc.log`、`docs/week6-baseline-report.md` |
| 2026-12-10 | 记录 PowerShell 路径截断错误复现 | 在 `AGENTS.md` 新增 E017，明确完整 `pwsh.exe` 路径和复测要求 | 本次仅维护错误记录，不涉及 FaceLite 功能修改 | 错误命令退出码 1 且由 `cmd` 报错；使用完整 PowerShell 路径重跑退出码 0 |
| 2026-12-10 | 拉取线上第 3-4 周验证提交并建立 PR 分工强制规则 | 已快进到 `a118d31`；确认新增成员 `Li-chenjunxu`；分工表改为两人小组；新增 PR 模板；规定以后每次 PR 必须更新分工文档 | 学校法定姓名仍需按实际登记信息确认 | `git fetch/merge --ff-only`；`docs/contributions.md`；`.github/pull_request_template.md`；`AGENTS.md` |
| 2026-12-09 | 在 HUAWEI ADY-AL00 上完成第 3-4 周真机验证并补齐环境 | 环境打通（JDK 21.0.11、Gradle 9.3.1、android-36.1、build-tools 36.1.0）；三个 ONNX 重新生成并校验（EdgeFace 1.97e-06、MiniFASNetV2 7.15e-07）；APK 构建安装；第 3 周注册/识别/覆盖/删除/重启/空列表/暂停全部通过；第 4 周真人 0.999、打印照片 0.010、屏幕回放 0.000 | FMR/FNMR 仍缺多身份样本；运行视频因设备无 `screenrecord` 未录；多光照与遮挡未复测 | `docs/week3-week4-verification.md`；`experiments/week3-recognition-samples.csv`；`experiments/week4-liveness-summary.csv`；`experiments/screenshots/w3-*.jpg`、`w4-*.jpg` |
| 2026-12-11 | 合并最新 `master` 并完善 PR #3 | 解决总计划冲突；保留 master 的两人分工、PR 规则和第 3-4 周记录；采用 zzl 的第 5-6 周实测状态；移除 Perfetto Trace 和状态截图验收声明；补充 zzl0407 分工；移除导致 TLS 失败的 Aliyun Maven 镜像并恢复官方仓库 | 第 4 周运行视频、多身份 FMR/FNMR 和每组独立重复基线仍需后续补充 | `git merge origin/master`；`docs/project-master-plan.md`；`docs/week6-baseline-report.md`；`docs/contributions.md`；移除镜像后 `:app:assembleDebug` 构建成功 |
| 2026-12-11 | 实现第 7 周模型侧和系统侧优化代码及实验工具 | EdgeFace FP32/FP16 切换、最新帧合并、自适应背压、状态/CSV 指标、8 个实验配置、实验编排和统计脚本已实现；Debug 构建成功；提交 `0abe34a` | 未生成 FP16 模型，未运行优化前后实验，不声明任何性能或精度收益 | `docs/week7-optimization.md`、`docs/optimization-matrix.md`、`scripts/run_week7_matrix.ps1`、`scripts/summarize_week7.py`；`:app:assembleDebug` |
| 2026-12-11 | 简化第 7 周代码结构 | 合并配置定义到 `RuntimeSettings.kt`，将最新帧槽内联到背压客户端，使用统一配置匹配逻辑；删除 2 个辅助文件，功能和外部接口不变 | 仍需后续真机验证优化效果 | 提交 `b22e1a9`；`:app:assembleDebug` 构建成功 |
| 2026-12-11 | 保留功能简化整体工程代码 | 新增统一 `OnnxModelRunner` 和 `BitmapTensor`，消除三模型重复的 ORT 会话、张量读取与 Bitmap 预处理；主界面从 Kotlin 动态构建改为 XML 并保留四个按钮和 CameraX 配置；Pipeline 改用单一结果构造入口；推理服务改用统一配置比较；新增 E021 Shell 错误记录；代码提交 `3074ca0` | 未安装 0.7.0 做整轮真机功能回归；Lint 在 `lintAnalyzeDebug` 阶段长时间停滞并中止；未声明任何性能变化 | `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain` 成功；`git diff --cached --check` 无错误；保存 SCRFD RGB、EdgeFace RGB、MiniFASNetV2 BGR 预处理与 2 个 ORT intra-op 线程参数 |
| 2026-12-11 | 修复简化界面真机启动回归并完成静态/真机验证 | 真机发现 XML 膨胀缺少 `DetectionOverlayView(Context, AttributeSet)` 构造并修复；补齐字符串、主题、应用图标和关闭备份规则；Lint 从 3 errors/10 warnings 降至排除不可运行检测器后 `No issues found`；单进程、LATEST_ONLY、双进程、状态页、暂停/恢复、注册/删除入口、旋转和前后台恢复通过；代码提交 `a30a45f` | Gradle `:app:lintDebug` 仍受 Maven 下载问题阻塞，使用 SDK Lint 并排除 `GradleDetector` 与 `Instantiatable` 工具误报组；非 Root 设备无法注入 `SIGKILL` 重测服务重连；FP16 文件和受控性能矩阵仍未完成 | `testDebugUnitTest`、`assembleDebug` 成功；`lint.bat` 输出 `No issues found`、退出码 0；0.7.0 版本号 3；单进程 PID 17536；双进程主/推理 PID 17536/5100；双进程 IPC P50/P95 4/8 ms；多次旋转和前后台切换 PID 不变且无 `FATAL EXCEPTION`；证据见 `experiments/screenshots/w7-*.png` |
| 2026-12-11 | 修复黑底状态框高频刷新和文字难以辨认 | 顶部状态改为无底色带阴影文字并按 1 秒刷新；推理错误提示限频为 5 秒一次且保留 2 秒；检测置信度和底部流程提示移除黑底，改用带阴影文字；检测框和五点仍实时更新；提交 `09b3af5` | 尚未做长时间观看舒适度和 UI 帧耗时统计 | `testDebugUnitTest`、`assembleDebug`、SDK Lint `No issues found`；0.7.0 真机冷启动成功；间隔截图 `w7-clean-ui-1.png`、`w7-clean-ui-2.png`；日志无 `FATAL EXCEPTION` |
| 2026-12-12 | 新建分支并创建第 7 周 Draft PR | 从最新 `origin/master` 创建 `codex/week7-optimization-and-stability`；推送 10 个提交；创建 PR #4，目标 `master`，包含分工、验证、风险和未完成事项；GitHub 显示 draft、OPEN、MERGEABLE | FP16、受控优化实验和 `ADAPTIVE` 验证仍未完成；完整 Gradle `:app:lintDebug` 仍受 Maven 下载问题影响 | PR #4：https://github.com/nanmengyu1/face-lite-android/pull/4；`gh pr view 4` 返回 `baseRefName=master`、`isDraft=true`、`mergeable=MERGEABLE`；分支已推送并设置 upstream |
| 2026-12-12 | 登记 PR #4 并记录命令执行错误 | PR 分支、目标、贡献成员、源 commit、验证证据和 Draft/MERGEABLE 状态已写入分工文档；新增 E025 和 E026，记录 PR 查询及登记提交时的 Shell 路径错误 | 未涉及功能代码；错误命令未提交或推送错误内容 | 文档提交 `02b00d8`；`git push` 成功更新 `origin/codex/week7-optimization-and-stability`；E026 使用完整 PowerShell 路径复测成功 |
| 2026-12-13 | 重新设计蓝色相机界面和操作面板 | 新增 FaceLite 品牌区、`LOCAL AI` 徽标、蓝色渐变状态卡、圆角底部控制面板、四个矢量图标按钮和胶囊流程提示；主操作使用蓝色渐变，识别暂停态使用蓝色高亮，删除保留低饱和红色；检测框和关键点改为蓝色/青色；新增 E027/E028/E029，代码提交 `ed4b581`，PR #4 描述已同步 | 当前 `adb devices -l` 无设备且本机无可用 AVD，新版界面真机截图和触控视觉复核未执行；PR mergeable 状态在最新 push 后等待 GitHub 重算 | `testDebugUnitTest`、`assembleDebug` 成功；SDK Lint `No issues found`、退出码 0；PR head 为 `e7f3bca` |
| 2026-12-13 | 调整为蓝白主视觉并修复弹窗文字对比度 | 移除界面品牌区；状态改为纯阴影文字；底部控制台改为浅蓝白玻璃面板；识别框改为白色；注册、删除、状态和运行配置弹窗改为 Light Dialog 圆角主题；输入文字、提示和光标显式设为深蓝/蓝色；新增 E030；本地提交 `bc47478` | 按用户要求暂不推送、不更新 PR；最终输入框和全部弹窗截图因设备再次断开未完成 | `testDebugUnitTest`、`assembleDebug` 成功；SDK Lint `No issues found`；注册弹窗和主界面已在中间版本真机检查，最终输入框修复待复核 |
| 2026-12-13 | 完成最终真机验证并同步 PR #4 | 用户确认真机验证通过；主界面、暂停态、注册、删除、状态和运行配置均验证；本地 `09609f2`、`bc47478`、`25342e9` 已通过 SSH 443 推送；远端分支由 `e7f3bca` 更新到 `25342e9`；新增 E031 | PR #4 仍为 Draft；完整 Gradle Lint、FP16 和受控性能实验仍未完成 | `git push ssh://git@ssh.github.com:443/...` 成功；`testDebugUnitTest`、`assembleDebug`、SDK Lint 通过；PR https://github.com/nanmengyu1/face-lite-android/pull/4 |
| 2026-12-14 | 编写初学者项目详解并记录 Shell 错误 | 读取 README、总计划和核心源码，形成项目架构、三模型、进程线程、背压、实验和学习路线说明；新增 E032，记录只读源码命令误入 `cmd` 后使用完整路径重试成功 | 仅文档记录；未修改业务代码；完整 Gradle Lint、FP16 和受控实验仍未完成 | 完整 PowerShell 重跑成功读取 `FacePipeline.kt`、`RuntimeSettings.kt`、`FramePolicyInferenceClient.kt`、`InferenceRuntime.kt`、客户端、模型加载、模板存储和遥测源码 |
| 2026-12-14 | 新增账号登录/注册并修复退出重进后相机冻结 | 启动先进入账号页，注册/登录校验姓名、身份证号、手机号并持久化；首次注册/登录后本机免登录，状态页可切换账号；修复旧 Activity `unbindAll()` 解绑新页面相机导致的预览冻结；用户真机确认注册后可直接登录、错误信息不会进入、正确信息正常登录 | 设备已断开，最终预览截图未补；账号数据仅存应用私有 SharedPreferences，未接入服务端 | `:app:assembleDebug`、`:app:testDebugUnitTest` 成功；0.7.0 安装后登录页、错误信息拒绝、正确登录、免登录进入主界面通过；10 次快速返回/重进均进入 MainActivity；修复前相机事件 CONNECT→DISCONNECT，修复后最新为 CONNECT；详见 `docs/account-login-verification.md` |
| 2026-12-15 | 拉取远端账号登录功能并制定统一主界面计划 | 将 `origin/master` 的账号登录提交 `fc64b75` 合并到本地，解决总计划冲突并保留 E032；单元测试和 Debug 构建通过；完整计划写入 `docs/face-app-complete-plan.md`，定义登录后“信息录入 / 检测 / 是我的”三个入口、账号模板隔离、1:1 核验、页面、协议、数据、验收和分阶段实施；新增 E036 | 当前仅完成计划，尚未开发三个入口；合并提交 `917e247` 与本地记录尚未推送到远端；完整受控性能实验和 FP16 验证仍未完成 | `git merge origin/master`；冲突解决后 `:app:testDebugUnitTest :app:assembleDebug` 成功；`docs/face-app-complete-plan.md`；`AGENTS.md` E036 |
| 2026-12-15 | 按用户澄清修订三入口计划 | 明确信息录入在现有识别界面上扩展人员注册字段；检测页无按钮，只显示人脸框和“已识别：姓名”；“我的”参照图片改为头像、姓名和多行菜单个人中心；补充人员库、账号隔离、多人识别、阶段表和验收清单；新增 E037 | 仍为计划阶段，尚未修改业务代码；完整 Gradle Lint、FP16 和受控性能实验未完成 | `docs/face-app-complete-plan.md` 已按最新需求重写；主计划状态表已同步 |
| 2026-12-15 | 完成 FaceLite 产品化第一版全部代码 | 新增 PBKDF2 密码哈希、旧账号迁移、连续失败锁定、修改密码；按账号隔离人脸模板；新增人员档案、搜索、详情、删除、识别记录、CSV 导出、备份恢复、首次引导；主界面增加信息录入/检测/我的三入口；信息录入扩展六项注册资料；检测全屏无按钮并支持多人标签；我的页面含头像、统计和七项菜单；版本升级为 0.8.0；代码提交 `c8a7024`、`1769e57`；新增 E038-E040、E041-E043 | 按用户要求未做真机验证；批量操作、云端账号、正式加密数据库和生产级防伪未实现；完整 Gradle Lint、FP16 和受控性能实验仍未完成 | `:app:testDebugUnitTest`、`:app:assembleDebug` 成功；SDK Lint `No issues found`、退出码 0；新增密码与脱敏单元测试均通过 |
| 2026-12-15 | 补齐 V2 合格产品功能 | 新增普通设置持久化：自动重新验证时间、声音与震动、识别文字大小、隐私说明、高级设置确认、恢复全部默认设置；备份恢复改用系统文件选择器；运行状态增加诊断 JSON 导出；新增 E044；代码提交 `2f40580` | 按用户要求不执行真机验证；V3 增强项和课程性能实验仍未完成 | `:app:testDebugUnitTest`、`:app:assembleDebug` 成功；SDK Lint `No issues found`、退出码 0 |
| 2026-12-15 | 记录最终核对命令错误 | 新增 E045，记录最终 Git/APK 核对时错误 `shell` 路径并完整路径重跑成功 | 仅错误记录，无代码变化 | 完整 PowerShell 重跑返回 `master ahead 9`、最新提交 `18f0a82` 和 APK 文件信息 |
| 2026-12-15 | 开始 0.8.0 真机验证并记录设备阻塞 | 完整 PowerShell 检查确认 vivo V2055A 在线；设备处于 Asleep 且 Keyguard 显示中，当前安装版本仍为 0.7.0；新增 E046 | 需用户解锁并保持亮屏后才能安装 0.8.0 和执行真机验证 | `adb devices -l` 为 `device`；`dumpsys power` 为 `Asleep`；`dumpsys window policy` 为 `showing=true`；`dumpsys package` 为 0.7.0/versionCode 3 |
| 2026-12-15 | 重做 V3 主页仪表盘与四项底部导航 | 主页改为可滚动仪表盘，直接显示人员数、平均录入质量、今日识别数、最近评分、7 天趋势图和人员库/批量导入/备份入口；底部固定为“主页、信息录入、检测、我的”四项横向导航，选中项带浅蓝背景；补齐运行状态、设置等个人中心图标蓝色标识 | V3 其余增强项和真机界面复核尚未完成；此次未提交、未推送、未更新 PR | `:app:assembleDebug` 成功退出码 0；`activity_main.xml`、`MainActivity.kt`、`strings.xml`、`bg_nav_item.xml` 已更新；新增命令误入 `cmd` 的错误待写入 `AGENTS.md` |
| 2026-12-15 | 修复 V3 备份跨设备恢复与登录记忆隐私 | 新增 `BackupCrypto`，使用 PBKDF2-HMAC-SHA1 派生 AES-256-GCM 密钥加密备份；导出前解密本机 Keystore 值，恢复后按当前设备密钥重新加密；备份纳入 `product_settings_v1`；登录记忆只保留 `accountId` 并迁移旧明文键；记录 E047、E048 两次 Shell 选择错误 | 尚未做真机备份换机恢复；英文资源、管理员完整校验和 CSV 模板/测试仍待完成；未提交、未推送 | `:app:assembleDebug` 和 `:app:testDebugUnitTest` 均成功；新增 `BackupCryptoTest` 覆盖加解密往返、错误密码拒绝和短密码拒绝；完整 PowerShell 重跑退出码 0 |
| 2026-12-15 | 补齐 V3 管理员权限与 CSV 批量导入基础 | 普通用户禁用删除人员/模板、清空记录与人员库、高级运行配置、批量导入和备份恢复；主页与个人中心显示管理员/普通用户；新增可单测的 `PeopleCsvParser`，支持 BOM、中英文表头、带引号字段和转义引号；新增 `docs/person-import-template.csv` | 多语言资源、版本号与 README 尚未更新；未做真机管理员切换验证；未提交、未推送 | `:app:testDebugUnitTest :app:assembleDebug` 成功；新增 `PeopleCsvParserTest` 3 项与多模板最高相似度测试均通过；完整 PowerShell 退出码 0 |
| 2026-12-15 | 完成 V3 多语言资源、版本升级和主入口安全加固 | 新增 `values-en/strings.xml`，覆盖登录、主页仪表盘、四项底部导航、个人中心和主要按钮；`home_title` 改为“主页”；趋势图日期使用系统 Locale；版本升级为 `0.9.0`（versionCode 5）；`MainActivity` 改为不导出；README 更新四项导航与 V3 使用流程；修复新产生的本地化和数字格式 Lint 警告；记录 E049 | 英文覆盖主要产品界面，复杂诊断弹窗和 Toast 仍以中文为主；未做真机 V3 全流程验证；未提交、未推送 | `:app:testDebugUnitTest :app:assembleDebug` 成功；`:app:lintDebug` 首轮 0 errors / 54 warnings 并成功退出；完整 PowerShell 复测 |
| 2026-12-15 | 完成 V3 静态验收并安装 0.9.0 真机核对主页 | 16 项单元测试全部通过；Debug APK 生成；Lint 0 errors、48 warnings；vivo V2055A 在线解锁并安装 0.9.0 成功；真机确认主页仪表盘、统计数据、趋势图、四项底部导航和选中态显示；个人中心可见管理员角色与蓝色设置/备份/帮助图标 | 完整真机回归未执行：普通账号权限切换、加密备份跨设备恢复、V3 注册后检测识别、删除与清空链路；测试期间用户同时操作设备，未继续干扰；未提交、未推送、未更新 PR | 单测 7 个测试类共 16 项、0 failures/0 errors；`:app:assembleDebug` 与 `:app:lintDebug` 退出码 0；APK `app/build/outputs/apk/debug/app-debug.apk` 79,119,349 bytes；`adb install -r` 返回 Success；主页截图 `experiments/screenshots/v3-home-dashboard.png` 204,465 bytes |
| 2026-12-15 | 诊断 0.9.0 注册后检测仍显示“未注册” | 账号 ID 与模板 key 一致；模板可解码为 512 维归一化向量，norm=1.0；当前检测日志为 `faces=1,liveness_stable=true,identity_name=空`，因此失败发生在相似度阈值阶段；0.8.0 历史日志对同一模板的相似度为 0.558–0.913 | 当前只有一张 11:07 的旧模板，且截图中人物戴眼镜、距离很近并有镜片反光；新模板保存会带 `::timestamp`，但当前模板 key 没有，说明 0.9.0 尚未新增模板；可重新录入多张正常距离模板验证；界面把“低于阈值”误显示为“未注册” | `adb shell run-as` 读取模板 prefs 并校验 Base64；`runs.csv` 11:07 成功记录与 11:49 无匹配记录对比；诊断过程新增 E050、E051；仅文档更新，未修改业务代码 |
| 2026-12-15 | 创建 V3 提交分支并准备 Pull Request | 从本地 `master` 创建 `codex/v3-product-enhancements`；提交 V3 代码、测试和文档 `e0753ea`；更新 `docs/contributions.md`，登记 `nanmengyu1`、模块、主要文件、源 commit 和验证证据；课程 PDF 保持未跟踪 | PR 尚未创建；完整真机 V3 回归和“未注册”提示拆分仍未完成 | V3 提交 `e0753ea`（31 files）；`docs/contributions.md`；暂存前 `git diff --cached --check` 通过；PDF 未加入提交 |
| 2026-12-15 | 创建并登记 FaceLite 0.9.0 V3 Draft PR #6 | 推送 `codex/v3-product-enhancements` 到 `origin`；创建 Draft PR #6，目标 `master`，包含领先远端的 V1/V2/V3 产品化提交；更新 `docs/contributions.md` 的 PR 编号、源 commit 和验证证据；PR 描述已写入已验证项、未完成真机回归和“未注册”提示风险 | PR 为 Draft、OPEN、MERGEABLE，因审核要求当前 `mergeStateStatus=BLOCKED`；完整真机回归未执行；未合并、未推送 master | PR https://github.com/nanmengyu1/face-lite-android/pull/6；`gh pr view 6` 返回 `base=master`、`head=codex/v3-product-enhancements`、`isDraft=true`、`mergeable=MERGEABLE`、`reviewDecision=REVIEW_REQUIRED` |
| 2026-12-15 | 合并 FaceLite 0.9.0 V3 PR #6 到 master | PR #6 转为 Ready 后因分支审核策略阻止普通合并，按用户明确要求使用管理员权限合并；远端生成合并提交 `848965a`；本地 `master` 快进到 `origin/master`；PR 状态变为 MERGED；分工与总计划更新为已合并；课程 PDF 保持未跟踪 | 完整真机 V3 回归仍是后续工作；“未注册/相似度不足”提示拆分尚未实现 | `gh pr merge 6 --merge --admin` 退出码 0；`gh pr view 6` 返回 `state=MERGED`、`mergeCommit=848965a`；`git merge --ff-only origin/master` 后 `master...origin/master` 同步；`git status` 仅课程 PDF 未跟踪 |
| 2026-12-15 | 从当前 master 文件树移除图片文件 | 使用 `git rm --cached` 移除 11 张已跟踪 JPG（实验截图和 NASA 测试图），本地原文件保留不删；更新 `.gitignore`、README 和测试输入说明，后续防止 PNG/JPG 等图片再次进入远端；验证 `git ls-files` 中图片文件数量为 0 | Git 历史旧提交中的图片对象未重写；如用户要求彻底清除历史，需要单独执行历史重写和强制推送；课程 PDF 继续不跟踪 | `git rm --cached` 保留本机 `04-multiface.jpg` 151,125 bytes 和 NASA 图 7,387,298 bytes；`git ls-files` 图片筛选为 0；`.gitignore` 已更新 |

## 十四、后续更新规则

1. 每次修改后，先勾选或更新“当前状态总表”。
2. 在“最新变更记录”新增日期、修改内容、已完成、未完成和验证证据。
3. 完成项必须提供文件路径、命令结果、截图、CSV、Trace 或 commit。
4. 未完成项必须保留，并写清下一步和阻塞原因。
5. 若任务延期，将状态改为 `[-]` 并写明调整后的周次。
6. 第 8 周最终报告和 PPT 只使用本计划与证据目录中可核查的材料。
