# 项目工作规范与错误记录

本文件适用于 `D:\31096\Android-SDK\train\face` 及其子目录。

## 每次任务开始前的必读检查

1. 先阅读本文件，再读取用户当前任务涉及的 README、实验指导书和现有代码。
2. 明确用户的最终交付物、文件格式、目录和“不要求完成”的范围。
3. 先检查当前目录、目标文件是否存在以及 Git 状态，避免覆盖用户已有修改。
4. 当前环境是 Windows，默认使用 PowerShell；不要调用 Bash 或依赖 WSL。
5. 涉及 GitHub 调研时，先确认仓库全名、默认分支和许可证，再读取 README、目录树或源码。
6. 执行命令后必须检查退出码、错误信息和实际生成的文件，不能只依据命令“已启动”判断成功。
7. 完成后验证交付物；如果任务只要求方案或文本，不要擅自生成额外的工程、封面、图片或报告文件。

## 命令调用前置检查（强制执行）

每次调用本地命令前，必须先重新阅读本节，不能凭记忆填写执行器参数。

1. `shell` 必须严格使用以下完整路径，不得截断、替换或追加字符：

```text
C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1119-907-0_26.1119.907.0_x64__3k8sg7r9htsxt\dependencies\native\powershell\pwsh.exe
```

2. 命令必须使用 PowerShell 语法，禁止指定 Bash、WSL、`cmd.exe` 或其他 Shell。
3. 调用后先检查是否出现 WSL、`cmd` 风格语法错误或不存在的 PowerShell 命令。
4. 一旦 Shell 错误发生，立即停止该步骤，记录错误，再用完整路径重跑。
5. 不得根据错误 Shell 的输出判断文件、Git、设备或构建状态。

## 计划书与任务状态维护

1. 每次任务开始前读取 `docs/project-master-plan.md`，以其中的状态总表和最新变更记录作为当前基线。
2. 每次修改代码、实验数据、配置或文档后，必须同步更新 `docs/project-master-plan.md` 的“当前状态总表”和“最新变更记录”。
3. 明确写出本次完成了什么、未完成什么、阻塞原因、下一步和验证证据；不得只写“已完成”。
4. 只有经过代码检查、构建、测试、真机运行或文件核验的任务才能标记完成。
5. 未完成任务必须保留在总计划中，不得因进入后续周次而删除。

## PR 与分工文档

1. 每次创建或更新 Pull Request 时，必须同步修改 `docs/contributions.md`。
2. 分工记录必须写明本次 PR 涉及的人员、负责模块、主要文件、源 commit 和验证证据。
3. 多人 PR 必须逐人记录，不得把其他成员的工作归到单一成员名下。
4. 不得删除或覆盖其他成员已有的贡献记录；新 PR 只追加新记录或更新对应成员记录。
5. PR 创建前必须按照 `.github/pull_request_template.md` 检查分工文档是否已更新。
6. 如果 PR 没有代码改动，也要记录文档、数据、测试或流程改动及对应文件。
7. 分工文档或 PR 模板未更新时，不得将 PR 标记为可合并。

## 本次任务中已经发生的错误

### E001 在 Windows 上错误使用 Bash

**表现**

- 执行命令时指定了 `bash`，出现 WSL 未安装或乱码错误。
- 典型信息包含：`Windows Subsystem for Linux has no installed distributions`。
- 2026-12-02 创建本文件后的验证命令中再次发生一次，已立即改用 PowerShell 重试。
- 2026-12-02 Android 工程任务中又因批量调用默认参数误用了数次 Bash；规则升级为每条本地命令都显式使用 PowerShell。

**原因**

- 当前主机使用 Windows PowerShell，未安装可用的 WSL/Bash。

**正确做法**

- 所有本地命令优先使用 PowerShell。
- 使用绝对路径或经过检查的相对路径。
- 不要因为某条命令在 Linux 示例中存在，就假定当前 Windows 环境也能直接运行。

### E002 PowerShell 中直接连接 `foreach` 与管道

**错误写法**

```powershell
foreach ($repo in $repos) {
    Get-Something $repo
} | Format-List
```

**表现**

- 出现 `An empty pipe element is not allowed` 或其他语法错误。

**正确做法**

```powershell
$items = @()
foreach ($repo in $repos) {
    $items += Get-Something $repo
}
$items | Format-List
```

### E003 PowerShell 字符串中的变量边界不明确

**错误写法**

```powershell
"ERROR $repo: $($_.Exception.Message)"
```

**表现**

- 出现 `Variable reference is not valid`。

**正确做法**

```powershell
"ERROR ${repo}: $($_.Exception.Message)"
```

### E004 请求了不存在的 GitHub 仓库或错误分支

**表现**

- GitHub API 返回 `404 Not Found`。

