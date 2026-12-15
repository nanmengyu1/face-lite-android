# 项目分工与贡献记录

更新日期：2026-12-15

## 项目形式

根据当前 Git 历史，项目登记为三人小组。

| Git/GitHub 身份 | 当前记录 |
|---|---|
| `nanmengyu1` | 项目负责人，负责整体设计、核心 Android 与系统机制实现 |
| `Li-chenjunxu` | 参与第 3-4 周真机识别、活体验证、设备 UI 工具和测试数据整理 |
| `zzl0407` | 参与第 5-6 周双进程、线程与背压真机验证，以及功能/性能基线采集和分析 |

最终 Word、PPT 或学校表格如要求法定姓名，应以学校登记信息替换 Git 显示名，但不得改变实际负责模块和 commit 归属。

## 成员分工

| 成员 | 负责模块 | 主要文件 | 代表性 commit |
|---|---|---|---|
| nanmengyu1 | 项目整体设计与集成；CameraX、检测、识别、活体、双进程 IPC、线程池、Semaphore、状态页、遥测、文档、测试组织，第 7 周优化，界面稳定化，以及 0.8.0 V1+V2、0.9.0 V3 账号安全、人员库、识别记录、加密备份、管理员权限、多模板、趋势仪表盘、批量导入和中英文界面实现 | `app/src/main/java/com/swu/os/facelite/`、`app/src/main/res/`、`docs/`、`scripts/`、`experiments/` | `3bafc67`、`003a499`、`3317b7a`、`fee7d0d`、`81e59bb`、`55b2416`、`98e3898`、`98a996a`、`8ee6453`、`145ddce`、`4a43885`、`11f2ef6`、`0abe34a`、`b22e1a9`、`3074ca0`、`a30a45f`、`09b3af5`、`ed4b581`、`bc47478`、`c8a7024`、`1769e57`、`2f40580`、`e0753ea` |
| Li-chenjunxu | 第 3-4 周真机识别与活体验收；设备界面自动化、状态 OCR、测试 CSV 和设备截图整理 | `docs/week3-week4-verification.md`、`tools/device/`、`experiments/week3-recognition-samples.csv`、`experiments/week4-liveness-summary.csv`、`experiments/screenshots/` | `a118d31` |
| zzl0407 | 第 5-6 周真机双进程和异常重连验证；线程/队列配置；基线采集、汇总脚本和基线报告 | `app/src/main/java/com/swu/os/facelite/liveness/LivenessDetector.kt`、`docs/week6-baseline-report.md`、`experiments/baseline/`、`experiments/logs/ipc.log`、`tools/make_summary.py`、`tools/summary.py` | `c2b4896`、`ff2fbf3`、`1fafb0f` |

## Pull Request 记录

