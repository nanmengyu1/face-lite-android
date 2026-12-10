"""Parse the FaceLite status panel from device screenshots.

The panel has four fixed text rows, so each row is cropped separately before
OCR. Output is a tab-separated record per image.

Usage: python ocr_status.py <image> [<image> ...]
Columns: file, faces, liveness, live_prob, identity, identity_name,
         similarity, detection_ms, heavy_ms, fps
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from rapidocr_onnxruntime import RapidOCR

ENGINE = RapidOCR()

# Row centers as a fraction of image height, measured on the 1256x2760 capture.
ROW_CENTERS = (0.0927, 0.1101, 0.1279, 0.1456)
ROW_HALF = 0.0115


def row_text(image: Image.Image, center: float) -> str:
    w, h = image.size
    top = int(h * (center - ROW_HALF))
    bottom = int(h * (center + ROW_HALF))
    crop = np.array(image.crop((0, top, w, bottom)))
    result, _ = ENGINE(crop)
    if not result:
        return ""
    parts = sorted(result, key=lambda item: item[0][0][0])
    return "".join(part[1] for part in parts)


def parse(path: Path) -> dict:
    image = Image.open(path).convert("RGB")
    rows = [row_text(image, center) for center in ROW_CENTERS]
    joined = rows

    faces = ""
    match = re.search(r"人脸\s*(\d+)", joined[0])
    if match:
        faces = match.group(1)

    liveness = ""
    live_prob = ""
    for label in ("真人", "验证中", "等待单张人脸", "等待"):
        if label in joined[1]:
            liveness = label
            break
    prob = re.search(r"(\d\.\d{1,2})", joined[1])
    if prob:
        live_prob = prob.group(1)

    identity = ""
    identity_name = ""
    similarity = ""
    for label in ("未知或未注册", "识别已暂停", "已注册", "未识别"):
        if label in joined[2]:
            identity = label
            break
    name_match = re.search(r"身份：([^\s\d]+)\s*(\d\.\d{1,2})", joined[2])
    if name_match:
        identity = "match"
        identity_name = name_match.group(1)
        similarity = name_match.group(2)
    elif re.search(r"^(?!.*(未知|暂停|未识别))", joined[2]) and len(joined[2]) < 40:
        identity = identity or joined[2].replace("身份：", "")

    detection = ""
    heavy = ""
    fps = ""
    match = re.search(r"检测\s*(\d+)\s*ms", joined[3])
    if match:
        detection = match.group(1)
    match = re.search(r"全流程\s*(\d+)\s*ms", joined[3])
    if match:
        heavy = match.group(1)
    match = re.search(r"(\d\.\d)\s*FPS", joined[3])
    if match:
        fps = match.group(1)

    return {
        "faces": faces,
        "liveness": liveness,
        "live_prob": live_prob,
        "identity": identity,
        "identity_name": identity_name,
        "similarity": similarity,
        "detection_ms": detection,
        "heavy_ms": heavy,
        "fps": fps,
    }


def main() -> None:
    columns = [
        "file", "faces", "liveness", "live_prob", "identity", "identity_name",
        "similarity", "detection_ms", "heavy_ms", "fps",
    ]
    print("\t".join(columns))
    for name in sys.argv[1:]:
        path = Path(name)
        record = parse(path)
        print("\t".join([path.name] + [record[c] for c in columns[1:]]))


if __name__ == "__main__":
    main()