**原因**

- 仓库名称拼写错误、仓库不存在，或默认分支不是请求中假定的分支。

**正确做法**

- 先读取仓库元数据和 `default_branch`，再从该分支读取目录树或文件。
- 在不确认仓库存在时，不要继续写大量依赖该仓库的命令。

### E005 使用未认证的 GitHub 代码搜索接口

**表现**

- GitHub 返回 `401 Unauthorized`。

**正确做法**

- 未登录时使用仓库搜索、仓库信息和 Git tree API。
- 不要依赖需要认证的全局代码搜索；优先克隆小仓库后使用 `rg`。

### E006 外部搜索请求超时

**表现**

- 请求长时间无响应，最终出现连接超时。

**正确做法**

- 使用明确的超时时间。
- 更换数据源或直接读取官方仓库。
- 外部资料不可得时说明限制，不编造结果。

### E007 对用户要求进行了不必要的扩展

**表现**

- 用户只要求简单题目与解答，却生成了封面、公式图片、代码块和过度排版的文档。

**原因**

- 关注了“把文档做得完整”，忽略了用户明确要求的最小交付范围。

**正确做法**

- 用户明确说“不要封面、图片、代码”时，严格删除这些元素。
- 内容、格式和页面数量以当前任务要求为准。
- 完成后再按用户原话逐项检查是否出现多余内容。

### E008 对路径和目录位置的假设不充分

**表现**

- 曾在 Linux 场景中把 `test3`、`/test3` 和共享目录中的 `test3` 混为同一路径。

**正确做法**

- 以绝对路径确认目录位置。
- 区分 `/test3`、`~/test3` 和 `/mnt/.../test3`。
- 不明确时先输出并检查 `pwd` 或当前目录，再创建文件。

### E009 AGP 9 重复应用 Kotlin Android 插件

**表现**

- Gradle 报错：`Cannot add extension with name 'kotlin'`。

**原因**

- Android Gradle Plugin 9 已内置 Kotlin 支持，又额外应用了 `org.jetbrains.kotlin.android`。

**正确做法**

- 使用 AGP 9 时只应用 `com.android.application`。
- 不要同时声明独立的 Kotlin Android 插件。

### E010 误判 ONNX Runtime Java API 返回值

**表现**

- Kotlin 编译报 `outputs[index].get()` 无法解析。

**原因**

- `OrtSession.Result.get(int)` 已返回 `OnnxValue`，不需要再调用一次 `.get()`。

**正确做法**

- 使用 `outputs[index] as OnnxTensor`。
- Java/Kotlin API 不明确时，使用 `javap` 检查 Gradle 实际下载的类，而不是猜测。

### E011 根据常见 ImageNet 习惯猜测模型预处理

**表现**

- MiniFASNetV2 真人、打印照片和屏幕回放样例全部被判成同一类别。

**原因**

- 默认使用了 `[0,1]` 像素缩放，但官方 `ToTensor` 实际保留 `[0,255]`。

**正确做法**

- 逐文件核对上游 `ToTensor`、归一化参数和通道顺序。
- 转换后必须用官方真人、攻击样例分别验证输出方向。

### E012 混用 Pillow 与 Canvas 的仿射矩阵方向

**表现**

- 对齐后的人脸几乎全黑，识别相似度失去意义。

**原因**

- Android `Canvas.drawBitmap` 使用从原图到目标图的正向矩阵。
- Pillow `Image.transform(AFFINE)` 接收目标坐标到原坐标的逆矩阵。

**正确做法**

- 两套平台分别记录矩阵方向。
- 对齐实现完成后必须保存图片并目视检查，不能只看输出形状。

## GitHub 开源代码使用规则

1. 优先使用官方模型仓库和官方示例，其次使用许可证清晰、近期仍可构建的社区工程。
2. 记录仓库地址、默认分支、许可证、模型来源和具体复用文件。
3. 开源代码只作为基础，不直接声称整套工程为原创；最终报告需列明修改点和原创贡献。
4. 不提交来源不明、禁止再分发或不适合课程使用的模型权重。
5. 集成前先核对模型输入尺寸、预处理、输出解码、算子支持和运行时版本。
6. 官方仓库之间通常不能直接拼接；优先选择一个可运行骨架，再按模块替换和验证。

## 命令执行自检

每个命令执行后按以下顺序检查：

1. 是否使用了当前平台支持的 Shell。
2. 是否有语法错误、`404`、`401` 或超时。
3. 退出码是否为 0。
4. 目标文件是否真实存在，大小和时间是否正确。
5. 输出是否符合用户要求，没有包含被明确排除的元素。

## 记录更新规则

- 新错误发生时，在本文件末尾追加一条记录。
- 每条记录包含：现象、原因、正确做法、预防检查。
- 修复后保留原始错误，不删除历史，以便后续任务复用。