| PR | 分支与目标 | 贡献成员 | 负责模块 | 主要文件 | 源 commit | 验证证据 | 状态 |
|---|---|---|---|---|---|---|---|
| #4 | `codex/week7-optimization-and-stability` → `master` | `nanmengyu1` | 第 7 周模型/背压优化、实验工具、模型基础设施、XML UI、状态稳定化、蓝白无品牌界面、弹窗对比度修复、静态检查和真机回归 | `app/src/main/java/com/swu/os/facelite/`、`app/src/main/res/`、`scripts/`、`docs/` | `0abe34a`、`b22e1a9`、`3074ca0`、`a30a45f`、`09b3af5`、`ed4b581`、`bc47478` | 单元测试、Debug 构建、SDK Lint；用户确认最终主界面和全部弹窗真机验证通过 | Draft、OPEN、MERGEABLE |
| [#6](https://github.com/nanmengyu1/face-lite-android/pull/6) | `codex/v3-product-enhancements` → `master` | `nanmengyu1` | V1/V2/V3 产品化汇总：四项底部导航、主页仪表盘、人员库、多模板匹配、录入质量评分、7 天趋势、管理员权限、CSV 批量导入、本地加密存储、跨设备密码加密备份、中英文主要界面、主入口安全加固 | `app/src/main/java/com/swu/os/facelite/`、`app/src/main/res/`、`app/src/test/`、`docs/`、`README.md`、`AGENTS.md` | `917e247`、`c8a7024`、`1769e57`、`2f40580`、`e0753ea`、`2e2feb1`、`709d51e` | 16 项单元测试通过；`:app:assembleDebug` 成功；`:app:lintDebug` 0 errors / 48 warnings；vivo V2055A 安装 0.9.0 并核对主页仪表盘截图 | Merged（`848965a`） |

## 模块对应

| 模块 | 负责人 | 主要内容 | 文件 |
|---|---|---|---|
| 摄像头与 UI | nanmengyu1 | CameraX 预览、权限、旋转/镜像、覆盖层、注册/删除/状态交互 | `MainActivity.kt`、`camera/RgbaBitmapConverter.kt`、`ui/DetectionOverlayView.kt` |
| 检测 | nanmengyu1 | SCRFD 加载、预处理、输出解码、阈值和 NMS | `detection/` |
| 识别 | nanmengyu1 | 五点对齐、EdgeFace 特征、余弦相似度和本地模板 | `alignment/`、`recognition/` |
| 活体 | nanmengyu1 | MiniFASNetV2 推理和多帧稳定 | `liveness/` |
| 流水线与模型资源 | nanmengyu1 | 三模型流水线、阶段耗时、统一 ONNX 会话与张量转换、模型资源安全加载 | `pipeline/FacePipeline.kt`、`model/` |
| 进程与线程 | nanmengyu1 | AIDL、独立 `:inference` 进程、本地/远端客户端、有界线程池、Semaphore 和重连 | `ipc/`、`runtime/`、`app/src/main/aidl/` |
| 性能观测 | nanmengyu1 | PID/TID、IPC 时间戳、CSV、Trace 区段和 Perfetto 工具 | `telemetry/`、`scripts/capture_perfetto.ps1`、`scripts/pull_telemetry.ps1` |
| 第 3-4 周真机验收 | Li-chenjunxu | 注册、识别、删除、重启恢复、真人/打印/屏幕攻击验证和数据整理 | `docs/week3-week4-verification.md`、`tools/device/`、`experiments/` |
| 第 5-6 周真机验证与基线 | zzl0407 | 双进程/IPC、线程与背压运行、进程重启、五组基线采集和报告 | `experiments/baseline/`、`experiments/logs/ipc.log`、`docs/week6-baseline-report.md`、`tools/make_summary.py`、`tools/summary.py` |
| 第 7 周模型与系统优化 | nanmengyu1 | EdgeFace FP32/FP16 变体、最新帧合并、自适应背压、实验矩阵和统计工具 | `runtime/`、`ipc/`、`pipeline/`、`telemetry/`、`tools/model-conversion/`、`scripts/run_week7_matrix.ps1`、`scripts/summarize_week7.py`、`docs/week7-optimization.md` |
| 测试与报告 | nanmengyu1 | 周计划、模型验证、开源来源、数据合规、证据记录和总计划 | `docs/`、`experiments/` |
| 账号登录/注册与相机生命周期修复 | zzl0407 | 姓名/身份证号/手机号注册、登录校验、本机免登录与切换账号；修复快速退出重进时相机被全局解绑 | `LoginActivity.kt`、`account/AccountStore.kt`、`MainActivity.kt`、`activity_login.xml`、`AndroidManifest.xml`、`strings.xml` |
| 0.8.0 产品化第一版 | nanmengyu1 | PBKDF2 密码、登录失败锁定、修改密码、账号隔离模板、人员资料库、多人识别标签、无按钮检测页、识别记录及 CSV 导出、备份恢复、设置、帮助、首次引导和“我的”个人中心 | `account/`、`person/`、`history/`、`pipeline/FacePipeline.kt`、`MainActivity.kt`、`activity_main.xml`、`activity_login.xml` |
| 0.9.0 V3 增强版本 | nanmengyu1 | 主页仪表盘、横向四项底部导航、3 张模板匹配、录入质量、7 天趋势、管理员权限、CSV 批量导入、AES-GCM 本地存储、密码加密备份、中英文主要界面 | `MainActivity.kt`、`activity_main.xml`、`pipeline/FacePipeline.kt`、`recognition/EmbeddingStore.kt`、`recognition/IdentityMatcher.kt`、`person/PeopleCsvParser.kt`、`account/ProductBackupManager.kt`、`security/BackupCrypto.kt`、`security/LocalCrypto.kt`、`ui/RecognitionTrendView.kt`、`res/values-en/strings.xml`、`docs/person-import-template.csv` |

账号登录/注册与相机生命周期修复：

- 贡献成员：zzl0407
- 源 commit：`0ba5ef4`
- 验证证据：`:app:assembleDebug` 与 `:app:testDebugUnitTest` 通过；0.7.0 真机登录页、首次注册持久化、注册后直接登录、错误信息被拒绝且不进入主界面、正确信息登录、免登录进入主界面均通过；10 次快速返回/重进均进入 MainActivity；修复前相机事件为 CONNECT 后立即 DISCONNECT，修复后最新事件为 CONNECT；详见 `docs/account-login-verification.md`。

## 开发辅助身份说明

Git 历史中的 `Codex Workspace <codex@local.invalid>` 是开发辅助环境身份，不计入小组成员。其提交：

```text
143cd8c chore: initialize Android face lab and week 1 plan
33662f8 feat: add CameraX front preview and SCRFD detection
3cfa0a7 docs: record SCRFD model and week 2 verification evidence
```

上述提交纳入项目成员的工程设计、集成和验收责任范围。

## 完整提交范围

```text
143cd8c chore: initialize Android face lab and week 1 plan
33662f8 feat: add CameraX front preview and SCRFD detection
3cfa0a7 docs: record SCRFD model and week 2 verification evidence
3bafc67 feat: add EdgeFace alignment and local face templates
003a499 feat: add liveness and complete three-model pipeline
3317b7a docs: add project plan and refresh README
fee7d0d docs: record connected test device environment
81e59bb build: pin upstream model sources
55b2416 docs: record locked-device install blocker
98e3898 test: record week 2 device verification
98a996a test: add NASA multi-face test input
8ee6453 fix: serialize ONNX shutdown with camera analysis
145ddce test: complete week 2 multi-face verification
4a43885 feat: implement dual-process inference and telemetry
11f2ef6 docs: record project contributions
a118d31 test: verify week 3 and week 4 on real device (#2)
c2b4896 verify weeks 5-6 on device and record baselines
ff2fbf3 docs: mark week 5-6 screenshot evidence complete
1fafb0f docs: record remaining week 5-6 issues
0abe34a feat: add week 7 optimization profiles and tools
b22e1a9 refactor: simplify week 7 policy configuration
3074ca0 refactor: share model and layout infrastructure
a30a45f fix: make simplified interface device-safe
09b3af5 fix: stabilize camera status rendering
ed4b581 feat: redesign FaceLite camera interface
bc47478 feat: refine blue-white camera interface
c8a7024 feat: productize FaceLite with three-tab workspace
1769e57 feat: add personnel search
2f40580 feat: complete V2 product settings and diagnostics
e0753ea feat: complete V3 product enhancements and dashboard
2e2feb1 docs: register V3 PR contributions
709d51e docs: register V3 pull request #6
848965a Merge pull request #6 from nanmengyu1/codex/v3-product-enhancements
```

提交 `c8a7024`、`1769e57`、`2f40580` 完成 0.8.0 V1+V2 产品化；构建、单元测试和 SDK Lint 通过，按用户要求未执行真机验证。

后续每次创建或更新 PR，都必须同步更新本文件，写明本次贡献成员、负责模块、文件、源 commit 和验证证据。
