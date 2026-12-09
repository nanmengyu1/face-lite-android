# 第 2 周验证记录

桌面验证日期：2026-12-02

真机补充验证：2026-12-04

## 模型

| 项目 | 结果 |
|---|---|
| 文件 | `app/src/main/assets/models/det_500m.onnx` |
| 大小 | 2,524,817 bytes |
| SHA-256 | `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A` |
| 输入 | `input.1`，类型 `tensor(float)`，原始形状 `[1,3,?,?]` |
| 实际输入 | `[1,3,640,640]` |
| 输出数量 | 9 |

ONNX 输出形状：

```text
scores: [12800,1], [3200,1], [800,1]
boxes:  [12800,4], [3200,4], [800,4]
kps:    [12800,10], [3200,10], [800,10]
```

## 单元测试

执行：

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

结果：

```text
ScrfdPostProcessorTest
- anchorCentersFollowFeatureMapOrder: PASS
- nmsKeepsHighestScoringOverlappingBox: PASS
```

## 桌面推理校验

使用 InsightFace 测试图片 `Rob_Lowe_0001.jpg`，采用与 Android 相同的：

- 640x640 letterbox；
- RGB 通道；
- `(pixel - 127.5) / 128` 归一化；
- 8、16、32 三组 stride 解码；
- 置信度阈值 0.5；
- NMS 阈值 0.4。

结果：

```text
faces = 1
score ≈ 0.84
bbox  ≈ (78.32, 61.84, 175.11, 195.72)
keypoints = 5
```

检测框覆盖测试图片中的人脸，五个关键点位于双眼、鼻尖和两侧嘴角，说明模型文件、归一化和解码逻辑一致。

## Android 构建

执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

结果：成功。

Debug APK：

```text
dist/FaceLite-week2-debug.apk
size = 72,255,728 bytes
SHA-256 = CAD2D58A67CCFAFE3B177779FB256F54171673955A9DE8E3E16DA3651A3BB30C
```

APK 签名校验：

```text
Verified using v2 scheme: true
Number of signers: 1
```

APK 内已确认包含：

```text
assets/models/det_500m.onnx
lib/arm64-v8a/libonnxruntime.so
lib/arm64-v8a/libonnxruntime4j_jni.so
lib/armeabi-v7a/libonnxruntime.so
lib/armeabi-v7a/libonnxruntime4j_jni.so
```

## Android 真机验证

测试设备：vivo V2055A（`PD2055`），Android 12 / API 31，`arm64-v8a`。

安装与启动：

```text
adb install -r app\build\outputs\apk\debug\app-debug.apk
Success

package: com.swu.os.facelite
versionName: 0.4.0
firstInstallTime: 2026-12-04 22:28:53
```

真机结果：

| 场景 | 结果 | 证据 |
|---|---|---|
| 模型加载 | SCRFD、EdgeFace、MiniFASNetV2 均加载，主界面进入 CameraX 预览 | `00-launch.png` |
| 权限请求 | 显示“FaceLite 请求使用摄像头”以及三种授权选项 | `03a-permission-request.png`、`permission-window.xml` |
| 权限拒绝 | 撤销权限后启动，界面显示“没有摄像头权限，请在系统设置中允许 FaceLite 使用摄像头” | `03-permission-denied.png` |
| 无脸 | 状态显示“人脸 0”“活体：等待单张人脸”，检测约 94 ms、9.9 FPS | `01-no-face.png`、`07-portrait-current.png` |
| 单脸检测 | 状态显示“人脸 1”，检测框和五点覆盖人脸；置信度约 0.838，真人概率 1.00 | `02-single-face.png` |
| 多脸检测 | 状态显示“人脸 3”；三个检测框和每个框内的 5 个关键点均可见；置信度为 0.820、0.869、0.806；检测 96 ms、8.6 FPS | `04-multiface.jpg` |
| 横屏 | App 正常显示为横屏布局，未崩溃；覆盖层与控件适配可用 | `06-landscape.png` |
| 前后台 | 切后台后 CameraX 客户端断开；返回前台后恢复预览和检测 | `05-lifecycle-resume.png` |
| 前摄镜像 | 单脸截图中的检测框和五个关键点与实际人脸方向一致，未发现水平错位 | `02-single-face.png` |

关键截图 SHA-256：

```text
01-no-face.png
CF3A3BEC38E80A353C2990B6D5742BDD0A0A2AAF28E6CE444F4B35177A5E9EF5

02-single-face.png
E0F727AC9C5F90FEC251C0E0D3D1D293FAA003A8D132B1537AFEF649536F2235

03-permission-denied.png
AD0E136EEF6497D0374445CB0FA71C7A24C5571271B43BA59990768EAEDC5A3B

05-lifecycle-resume.png
7795CCBFCD520B01338A55B93A8EE0BAFD7EC1A6E58A6F6C50C2F33E61F0547E

06-landscape.png
E912074D747275DC8873E3F830AB70AEC72100E467240C2DF5A5690F843F659C

04-multiface.jpg
2E420FFF6A0349BBDFE8CED6CC84E19431655C1881919BC4ACA4901A6E7657D1
```

截图保存在 `experiments/screenshots/`，包含测试人员人脸，已在 `.gitignore` 中排除，避免提交到公开 Git 仓库。

## 生命周期崩溃修复

验证日期：2026-12-09

真机发现 FaceLite 偶发原生崩溃，tombstone 关键信息为：

```text
Abort message: FORTIFY: pthread_mutex_lock called on a destroyed mutex
Cmdline: com.swu.os.facelite
name: CameraAnalysis
backtrace: libonnxruntime.so -> ScrfdDetector.detect
```

根因是 `MainActivity.onDestroy()` 直接关闭 `FacePipeline`，而 `CameraAnalysis` 线程可能仍在执行 ONNX Runtime 推理。

修复内容：

- 销毁时先清除 CameraX analyzer 并解绑用例。
- 使用 `destroyed` 标志停止新帧处理和销毁后的 UI 更新。
- 将 `FacePipeline.close()` 投递到同一个单线程 Executor。
- 当前推理结束后再关闭 ONNX Session，随后调用 `shutdown()`。

验证结果：

```text
Unit tests: PASS
assembleDebug: BUILD SUCCESSFUL
Lifecycle stress: 3 次前后台切换
Rotation stress: 横屏/竖屏各两次
Application PID: 25446，持续存活
FATAL EXCEPTION / SIGABRT / destroyed mutex: 未发现
```

## 结论

第 2 周清单已全部完成。检测基线已在 vivo V2055A 真机上验证，具有无脸、单脸、多脸、权限拒绝、横屏和前后台恢复证据。