### E013 并行执行时再次退回 Bash

**现象**

- 显式指定 PowerShell 的多条并行读取命令仍被交给 Bash，出现 WSL 未安装、乱码报错和退出码 1。
- 串行 PowerShell 读取同一批文件成功，证明项目文件和命令语法本身没有错误。

**原因**

- 当前执行器在并行命令分派时未能保持 PowerShell 选择，触发了已经记录的 E001 环境问题。

**正确做法**

- 涉及本地文件检查时优先逐条调用 PowerShell。
- 如果必须并行，先确认每个任务实际使用的 Shell 和退出码；出现 WSL 信息时立即改为串行 PowerShell 重试。

**预防检查**

- 每次执行先核对输出中是否出现 `Windows Subsystem for Linux`。
- 不把并行批次的空结果或退出码 1 当作项目文件不存在。

### E014 锁屏状态下安装真机 APK 被拒绝

**现象**

- `adb install -r` 返回 `INSTALL_FAILED_ABORTED: User rejected permissions`。
- 设备仍显示为 `device`，但电源状态为 `Asleep`、Keyguard 正在显示，ADB 截屏为全黑或空文件。

**原因**

- 手机处于锁屏/息屏状态，厂商 USB 安装确认或身份验证没有由用户完成。

**正确做法**

- 请用户先解锁手机并保持亮屏。
- 重新执行 `adb devices -l`，确认状态仍为 `device`。
- 在手机或投屏窗口中完成厂商安装确认后重新执行 `adb install -r`。
- 不得绕过锁屏、身份验证或系统安全确认。

**预防检查**

- 安装 APK 前检查 `dumpsys power` 的 `mWakefulness` 和 `dumpsys window policy` 的 Keyguard 状态。
- 截屏为空时先判断是否锁屏，不要把空截图当作 App 运行结果。

### E015 复制命令时截断 PowerShell 可执行文件路径

**现象**

- `shell` 路径末尾缺少 `dependencies\native\powershell\pwsh.exe`，命令被 `cmd` 执行。
- 输出出现 `'$变量' 不是内部或外部命令` 或 `Select-String` 不存在。

**原因**

- 手工复制完整 PowerShell 路径时多次截断，导致执行器改用错误 Shell。

**正确做法**

- 使用 `C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1119-907-0_26.1119.907.0_x64__3k8sg7r9htsxt\dependencies\native\powershell\pwsh.exe`。
- 执行前确认命令没有落入 `cmd`，失败后不要根据错误输出判断设备或文件状态。

**预防检查**

- 路径必须包含 `\native\powershell\pwsh.exe`。
- 出现 `cmd` 风格错误时立即停止，使用完整 PowerShell 路径重试。

### E016 Activity 销毁与 ONNX Session 关闭竞态

**现象**

- FaceLite 在真机运行中偶发崩溃，系统提示“FaceLite 运行异常”。
- tombstone 显示 `CameraAnalysis` 线程触发 `SIGABRT`，原因为 `FORTIFY: pthread_mutex_lock called on a destroyed mutex`。
- 崩溃栈位于 `libonnxruntime.so` 和 `ScrfdDetector.detect`。

**原因**

- `MainActivity.onDestroy()` 在主线程直接关闭 FacePipeline 和 ONNX Session。
- 此时 `CameraAnalysis` 线程仍可能处于 `OrtSession.run` 内，造成 Session 销毁与推理并发访问。

**正确做法**

- Activity 销毁时先清除 ImageAnalysis analyzer 并解绑 CameraX。
- 将模型关闭任务投递到执行推理的同一单线程 Executor，保证当前推理结束后再关闭 Session。
- 关闭任务入队后再调用 `ExecutorService.shutdown()`，不要在推理可能运行时直接 `shutdownNow()` 并关闭 Session。
- 使用 `destroyed` 标志阻止销毁后的 UI 更新和新的帧处理。

**预防检查**

- 每次修改模型生命周期或 Activity 重建逻辑后，执行多次前后台切换和横竖屏旋转。
- 检查 `logcat` 中无 `FATAL EXCEPTION`、`SIGABRT` 或 `destroyed mutex`，并确认应用 PID 未变化。

### E017 PowerShell 可执行文件路径再次被截断

**现象**

- 2026-12-10 的只读仓库核对任务中，`shell` 路径末尾被意外写成无效的 `_3g?`。
- 命令退回 `cmd` 执行，输出中文乱码和“`$repo` 不是内部或外部命令”，退出码为 1。

**原因**

- 手工填写完整 PowerShell 路径时再次截断，重复了 E015 的环境问题。

**正确做法**

