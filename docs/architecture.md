# 系统架构

## 最终目标架构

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

## 第 2 周已实现范围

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
| Android 主线程 | 创建界面、权限请求、绘制结果 |
| CameraAnalysis | 转换 CameraX 帧并执行 SCRFD 推理 |
| ONNX Runtime 内部线程 | 模型算子执行 |

第 5 周会将推理迁移到独立进程和推理线程池，此时再加入 Binder 与 Semaphore。

## 数据流与坐标

1. CameraX 输出 `RGBA_8888` 帧。
2. 将 `ImageProxy` 的像素复制为 Bitmap。
3. 根据 `imageInfo.rotationDegrees` 旋转，并对前置摄像头水平镜像。
4. 将图像等比缩放并放入 640x640 输入画布。
5. 使用 RGB 和 `(pixel - 127.5) / 128` 归一化为 NCHW。
6. SCRFD 在 stride 8、16、32 上输出分数、边界框距离和 5 点关键点距离。
7. 解码、阈值过滤和 NMS。
8. 将结果按 `FILL_CENTER` 映射到预览覆盖层。
