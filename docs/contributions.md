# 项目分工与贡献记录

更新日期：2026-12-09

## 项目形式

根据当前 Git 历史，项目登记为单人项目。

项目成员使用 Git 账号 `nanmengyu1`。最终 Word、PPT 或学校表格要求填写真实姓名时，应将此账号替换为成员真实姓名，不改变本表负责模块和 commit 对应关系。

## 成员分工

| 成员 | 负责模块 | 主要文件 | 代表性 commit |
|---|---|---|---|
| nanmengyu1 | 项目整体设计与集成；CameraX、检测、识别、活体、双进程 IPC、线程池、Semaphore、状态页、遥测、文档和测试组织 | `app/src/main/java/com/swu/os/facelite/`、`docs/`、`scripts/`、`experiments/` | `3bafc67`、`003a499`、`3317b7a`、`fee7d0d`、`81e59bb`、`55b2416`、`98e3898`、`98a996a`、`8ee6453`、`145ddce`、`4a43885` |

## 模块对应

| 模块 | 主要内容 | 文件 |
|---|---|---|
| 摄像头与 UI | CameraX 预览、权限、旋转/镜像、覆盖层、注册/删除/状态交互 | `MainActivity.kt`、`camera/RgbaBitmapConverter.kt`、`ui/DetectionOverlayView.kt` |
| 检测 | SCRFD 加载、预处理、输出解码、阈值和 NMS | `detection/` |
| 识别 | 五点对齐、EdgeFace 特征、余弦相似度和本地模板 | `alignment/`、`recognition/` |
| 活体 | MiniFASNetV2 推理和多帧稳定 | `liveness/` |
| 流水线与模型资源 | 三模型流水线、阶段耗时、模型资源安全加载 | `pipeline/FacePipeline.kt`、`model/ModelAssetLoader.kt` |
| 进程与线程 | AIDL、独立 `:inference` 进程、本地/远端客户端、有界线程池、Semaphore 和重连 | `ipc/`、`runtime/`、`app/src/main/aidl/` |
| 性能观测 | PID/TID、IPC 时间戳、CSV、Trace 区段和 Perfetto 工具 | `telemetry/`、`scripts/capture_perfetto.ps1`、`scripts/pull_telemetry.ps1` |
| 测试与报告 | 周计划、模型验证、开源来源、数据合规、证据记录和总计划 | `docs/`、`experiments/` |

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
```

若后续确认项目实际为多人小组，应在此文件追加每位成员的真实姓名、具体负责模块、文件和 commit，不能用本记录替代他人的实际贡献。