- 使用 `C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1119-907-0_26.1119.907.0_x64__3k8sg7r9htsxt\dependencies\native\powershell\pwsh.exe`。
- 立即检查退出码和输出特征，确认落入 `cmd` 后改用完整路径重跑。

**预防检查**

- 每次调用前核对路径以 `\dependencies\native\powershell\pwsh.exe` 结尾。
- 不根据失败命令的输出判断仓库、文件或网络状态。

### E018 合并 PR 分支时误用 Bash

**现象**

- 2026-12-11 在检查 `settings.gradle.kts` 时误把执行器指定为 Bash。
- 系统再次输出 WSL 未安装并返回退出码 1，未执行任何文件读取或修改。

**原因**

- 调用参数填写错误，重复了 E001、E013 和 E017 所记录的环境问题。

**正确做法**

- 每条本地命令显式使用 PowerShell。
- 发现 WSL 输出时立即停止并用 PowerShell 重跑。

**预防检查**

- 调用前确认 `shell` 为 PowerShell。
- 不把误 Shell 的命令结果用于判断仓库状态。

### E019 Aliyun Maven 镜像导致 Gradle TLS 握手失败

**现象**

- `zzl` 分支加入 Aliyun Maven 镜像后，`compileDebugAidl` 在下载 `lifecycle-runtime-android:2.9.0` 时失败。
- 错误为 `Remote host terminated the handshake`，构建等待约 6 分钟后失败。

**原因**

- 当前网络环境无法正常完成该镜像的 TLS 握手。

**正确做法**

- 移除不必要的 Aliyun 镜像，恢复项目原有 `google()`、`mavenCentral()` 和 `gradlePluginPortal()`。
- 如需镜像，应通过用户级 Gradle 配置处理，不把特定网络环境写入仓库。

**预防检查**

- PR 不应包含与本机网络环境绑定的仓库地址。
- 合并后至少执行一次 `:app:assembleDebug` 构建检查。

### E020 第七周实现任务再次误用 Bash

**现象**

- 2026-12-11 检查 `TelemetryCsvWriter.kt` 和实验文档时，执行器被错误指定为 Bash。
- 命令未读取任何文件，直接输出 WSL 未安装并返回退出码 1。

**原因**

- 调用参数填写错误，再次重复 E001/E013/E017/E018 的 Shell 选择问题。

**正确做法**

- 所有本地命令显式使用 PowerShell。
- 出现 WSL 错误后立即更换为完整 `pwsh.exe` 路径重跑。

**预防检查**

- 执行前检查 `shell` 字段是否为 PowerShell。
- 任何 WSL 输出都不得作为仓库检查结果。

### E021 代码简化任务中误用 Bash

**现象**

- 2026-12-11 检查 `MainActivity.kt` 时，执行器再次被错误指定为 Bash。
- 命令只输出 WSL 未安装信息并返回退出码 1，没有读取或修改项目文件。

**原因**

- 调用参数填写错误，重复了 E001、E013、E017、E018 和 E020 的 Shell 选择问题。

**正确做法**

- 所有本地命令显式使用完整 PowerShell 路径。
- 出现 WSL 或 `cmd` 风格错误时立即停止，并用完整 `pwsh.exe` 路径重跑。

**预防检查**

- 调用前再次核对 `shell` 字段以 `\dependencies\native\powershell\pwsh.exe` 结尾。
- 不根据误 Shell 命令的输出判断任何代码或仓库状态。

### E022 本轮多次写入无效 PowerShell 路径

**现象**

- 2026-12-11 的 Lint、真机和文档命令中，多次把 `shell` 字段末尾误写成 `@...` 或其他无效后缀。
- 命令落入 `cmd`，出现 `Select-String`、`Get-ChildItem` 或 `Start-Sleep` 不存在等错误。
- 所有失败命令均未执行项目文件修改；涉及设备时只完成了命令拆分前的部分点击。

**原因**

- 手工重复输入完整 `pwsh.exe` 路径时多次发生截断或替换，重复触发 E015、E017 和 E021。

**正确做法**

- 把完整路径作为固定字符串整段复制，不在末尾手工追加字符。
- 每次设备、Lint 和文档命令执行前核对路径。

**预防检查**

- `shell` 必须严格等于 `C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1119-907-0_26.1119.907.0_x64__3k8sg7r9htsxt\dependencies\native\powershell\pwsh.exe`。
- 出现 `cmd` 风格错误时立即停止，不根据输出判断设备或文件状态。

### E023 真机安装命令误用 Bash

**现象**

- 2026-12-11 首次执行 0.7.0 `adb install -r` 时把 `shell` 设为 Bash。
- 输出 WSL 未安装错误并返回退出码 1，安装没有执行。

**原因**

- 调用参数选择错误，重复了 E001 和 E013。

**正确做法**

