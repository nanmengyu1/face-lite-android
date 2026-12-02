"""Desktop sanity check for the SCRFD model used by the Android app."""

import argparse
from pathlib import Path

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageDraw


INPUT_SIZE = 640
STRIDES = (8, 16, 32)


def decode(outputs, scale, source_width, source_height):
    scores, boxes, keypoints = outputs[:3], outputs[3:6], outputs[6:9]
    candidates = []
    for level, stride in enumerate(STRIDES):
        height = width = INPUT_SIZE // stride
        centers = []
        for y in range(height):
            for x in range(width):
                centers.extend([[x * stride, y * stride]] * 2)
        centers = np.asarray(centers, dtype=np.float32)

        for index, score in enumerate(scores[level].reshape(-1)):
            if score < 0.5:
                continue
            distance = boxes[level][index] * stride
            center_x, center_y = centers[index]
            box = [
                float((center_x - distance[0]) / scale),
                float((center_y - distance[1]) / scale),
                float((center_x + distance[2]) / scale),
                float((center_y + distance[3]) / scale),
            ]
            raw_points = keypoints[level][index] * stride
            points = [
                (
                    float((center_x + raw_points[i * 2]) / scale),
                    float((center_y + raw_points[i * 2 + 1]) / scale),
                )
                for i in range(5)
            ]
            candidates.append((float(score), box, points))

    candidates.sort(key=lambda item: item[0], reverse=True)
    kept = []
    while candidates:
        best = candidates.pop(0)
        kept.append(best)
        candidates = [
            candidate
            for candidate in candidates
            if intersection_over_union(best[1], candidate[1]) <= 0.4
        ]
    return kept


def intersection_over_union(a, b):
    width = max(0.0, min(a[2], b[2]) - max(a[0], b[0]) + 1.0)
    height = max(0.0, min(a[3], b[3]) - max(a[1], b[1]) + 1.0)
    intersection = width * height
    area_a = (a[2] - a[0] + 1.0) * (a[3] - a[1] + 1.0)
    area_b = (b[2] - b[0] + 1.0) * (b[3] - b[1] + 1.0)
    return intersection / (area_a + area_b - intersection)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("image", type=Path)
    parser.add_argument(
        "--model",
        type=Path,
        default=Path("app/src/main/assets/models/det_500m.onnx"),
    )
    parser.add_argument("--output", type=Path, default=Path("scrfd-output.jpg"))
    args = parser.parse_args()

    image = Image.open(args.image).convert("RGB")
    width, height = image.size
    scale = min(INPUT_SIZE / width, INPUT_SIZE / height)
    resized = image.resize(
        (max(1, round(width * scale)), max(1, round(height * scale))),
        Image.Resampling.BILINEAR,
    )
    canvas = Image.new("RGB", (INPUT_SIZE, INPUT_SIZE), (0, 0, 0))
    canvas.paste(resized, (0, 0))

    tensor = np.asarray(canvas, dtype=np.float32)
    tensor = ((tensor - 127.5) / 128.0).transpose(2, 0, 1)[None, ...]
    session = ort.InferenceSession(
        str(args.model),
        providers=["CPUExecutionProvider"],
    )
    outputs = session.run(None, {session.get_inputs()[0].name: tensor})
    detections = decode(outputs, scale, width, height)

    output = image.copy()
    draw = ImageDraw.Draw(output)
    for score, box, points in detections:
        draw.rectangle(box, outline=(40, 230, 120), width=3)
        for x, y in points:
            draw.ellipse((x - 3, y - 3, x + 3, y + 3), fill=(255, 190, 40))
        print(score, box, points)

    output.save(args.output, quality=92)
    print(f"faces={len(detections)} output={args.output}")


if __name__ == "__main__":
    main()
