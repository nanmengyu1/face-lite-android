# 第 3-4 周真机验证记录

验证日期：2026-12-09
分支：`xier`（基于 `master` 145ddce，验证时工作区含本次模型与脚本，尚未合并）

本文件记录第 3 周（EdgeFace 注册与识别）与第 4 周（MiniFASNetV2 活体与完整流水线）在真机上的实际验证结果。所有数值均来自设备截图的状态栏，经 OCR 逐行解析后写入 CSV；未在真机出现的结论不写入本文件。

## 一、验证环境

| 项目 | 实测值 | 获取方式 |
|---|---|---|
| 手机型号 | HUAWEI ADY-AL00 | `adb shell getprop ro.product.model` |
| 系统 | Android 12 / API 31，EMUI 14.2.0 | `ro.build.version.release`、`sdk`、`ro.build.version.emui` |
| SoC / ABI | Kirin / arm64-v8a | `ro.soc.model`、`ro.product.cpu.abi` |
| 屏幕 | 1256x2760，540 dpi | `wm size`、`wm density` |
| 内存 | MemTotal 11,852,088 kB | `/proc/meminfo` |
| 存储可用 | 73 GB | `df -h /data` |
| JDK | 21.0.11（JetBrains Runtime） | `java -version` |
| Gradle / AGP | 9.3.1 / 9.1.1 | `gradle-wrapper.properties`、根 `build.gradle.kts` |
| compileSdk / build-tools | 36.1 / 36.1.0 | `app/build.gradle.kts`、已装 SDK |
| APK | `app-debug.apk`，78,560,942 bytes，versionName 0.4.0 | 构建产物 |
| 单元测试 | `:app:testDebugUnitTest` 通过 | `gradlew` 输出 |

模型文件（`.gitignore` 排除，未入库，由脚本重新生成并校验）：

| 模型 | 文件 | SHA-256 | 转换一致性 |
|---|---|---|---|
| SCRFD-500M-KPS | `det_500m.onnx` | `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A` | 官方 buffalo_s 包解出，与文档一致 |
| EdgeFace-XXS | `edgeface_xxs.onnx` | `FB4BDDCC31E5ADDD424694EC06C788EC8A77C9AA8192203BD58EC12D6F8A37C7` | `max_abs_diff = 1.97e-06` |
| MiniFASNetV2 | `minifasnetv2.onnx` | `151851621DF3E93F7127847271E923A7A8247B8F6F4C9BB4E46170D1EBA7400B` | `max_abs_diff = 7.15e-07` |

与 `docs/week3-week4-implementation.md` 记录的旧哈希（`F66F…`、`BBF1…`）不同，原因是本次用 PyTorch 2.14.1 + onnx 1.23.2 重新导出；两份 ONNX 均通过与原始权重的前向输出一致性校验，因此以本表为准，旧值仅代表当时的导出环境。

**设备差异**：README 与总计划记录的历史设备是 vivo V2055A。本次验证用的是 HUAWEI ADY-AL00，因此下文性能数字只能作为本机基线，不能与第 2 周 9.9–10.6 FPS 直接对比。

## 二、第 3 周验收

| 验收项 | 结论 | 证据 |
|---|---|---|
| 注册（活体通过后写入模板） | 通过 | 注册弹框输入姓名 →「继续」；模板出现在删除列表 |
| 同人识别 | 通过 | 同一人 7 帧相似度 0.64 / 0.80 / 0.82×3 / 0.84×2，均值 0.797，全部高于阈值 0.45 |
| 同名重复注册覆盖 | 通过 | `xixi` 二次注册后模板列表仍为 2 条（`xixi`、`李陈俊旭`），未产生重复项 |
| 删除模板 | 通过 | 删除 `xixi` 后列表只剩 `李陈俊旭` |
| 重启恢复 | 通过 | `am force-stop` 后重启，模板仍在且识别正常（0.69）；删除全部模板后重启，列表为空 |
| 无模板拒识 | 通过 | 有且仅有一张真实人脸时状态显示 `身份：未知或未注册` |
| 空列表提示 | 通过 | Toast「还没有已注册的人脸模板」 |
| 暂停 / 恢复识别 | 通过 | `身份：识别已暂停`，恢复后回到识别态 |
| 检测与流水线耗时 | 记录 | 检测 99–195 ms（均值 135.8 ms），全流程 10–33 ms（均值 20.3 ms），FPS 5.3–6.7 |
| 多身份 FMR / FNMR | **未完成** | 现场只有一名测试人员，注册的 `xixi` 与 `李陈俊旭` 属同一张脸，无法构成不同身份负样本 |