- ADB 安装、启动、截图和日志命令全部使用完整 PowerShell 路径。
- WSL 错误出现后立即重跑，不把安装失败归因于 APK 或设备。

**预防检查**

- 每次 ADB 命令前确认 `shell` 为完整 PowerShell 路径。
- 安装结果以 `adb install` 的 `Success` 和退出码 0 为准。

### E024 同一任务连续发生命令执行器路径错误

**现象**

- 2026-12-11 在 E022 和 E023 之后，Lint、真机截图、前后台和证据整理命令仍多次出现无效 `shell` 路径。
- 部分命令落入 `cmd`，部分命令被错误拆分后只执行了第一步。
- 没有已提交代码被错误命令修改，但重复重试浪费了时间并增加了设备状态判断风险。

**原因**

- 仅依赖记忆手工填写长路径，没有在每次命令调用前重新阅读固定规则。

**正确做法**

- 强制执行“命令调用前置检查”：每次调用前重新阅读并核对完整 `pwsh.exe` 路径。
- 批量任务拆成短命令，每一步检查退出码后再继续。
- 用户要求记录错误时，不删除旧记录，追加本次错误并同步更新总计划。

**预防检查**

- 看到 `WSL`、`cmd` 风格中文报错、`命令不是内部或外部命令` 或 `Select-String` 不存在时，立即判定为 Shell 调用错误。
- 只有完整 PowerShell 路径、退出码 0 和预期输出同时满足，才进入下一步。

### E025 PR 查询命令再次写错 PowerShell 路径

**现象**

- 2026-12-12 创建 PR 前查询已有 PR 时，`shell` 路径末尾再次被替换成无效后缀。
- 命令仍返回了 PR 列表，但不能据此认为符合 PowerShell 强制规范。

**原因**

- 未严格执行“命令调用前置检查”，再次凭记忆填写长路径。

**正确做法**

- 所有 GitHub、Git、ADB、Gradle 和文档命令都先从规范中复制完整 `pwsh.exe` 路径。
- 查询结果即使看似正常，只要 Shell 参数不符合规范，也必须记录并通过完整路径复核。

**预防检查**

- 每条命令调用前重新阅读“命令调用前置检查（强制执行）”。
- PR 创建后再使用完整路径执行 `gh pr view` 核对编号、目标分支、draft 和合并状态。

### E026 PR 登记提交命令被错误 Shell 拆分

**现象**

- 2026-12-12 提交 PR 分工记录时，`shell` 路径再次无效，命令被 `cmd` 解析。
- `git add` 把分号包含进文件路径，报错 `pathspec 'docs/contributions.md;' did not match any files`。
- 本次没有提交或推送错误内容。

**原因**

- 未执行命令前置检查，并在同一命令中串联多个 PowerShell 语句。

**正确做法**

- 严格复制完整 `pwsh.exe` 路径。
- Git 暂存、提交和推送可以分步执行，出现错误时不得继续后续步骤。

**预防检查**

- 使用 `cmd` 风格报错和分号路径错误作为立即停止信号。
- 提交前检查 `git diff --cached`，推送后检查提交 hash 和远端 upstream。

### E027 蓝色界面提交时再次写错 PowerShell 路径

**现象**

- 2026-12-13 提交蓝色界面改造时，`shell` 路径被替换成无效内容，`git add` 命令被错误拆分。
- Git 报错 `fatal: bad revision 'git'`，没有暂存或提交任何文件。

**原因**

- 再次未在命令调用前重新阅读并复制固定 PowerShell 路径。

**正确做法**

- UI、构建、Git 和 PR 命令同样适用强制前置检查。
- 提交失败后先用完整路径核对 `git status`，再重新暂存和提交。

**预防检查**

- 任何出现 `bad revision`、分号路径或 `cmd` 风格输出的命令都立即终止。
- 提交前必须看到预期文件列表和 `git diff --cached --check` 成功。

### E028 PowerShell 将 PR 正文误解析为参数

**现象**

- 2026-12-13 追加 PR 描述时，包含 `-` 开头的 Markdown 列表被 PowerShell 拆成独立参数。
- `gh pr edit` 报错 `unknown shorthand flag`，PR 没有被修改。

**原因**

- 多行字符串直接作为位置参数传递，未通过标准输入或显式引号保护。

**正确做法**

- 多行 Markdown 正文通过 `--body-file -` 标准输入传递。
- 执行后检查 `gh pr view`，确认正文和 head commit 已更新。

**预防检查**

- 含 Markdown 列表、反引号、括号或空格的 PR 正文不得作为裸位置参数传递。
- 优先使用 PowerShell 变量加管道输入，避免参数拆分。

### E029 最终 PR 核对命令误入 `cmd`

**现象**

