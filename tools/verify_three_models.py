"""Desktop sanity checks for detection, alignment, recognition and liveness."""

import argparse
from pathlib import Path

import numpy as np
import onnxruntime as ort
from PIL import Image


STRIDES = (8, 16, 32)
REFERENCE = np.array(
    [
        [38.2946, 51.6963],
        [73.5318, 51.5014],
        [56.0252, 71.7366],
        [41.5493, 92.3655],
        [70.7299, 92.2041],
    ],
    dtype=np.float32,
)


class Models:
    def __init__(self, model_dir):
        self.detector = ort.InferenceSession(
            str(model_dir / "det_500m.onnx"),
            providers=["CPUExecutionProvider"],
        )
        self.edgeface = ort.InferenceSession(
            str(model_dir / "edgeface_xxs.onnx"),
            providers=["CPUExecutionProvider"],
        )
        self.liveness = ort.InferenceSession(
            str(model_dir / "minifasnetv2.onnx"),
            providers=["CPUExecutionProvider"],
        )

    def detect(self, image):
        width, height = image.size
        scale = min(640 / width, 640 / height)
        resized = image.resize(
            (max(1, round(width * scale)), max(1, round(height * scale))),
            Image.Resampling.BILINEAR,
        )
        canvas = Image.new("RGB", (640, 640), (0, 0, 0))
        canvas.paste(resized, (0, 0))
        tensor = (
            (np.asarray(canvas, np.float32) - 127.5) / 128
        ).transpose(2, 0, 1)[None]
        outputs = self.detector.run(
            None,
            {self.detector.get_inputs()[0].name: tensor},
        )
        scores, boxes, kps = outputs[:3], outputs[3:6], outputs[6:9]
        candidates = []
        for level, stride in enumerate(STRIDES):
            size = 640 // stride
            centers = np.array(
                [
                    [x * stride, y * stride]
                    for y in range(size)
                    for x in range(size)
                    for _ in range(2)
                ],
                np.float32,
            )
            for index, score in enumerate(scores[level].reshape(-1)):
                if score < 0.5:
                    continue
                distance = boxes[level][index] * stride
                center_x, center_y = centers[index]
                box = np.array(
                    [
                        (center_x - distance[0]) / scale,
                        (center_y - distance[1]) / scale,
                        (center_x + distance[2]) / scale,
                        (center_y + distance[3]) / scale,
                    ],
                    np.float32,
                )
                raw_points = kps[level][index] * stride
                points = np.array(
                    [
                        [
                            (center_x + raw_points[i * 2]) / scale,
                            (center_y + raw_points[i * 2 + 1]) / scale,
                        ]
                        for i in range(5)
                    ],
                    np.float32,
                )
                candidates.append((float(score), box, points))

        candidates.sort(key=lambda item: item[0], reverse=True)
        kept = []
        while candidates:
            best = candidates.pop(0)
            kept.append(best)
            remaining = []
            for candidate in candidates:
                if intersection_over_union(best[1], candidate[1]) <= 0.4:
                    remaining.append(candidate)
            candidates = remaining
        return kept

    def embed(self, image, points):
        aligned = align(image, points)
        tensor = (
            (np.asarray(aligned, np.float32) / 127.5) - 1
        ).transpose(2, 0, 1)[None]
        embedding = self.edgeface.run(
            None,
            {self.edgeface.get_inputs()[0].name: tensor},
        )[0].reshape(-1)
        return embedding / np.linalg.norm(embedding)

    def liveness_probabilities(self, image, box):
        width, height = image.size
        box_width = box[2] - box[0]
        box_height = box[3] - box[1]
        scale = min(
            (height - 1) / box_height,
            min((width - 1) / box_width, 2.7),
        )
        new_width = box_width * scale
        new_height = box_height * scale
        center_x = (box[0] + box[2]) / 2
        center_y = (box[1] + box[3]) / 2
        left = center_x - new_width / 2
        top = center_y - new_height / 2
        right = center_x + new_width / 2
        bottom = center_y + new_height / 2
        if left < 0:
            right -= left
            left = 0
        if top < 0:
            bottom -= top
            top = 0
        if right > width - 1:
            left -= right - width + 1
            right = width - 1
        if bottom > height - 1:
            top -= bottom - height + 1
            bottom = height - 1
        patch = image.crop(
            (int(left), int(top), int(right) + 1, int(bottom) + 1)
        ).resize((80, 80), Image.Resampling.BILINEAR)
        rgb = np.asarray(patch, np.float32)
        bgr = rgb[:, :, ::-1].transpose(2, 0, 1)[None]
        logits = self.liveness.run(
            None,
            {self.liveness.get_inputs()[0].name: bgr},
        )[0].reshape(-1)
        exponentials = np.exp(logits - logits.max())
        return exponentials / exponentials.sum()


def align(image, points):
    source_mean = points.mean(axis=0)
    target_mean = REFERENCE.mean(axis=0)
    source = points - source_mean
    target = REFERENCE - target_mean
    variance = np.sum(source[:, 0] ** 2 + source[:, 1] ** 2)
    a = np.sum(
        target[:, 0] * source[:, 0] + target[:, 1] * source[:, 1]
    ) / variance
    b = np.sum(
        target[:, 1] * source[:, 0] - target[:, 0] * source[:, 1]
    ) / variance
    translate = target_mean - np.array(
        [
            a * source_mean[0] - b * source_mean[1],
            b * source_mean[0] + a * source_mean[1],
        ],
        np.float32,
    )
    determinant = a * a + b * b
    # Pillow expects the inverse mapping from output coordinates to input.
    inverse_a = a / determinant
    inverse_b = b / determinant
    inverse_translate_x = (
        -a * translate[0] - b * translate[1]
    ) / determinant
    inverse_translate_y = (
        b * translate[0] - a * translate[1]
    ) / determinant
    return image.transform(
        (112, 112),
        Image.Transform.AFFINE,
        (
            inverse_a,
            inverse_b,
            inverse_translate_x,
            -inverse_b,
            inverse_a,
            inverse_translate_y,
        ),
        resample=Image.Resampling.BICUBIC,
    )


def intersection_over_union(a, b):
    width = max(0.0, min(a[2], b[2]) - max(a[0], b[0]) + 1)
    height = max(0.0, min(a[3], b[3]) - max(a[1], b[1]) + 1)
    intersection = width * height
    area_a = (a[2] - a[0] + 1) * (a[3] - a[1] + 1)
    area_b = (b[2] - b[0] + 1) * (b[3] - b[1] + 1)
    return intersection / (area_a + area_b - intersection)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--model-dir", type=Path, required=True)
    parser.add_argument("--reference", type=Path)
    parser.add_argument("--probe", type=Path)
    parser.add_argument("--liveness", type=Path, nargs="*", default=[])
    args = parser.parse_args()

    models = Models(args.model_dir)
    if args.reference and args.probe:
        first = models.detect(Image.open(args.reference).convert("RGB"))
        second = models.detect(Image.open(args.probe).convert("RGB"))
        first_embedding = models.embed(
            Image.open(args.reference).convert("RGB"),
            first[0][2],
        )
        second_embedding = models.embed(
            Image.open(args.probe).convert("RGB"),
            second[0][2],
        )
        print(
            "cosine_similarity="
            f"{float(np.dot(first_embedding, second_embedding)):.6f}"
        )

    for path in args.liveness:
        image = Image.open(path).convert("RGB")
        face = models.detect(image)[0]
        probabilities = models.liveness_probabilities(image, face[1])
        print(f"{path.name} real_probability={probabilities[1]:.6f}")


if __name__ == "__main__":
    main()
