# 系统架构

## 0.6.0 双进程架构

```mermaid
flowchart LR
    Camera[前置摄像头] --> HAL[Android Camera HAL / CameraX]
    HAL --> Analyzer[Camera 分析线程]
    Analyzer --> Converter[RGBA/旋转/镜像]
    Converter --> Client[Binder 客户端]
    Client --> Queue[有界推理队列 + Semaphore]
    Queue --> Service[独立 :inference 进程]
    Service --> Detector[SCRFD 检测]
    Detector --> Liveness[MiniFASNetV2 活体]
    Liveness --> Recognizer[EdgeFace 特征]
    Recognizer --> Store[(本地人脸模板)]
    Service --> Client
    Client --> UI[预览叠加与状态页]
```

单进程模式使用同进程 `LocalInferenceClient + InferenceRuntime`；双进程模式使用 `RemoteInferenceClient + InferenceService`。两种模式共用 JPEG 请求、JSON 结果、状态和遥测结构。

## 第 2 周检测基线

```mermaid
flowchart LR
    Camera[前置摄像头] --> CameraX[CameraX ImageAnalysis]
    CameraX --> Convert[RGBA 转 Bitmap + 旋转/镜像]
    Convert --> Preprocess[SCRFD letterbox + NCHW 归一化]
    Preprocess --> Onnx[ONNX Runtime]
    Onnx --> Decode[bbox/kps 解码 + 阈值 + NMS]
    Decode --> Overlay[检测框/关键点/置信度]
```

## 线程职责

| 线程/组件 | 第 2 周职责 |
|---|---|
| Android 主线程 | 界面、权限、覆盖层、状态页和遥测提交 |
| CameraAnalysis | RGBA 转换、JPEG 编码、背压检查和请求投递 |
| ControlCalls | 状态查询、模板读取和删除 |
| InferenceWorker-N | 单进程或 `:inference` 服务中的模型推理 |
| ONNX Runtime 内部线程 | 模型算子执行，与应用线程池分开计数 |

0.6.0 已实现单/双进程、AIDL、线程池、Semaphore、有界队列、状态页、超时和重连代码；尚未完成真机验证。

## 数据流与坐标

1. CameraX 输出 `RGBA_8888` 帧。
2. 将 `ImageProxy` 的像素复制为 Bitmap。
3. 根据 `imageInfo.rotationDegrees` 旋转，并对前置摄像头水平镜像。
4. 将图像等比缩放并放入 640x640 输入画布。
5. 使用 RGB 和 `(pixel - 127.5) / 128` 归一化为 NCHW。
6. SCRFD 在 stride 8、16、32 上输出分数、边界框距离和 5 点关键点距离。
7. 解码、阈值过滤和 NMS。
8. 将结果按 `FILL_CENTER` 映射到预览覆盖层。

## 并发与 IPC 设计

1. 客户端和服务端分别使用 `Semaphore` 管理同一进程内的在途任务额度。
2. 服务端使用固定线程池和有界 `ArrayBlockingQueue`，队列满时拒绝任务并计数。
3. 每个推理工作线程拥有独立的 FacePipeline 和 ONNX Session。
4. Binder 请求携带 requestId、JPEG、帧到达时间、注册/识别选项和 Binder 发送时间。
5. 结果携带主/推理进程 PID、工作线程 TID、各阶段时间戳和推理结果。
6. 请求超时、服务断开、客户端关闭和任务拒绝路径均释放客户端许可。