- 2026-12-13 核对 PR head、Git 状态和设备时，`shell` 路径再次无效。
- 命令被错误串联，`git status --short` 被当成 `gh pr view` 参数，输出 `unknown flag: --short`。
- 未修改仓库、PR 或设备状态。

**原因**

- 在同一轮已连续记录 E027/E028 后仍未停止并重新阅读强制检查。

**正确做法**

- 核对阶段也逐条调用命令，不再把 `gh`、`git`、`adb` 串联在同一命令中。
- 完整路径重跑后分别核对 PR 和 Git 状态。

**预防检查**

- 同一任务第二次出现 Shell 错误后，必须把所有多语句命令拆开。
- 只接受 PowerShell 原生命令输出；`unknown flag`、`bad revision` 等跨工具错误立即停止。

### E030 蓝白界面阶段再次连续写错 PowerShell 路径

**现象**

- 2026-12-13 构建、真机启动/截图和最终 Git 提交阶段又多次出现无效 `shell` 路径。
- 命令分别被错误解析出 `git diff` 路径错误、`logcat: Unknown option '-c;'` 和 `pathspec 'app/src/main;'`。
- 没有提交错误内容；正确路径重跑后构建、安装和提交成功。

**原因**

- 未持续执行命令前置检查，长路径在手工填写时再次被替换。

**正确做法**

- 把 Gradle、ADB、Git 命令拆成短步骤，每一步单独核对完整路径。
- 同一轮第二次 Shell 错误后，暂停批量操作，只允许逐条命令。

**预防检查**

- 每次调用前重新阅读固定 `pwsh.exe` 路径。
- 看到错误选项被拼进参数、分号路径或 `bad revision` 时立即停止并重跑。

### E031 SSH 推送命令被错误 Shell 破坏

**现象**

- 2026-12-13 因 GitHub HTTPS 443 不可达，改用 `ssh.github.com:443` 推送。
- 首次推送时 `shell` 路径再次错误，命令落入 `cmd`，SSH URL 引号被破坏并报 `protocol ''ssh' is not supported`。
- 使用完整 PowerShell 路径重试后，分支从 `e7f3bca` 成功更新到 `25342e9`。

**原因**

- 备用推送方式首次执行时未重新核对强制命令前置检查。

**正确做法**

- 任何备用网络命令也必须使用完整 PowerShell 路径。
- SSH URL 和分支映射作为单个 PowerShell 参数传递。

**预防检查**

- 出现被拆分的协议字符串或空协议错误时立即停止并重跑。
- 推送后核对远端 commit 和 PR head。

### E032 项目讲解任务读取源码时误入 `cmd`

**现象**

- 2026-12-14 读取核心 Kotlin 文件时，`shell` 路径末尾被替换成无效内容。
- 命令落入 `cmd`，输出 `Get-Content` 不存在，文件未读取、未修改。
- 使用完整 PowerShell 路径重试后成功读取目标源码。

**原因**

- 虽已阅读强制检查，但调用时仍凭记忆填写长路径。

**正确做法**

- 每次调用前从规范中整段复制 `pwsh.exe` 路径。
- 只读讲解任务同样执行命令前置检查。

**预防检查**

- 看到 `cmd` 风格错误立即停止，不根据其输出讲解项目。
- 重跑成功并以源码实际内容为准。

### E036 合并提交时再次误用 Bash

**现象**

- 2026-12-15 完成远端合并提交时，执行器被错误指定为 Bash。
- 系统输出 WSL 未安装信息并返回退出码 1，合并提交没有执行。
- 改用完整 PowerShell 路径后成功生成合并提交 `917e247`。

**原因**

- 调用时未遵守固定 PowerShell 路径要求。

**正确做法**

- 合并冲突解决后的提交、验证和推送全部使用完整 PowerShell 路径。
- 出现 WSL 信息时立即停止并重跑。

**预防检查**

- 提交前再次核对 `shell` 字段必须为完整 `pwsh.exe` 路径。
- 只有看到实际 commit hash 和成功退出码才认定提交完成。

### E037 修订产品计划读取文档时误入 `cmd`

**现象**

- 2026-12-15 读取主计划和现有产品计划时，`shell` 路径再次写错。
- 命令落入 `cmd`，输出 `face-app-complete-plan` 不是内部或外部命令，文件未读取或修改。
- 改用完整 PowerShell 路径后成功读取。

**原因**

- 未在调用前重新核对规范中的完整路径。

**正确做法**

- 文档读取、计划修改和后续实现命令都使用完整 PowerShell 路径。
- 失败命令不得作为计划依据。

**预防检查**

- 每次调用前检查 `shell` 是否以 `\dependencies\native\powershell\pwsh.exe` 结尾。
- 出现 `cmd` 风格错误后立即停止并重跑。

### E038 实现产品功能时搜索命令路径错误