## 三、第 4 周验收

活体判定规则：`realProbability >= 0.65` 且最近 5 次中至少 3 次为真，才输出稳定「真人」，否则状态停留在「验证中」。识别被活体门控，活体未稳定时不输出身份。

| 场景 | 帧数 | 活体概率均值 | 最小 | 最大 | 判定 | 身份输出 |
|---|---:|---:|---:|---:|---|---|
| 真人正对镜头 | 14 | 0.999 | 0.98 | 1.00 | 真人（通过） | 未注册时显示未知 |
| 打印照片 | 10 | 0.010 | 0.00 | 0.10 | 拒绝攻击 | 未识别 |
| 屏幕回放 | 10 | 0.000 | 0.00 | 0.00 | 拒绝攻击 | 未识别 |

阶段耗时（同一次会话，单进程单线程）：

| 场景 | 检测均值 / P95 | 全流程均值 | FPS 均值 |
|---|---:|---:|---:|
| 真人 | 169.0 / 205.0 ms | 32.9 ms | 5.0 |
| 打印照片 | 142.6 / 194.0 ms | 9.5 ms | 5.4 |
| 屏幕回放 | 147.8 / 180.0 ms | 9.4 ms | 4.6 |

说明：攻击场景的「全流程」偏低，是因为活体未稳定时流水线提前返回，不做对齐与 EdgeFace 推理，这与设计一致。

## 四、未完成项与阻塞

1. **FMR / FNMR 未测**：需要多身份样本集。现场只有一名测试人员，`xixi` 与 `李陈俊旭` 是同一张脸，无法构成负样本对。下一步方案：用 LFW 或自建多身份集在桌面端跑 SCRFD → 对齐 → EdgeFace 全链路，统计同人/异人相似度分布与阈值 0.45 下的误接受、误拒绝。
2. **真机运行视频未录**：本机 EMUI 14.2.0 移除了 `/system/bin/screenrecord`（`which screenrecord` 为空，仅有 `screencap`），`adb shell screenrecord` 返回 `inaccessible or not found`。替代方案已验证可行：scrcpy 5.0.1 用 `--no-window --no-audio --record=xxx.mp4 --time-limit=5` 成功录出 5 秒、3.18 MB 的 MP4；本次因时间安排未录制正式演示视频，只保存了 46 帧截图与 CSV。
3. **多光照、遮挡、戴眼镜等条件下的阈值复测未做**：本次只覆盖室内白光、正面无遮挡。

## 五、复现步骤

```powershell
# 1. 模型（.gitignore 排除，需本地生成）
.\scripts\fetch_scrfd_model.ps1
.\scripts\fetch_convert_aux_models.ps1 -PythonExe "python"
# 首次转换若 curl 报 CRYPT_E_REVOCATION_OFFLINE，可先手工下载归档到 .tools\upstream-pinned\
# 并加 --ssl-no-revoke；Silent-Face 归档含带尾随空格的路径，Expand-Archive 会失败，
# 需用 Python zipfile 跳过该条目后再解压。

# 2. 构建与安装
$env:JAVA_HOME = "C:\Users\Lenovo\.jdks\jbr-21.0.11"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell pm grant com.swu.os.facelite android.permission.CAMERA
adb shell am start -n com.swu.os.facelite/.MainActivity

# 3. 取数与解析
python tools\device\ocr_status.py shot-*.png > frames.tsv
python tools\device\build_week34_csv.py frames.tsv
# device_ui.py 可复用：dump 列出屏幕文字与坐标，tap-text 按文字点击，shot 取图
```

`tools\device\` 下三个脚本需要 Python 3.10、`rapidocr-onnxruntime`、`pillow`、`numpy`；`ADB` 环境变量可覆盖 adb 路径。

## 六、数据文件

- `experiments/week3-recognition-samples.csv`：46 帧逐帧记录（场景、活体、身份、相似度、检测与全流程耗时、FPS）。
- `experiments/week4-liveness-summary.csv`：三类活体场景汇总。
- `experiments/screenshots/w3-*.jpg`、`w4-*.jpg`：关键状态截图。