**现象**

- 2026-12-15 搜索 `AccountStore`、`EmbeddingStore` 等调用点时，`shell` 路径被写错。
- 命令落入 `cmd`，没有读取到真实搜索结果。

**原因**

- 长路径仍由手工填写，未复制固定规范。

**正确做法**

- 源码搜索、实现、编译命令全部使用完整 `pwsh.exe` 路径。
- 出现 `cmd` 错误后立即停止并重试。

**预防检查**

- 调用前确认路径以 `\dependencies\native\powershell\pwsh.exe` 结尾。

### E039 产品实现阶段两次误用 Bash

**现象**

- 2026-12-15 读取 AIDL 和执行第一次 Gradle 编译时，`shell` 被设置为 Bash。
- 两次均输出 WSL 未安装错误，命令没有执行。

**原因**

- 调用时未遵守 PowerShell 固定路径规范。

**正确做法**

- AIDL 读取和 Gradle 构建统一使用完整 PowerShell 路径。
- 出现 WSL 信息立即重跑，不把失败当构建结果。

**预防检查**

- 每次工具调用前核对 `shell` 为 PowerShell。

### E040 PowerShell 中误用 Linux `tail`

**现象**

- 2026-12-15 读取文档尾部时使用 `tail -40`。
- PowerShell 报 `tail 不是可识别的命令`，没有修改文件。

**原因**

- 将 Linux 命令示例直接用于 Windows PowerShell。

**正确做法**

- 使用 `Get-Content -Tail`。
- 跨平台命令必须先确认当前 Shell 语法。

**预防检查**

- Windows 环境优先使用 PowerShell cmdlet，不直接使用 Unix 工具名。

### E041 读取分工文档时误入 `cmd`

**现象**

- 2026-12-15 读取 `docs/contributions.md` 时，`shell` 路径又被替换成无效后缀。
- 命令落入 `cmd` 并报 `Get-Content` 不存在，文件未被读取或修改。

**原因**

- 未执行完整路径复制检查。

**正确做法**

- 文档读取和更新全部使用固定 PowerShell 路径。

**预防检查**

- 调用前核对路径以 `\dependencies\native\powershell\pwsh.exe` 结尾。

### E042 重试读取分工文档时路径仍被截断

**现象**

- 2026-12-15 E041 后立即重试时，`shell` 路径末尾仍被截断。
- 命令再次落入 `cmd`，没有读取文件；后续整段复制完整路径后成功。

**原因**

- 仍未把规范中的路径作为不可修改的固定字符串使用。

**正确做法**

- 不手工改写长路径，直接整段复制。
- 同一任务出现两次 Shell 错误后，后续命令逐条执行。

**预防检查**

- 每次执行前完整核对运行时版本、架构和 `\dependencies\native\powershell\pwsh.exe`。

### E044 最终 Lint 命令再次被错误 Shell 拆分

**现象**

- 2026-12-15 执行最终 Lint 时，`shell` 路径末尾被替换为无效内容。
- Gradle 报 `Argument value 'plain;' given for --console option is invalid`，任务未执行。
- 使用完整 PowerShell 路径重跑后 Lint 成功。

**原因**

- 调用时再次未从规范中整段复制路径。

**正确做法**

- 最终构建、测试、Lint、提交命令也必须执行前置检查。
- 出现参数被拼接错误时立即停止并重跑。

**预防检查**

- 每次调用前核对 `shell` 字段完整路径和参数引号。

### E045 最终状态核对命令误入 `cmd`

**现象**

- 2026-12-15 核对工作区、提交和 APK 时，`shell` 路径再次无效。
- `git status --short --branch` 被错误拆分，输出 `unknown option --branch;`，没有修改文件。
- 使用完整 PowerShell 路径重跑后成功。

**原因**

- 最终核对阶段未执行固定路径检查。

**正确做法**

- 收尾命令也逐条使用完整 PowerShell 路径。

**预防检查**

- 出现分号参数或 `cmd` 风格错误立即停止并重跑。

### E046 开始真机验证时检查命令误入 `cmd`

**现象**

- 2026-12-15 检查设备连接、亮度、锁屏和已安装版本时，`shell` 路径末尾再次被替换为无效内容。
- 命令落入 `cmd`，没有执行设备检查或修改任何状态。
- 使用完整 PowerShell 路径重跑后确认设备在线但处于锁屏状态。

**原因**

- 未在调用前从规范中整段复制固定路径。

**正确做法**

- 真机安装、启动、截图、日志和状态检查全部使用完整 PowerShell 路径。

**预防检查**

- 出现 `cmd` 风格错误立即停止，不根据失败结果判断设备状态。

### E043 人员搜索提交时误用 Bash

**现象**

- 2026-12-15 提交人员搜索功能时，`shell` 被错误设置为 Bash。
- 系统输出 WSL 未安装信息，提交没有执行。
- 使用完整 PowerShell 路径重试后生成提交 `1769e57`。

**原因**

- 调用时再次未核对执行器参数。

**正确做法**

- Git 提交、构建、测试和推送全部复制完整 PowerShell 路径。

**预防检查**

- 出现 WSL 提示立即改用规范路径重跑，不把失败当提交结果。

### E047 检索 V3 文档时 `shell` 路径后缀写错

**现象**

- 2026-12-15 检索 V3 计划关键词时，`shell` 路径被误写为不存在的后缀。
- 命令落入 `cmd`，报 `$ErrorActionPreference` 不是内部或外部命令，退出码 255；没有读取或修改文件。
- 随后使用规范中的完整 PowerShell 路径重跑成功。

**原因**

- 手工填写长路径时再次改写末尾字符，未从规范整段复制。

**正确做法**

- 每条命令都复制规范中的完整 `pwsh.exe` 路径。
- 出现中文 `cmd` 报错时立即停止，不根据失败输出判断仓库状态。

**预防检查**

- 调用前核对路径以 `\dependencies\native\powershell\pwsh.exe` 结尾。
- 同一轮再次发生 Shell 错误时，后续只允许逐条命令。

### E048 单元测试命令再次误用 Bash

**现象**

- 2026-12-15 执行 `:app:testDebugUnitTest` 时，`shell` 字段被写成 `bash`。
- 系统输出 WSL 未安装信息并返回退出码 1，测试没有执行。
- 立即改为规范中的完整 PowerShell 路径重跑，测试成功。

**原因**

- 在已经连续记录 Shell 路径错误后，提交测试命令时仍未执行前置检查。

**正确做法**

- Gradle 单测、构建、Lint、Git 和设备命令全部显式使用完整 PowerShell 路径。
- WSL 输出出现后立即终止当前步骤并重跑，不将失败结果作为测试结论。

**预防检查**

- 每次命令调用前重新阅读“命令调用前置检查（强制执行）”。
- 不接受 `bash`、`sh`、`cmd` 或 WSL 作为当前 Windows 项目的执行器。

### E049 统计待翻译文本时再次误用 Bash

**现象**

- 2026-12-15 统计主界面中待本地化文本时，`shell` 字段再次被写成 `bash`。
- 系统输出 WSL 未安装信息并返回退出码 1，命令没有执行，也没有修改文件。
- 立即改用规范中的完整 PowerShell 路径重跑，取得文本统计。

**原因**

- 已经记录 E048 后仍未在每次调用前重新核对执行器参数，形成连续错误。

**正确做法**

- 所有只读统计命令同样执行前置检查，不因命令简单而省略。
- 连续两次出现 Shell 错误后停止批量命令，只允许逐条复制完整路径执行。

**预防检查**

- 每次调用前核对 `shell` 字段完整路径，并检查输出是否包含 WSL 或 `cmd` 特征。
- 不把失败命令的空输出或错误统计当作项目结论。

### E050 PowerShell 管道中误用 Unix `tail`

**现象**

- 2026-12-15 查看设备跑步 CSV 时，在 PowerShell 管道末尾使用了 `tail -n 12`。
- PowerShell 报 `The term 'tail' is not recognized`，命令没有输出目标行，也没有修改数据。
- 改用 `Select-Object -Last 12` 后成功读取。

**原因**

- 混用了 Linux 命令习惯和 Windows PowerShell 语法。

**正确做法**

- 本地 PowerShell 使用 `Select-Object -Last N` 或 `Get-Content -Tail N`。
- 只有在 `adb shell` 的设备端命令中才使用设备自带的 `tail`。

**预防检查**

- 命令中出现 `tail`、`head`、`grep` 等 Unix 名称时，先确认它是在本机还是设备 shell 中运行。

### E051 检查 Python 环境时再次误用 Bash

**现象**

- 2026-12-15 检查本机 Python 包时，`shell` 字段再次误写为 `bash`。
- 命令输出 WSL 未安装信息，没有执行 Python 检查，也没有修改文件。
- 改用规范完整 PowerShell 路径后确认系统 Python 缺少 `onnxruntime`，项目 `.tools` 下存在运行时目录。

**原因**

- 同一诊断轮次中已出现 E050 后仍未逐条核对执行器参数。

**正确做法**

- 只读诊断和 Python 查询也使用规范中的完整 `pwsh.exe` 路径。
- 连续发生 Shell 错误后停止批量命令，后续逐条执行。

**预防检查**

- 每次调用前确认 `shell` 是完整 PowerShell 路径。
- 出现 WSL 输出立即终止当前步骤，不将失败结果作为诊断证据。
